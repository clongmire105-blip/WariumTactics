package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.minecraft.core.BlockPos;
import net.mcreator.crustychunks.entity.RocketEntity;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Adds simple TOW-style manual guidance to Warium's RocketEntity.
 *
 * When a rocket is marked with:
 *  - WT_Guided: true
 *  - WT_Controller: UUID (optional)
 * it will try to steer its velocity toward the controlling player's look vector
 * (i.e., the center of their screen), with a capped turn rate per tick.
 */
// RocketEntity comes from Warium, which ships with obfuscated method names (e.g. m_8119_).
// Disable remapping and target the real method name.
@Mixin(value = RocketEntity.class, remap = false)
public abstract class RocketEntityGuidanceMixin {

    private static final String NBT_GUIDED = "WT_Guided";
    private static final String NBT_CONTROLLER = "WT_Controller";
    private static final String NBT_HEAVY_STRIKE = "WT_HeavyStrike";

    // Thrust extension for heavy strike rockets (default Warium boost ~60 ticks)
    private static final int HEAVY_STRIKE_THRUST_TICKS = 180; // increase flight/boost duration
    private static final double HEAVY_STRIKE_THRUST_MULT = 1.01; // matches Warium small rocket curve

    // Steering parameters (tune to taste)
    private static final double MAX_TURN_DEG_PER_TICK = 6.0; // ~120 deg/s
    private static final double STEER_SMOOTH = 0.35;         // 0..1 (post-turn blend)

    // Optional: require crusty_chunks:aimer held to actively guide.
    private static final ResourceLocation AIMER_ID = new ResourceLocation("crusty_chunks", "aimer");

    // RocketEntity#tick is named m_8119_()V in the shipped Warium jar.
    @Inject(method = "m_8119_()V", at = @At("TAIL"), remap = false)
    private void wt_guidanceTick(CallbackInfo ci) {
        RocketEntity self = (RocketEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        if (!self.getPersistentData().getBoolean(NBT_GUIDED)) return;

        // Extend thrust window for heavy strike rockets so they accelerate for longer in flight.
        // This runs server-side so clients stay in sync.
        if (self.getPersistentData().getBoolean(NBT_HEAVY_STRIKE) && self.tickCount < HEAVY_STRIKE_THRUST_TICKS) {
            Vec3 v = self.getDeltaMovement();
            // Prevent runaway if a rocket gets nearly stopped by collision.
            if (v.lengthSqr() > 1.0e-6) {
                self.setDeltaMovement(v.scale(HEAVY_STRIKE_THRUST_MULT));
                self.hasImpulse = true;
            }
        }

        UUID controllerId = null;
        if (self.getPersistentData().hasUUID(NBT_CONTROLLER)) {
            controllerId = self.getPersistentData().getUUID(NBT_CONTROLLER);
        }

        // If no controller UUID was stored, fall back to the rocket owner if it is a player.
        ServerPlayer controller = null;
        Entity owner = self.getOwner();
        if (owner instanceof ServerPlayer sp) {
            controller = sp;
        }
        if (controller == null && controllerId != null) {
            controller = level.getPlayerByUUID(controllerId) instanceof ServerPlayer sp ? sp : null;
        }
        if (controller == null) return;

        boolean cameraLaserGuidance = isCameraLaserGuidanceActiveForRocket(self, level, controller);

        // If the controller isn't holding the aimer, only continue when RS camera laser guidance is active.
        if (!cameraLaserGuidance && !isHoldingAimer(controller)) return;

        // Sanity for hand-guided rockets. Camera-guided rockets may be steered from a remote seat/camera setup,
        // so player-to-rocket distance is not a valid cutoff once the RS camera link has been verified.
        if (!cameraLaserGuidance && controller.distanceToSqr(self) > (256.0 * 256.0)) return;

        Vec3 v = self.getDeltaMovement();
        double speed = v.length();
        if (speed < 0.05) return;

        Vec3 desiredDir = cameraLaserGuidance
                ? getRsCameraLookDirection(serverLevel, controller)
                : controller.getLookAngle();
        if (desiredDir.lengthSqr() < 1.0e-6) return;
        desiredDir = desiredDir.normalize();

        Vec3 curDir = v.normalize();
        double dot = Mth.clamp(curDir.dot(desiredDir), -1.0, 1.0);
        double angle = Math.acos(dot);
        if (angle < 1.0e-4) return;

        double maxTurn = Math.toRadians(MAX_TURN_DEG_PER_TICK);
        double step = Math.min(angle, maxTurn);

        Vec3 axis = curDir.cross(desiredDir);
        if (axis.lengthSqr() < 1.0e-8) {
            // Nearly opposite; just blend toward desired.
            Vec3 newVel = v.lerp(desiredDir.scale(speed), STEER_SMOOTH);
            applyVelocityAndRotation(self, newVel);
            return;
        }
        axis = axis.normalize();

        Vec3 turnedDir = rodriguesRotate(curDir, axis, step).normalize();
        Vec3 turnedVel = turnedDir.scale(speed);

        // Optional extra smoothing (prevents twitch when the player flicks)
        Vec3 newVel = v.lerp(turnedVel, STEER_SMOOTH);
        applyVelocityAndRotation(self, newVel);
    }

    private static boolean isHoldingAimer(ServerPlayer p) {
        ItemStack a = p.getMainHandItem();
        ItemStack b = p.getOffhandItem();
        ResourceLocation ka = ForgeRegistries.ITEMS.getKey(a.getItem());
        ResourceLocation kb = ForgeRegistries.ITEMS.getKey(b.getItem());
        return (ka != null && ka.equals(AIMER_ID)) || (kb != null && kb.equals(AIMER_ID));
    }

    private static boolean isCameraLaserGuidanceActiveForRocket(RocketEntity rocket, Level level, ServerPlayer controller) {
        if (rocket == null || level == null || controller == null) return false;
        if (!(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) return false;

        RsCameraViewState.Entry viewing = RsCameraViewState.get(controller);
        if (viewing == null) return false;
        if (!viewing.cameraDim().equals(serverLevel.dimension())) return false;

        BlockPos launcherPos = readLauncherPos(rocket);
        if (launcherPos == null) return false;

        BlockPos linkedCameraPos;
        try {
            linkedCameraPos = RsCameraAimLinkSavedData.get(serverLevel).getCameraForWeapon(launcherPos);
        } catch (Throwable ignored) {
            return false;
        }
        if (linkedCameraPos == null || !linkedCameraPos.equals(viewing.cameraPos())) return false;

        if (!(serverLevel.getBlockEntity(linkedCameraPos) instanceof RsCameraBlockEntity camBe)) return false;
        return camBe.hasRemoteWeaponsComputerUpgrade() && camBe.hasLaserDesignatorUpgrade();
    }

    private static BlockPos readLauncherPos(RocketEntity rocket) {
        try {
            var tag = rocket.getPersistentData();
            if (!tag.contains("LX") || !tag.contains("LY") || !tag.contains("LZ")) return null;
            return BlockPos.containing(tag.getDouble("LX"), tag.getDouble("LY"), tag.getDouble("LZ"));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vec3 getRsCameraLookDirection(ServerLevel level, ServerPlayer controller) {
        RsCameraViewState.Entry viewing = RsCameraViewState.get(controller);
        if (viewing == null) return controller.getLookAngle();

        float yawOff = RsCameraAimState.getYaw(controller.getUUID());
        float pitchOff = RsCameraAimState.getPitch(controller.getUUID());

        try {
            return RsCameraWeaponAimBridge.computeLookWorldFromCamera(level, viewing.cameraPos(), yawOff, pitchOff);
        } catch (Throwable ignored) {
            return controller.getLookAngle();
        }
    }

    // Rodrigues' rotation formula: rotate v around axis by theta.
    private static Vec3 rodriguesRotate(Vec3 v, Vec3 axis, double theta) {
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        Vec3 term1 = v.scale(cos);
        Vec3 term2 = axis.cross(v).scale(sin);
        Vec3 term3 = axis.scale(axis.dot(v) * (1.0 - cos));
        return term1.add(term2).add(term3);
    }

    private static void applyVelocityAndRotation(RocketEntity self, Vec3 newVel) {
        self.setDeltaMovement(newVel);
        self.hasImpulse = true;

        // Point the rocket along its velocity (keeps the model aligned).
        Vec3 d = newVel.normalize();
        float yRot = (float) (Mth.atan2(d.x, d.z) * (180F / Math.PI));
        float xRot = (float) (Mth.atan2(d.y, d.horizontalDistance()) * (180F / Math.PI));
        self.setYRot(yRot);
        self.setXRot(xRot);
    }
}
