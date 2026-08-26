package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.laserdesignator.LaserDesignation;
import com.grenadeMod.compat.laserdesignator.LaserDesignationHitConfirmS2CPacket;
import com.grenadeMod.compat.laserdesignator.LaserDesignationWeaponSupport;
import com.grenadeMod.compat.WariumExplosionCompat;
import net.minecraft.core.BlockPos;
import net.mcreator.crustychunks.entity.RocketEntity;
import net.mcreator.crustychunks.procedures.RocketHitProcedure;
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

    // Laser-designated top-attack profile. The missile coasts out of the tube for 0.5s,
    // climbs to a higher overhead attack point, then enters a hard terminal dive.
    // Terminal guidance intentionally overrides velocity directly instead of using a low
    // turn-rate pursuit curve; that prevents the missile from orbiting/circling the target.
    private static final int LASER_THRUSTER_DELAY_TICKS = 10;
    private static final int LASER_VERTICAL_CLIMB_TICKS = 36;
    private static final int LASER_MIN_CLIMB_TICKS = 70;
    private static final int LASER_FORCE_TERMINAL_TICKS = 155;
    private static final double LASER_APEX_HEIGHT = 210.0D;
    private static final double LASER_TERMINAL_MIN_ALTITUDE = 125.0D;
    private static final double LASER_TERMINAL_HORIZONTAL_RADIUS = 65.0D;
    private static final double LASER_CLIMB_SPEED = 2.45D;
    private static final double LASER_CRUISE_SPEED = 3.05D;
    private static final double LASER_TERMINAL_SPEED = 4.35D;
    private static final double LASER_TERMINAL_DETONATE_RADIUS = 15.0D;
    private static final double LASER_TOP_ATTACK_TURN_DEG = 42.0D;
    private static final double LASER_TOP_ATTACK_STEER = 0.86D;
    private static final String NBT_LASER_TERMINAL = "WT_LaserTerminalDive";
    private static final String NBT_STRIKE_LOST_TARGET_CLIMB = "WT_StrikeLostTargetClimb";
    private static final String NBT_STRIKE_LOST_TARGET_CLIMB_TICKS = "WT_StrikeLostTargetClimbTicks";
    private static final int STRIKE_LOST_TARGET_CLIMB_TICKS = 100;
    private static final double STRIKE_LOST_TARGET_CLIMB_SPEED = 3.25D;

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

        if (self.getPersistentData().getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) {
            laserTopAttackTick(self, serverLevel);
            return;
        }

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

    private static void laserTopAttackTick(RocketEntity self, ServerLevel level) {
        var tag = self.getPersistentData();
        if (tag.getBoolean(NBT_STRIKE_LOST_TARGET_CLIMB)) {
            lostTargetClimbTick(self, level);
            return;
        }

        Vec3 currentTarget = new Vec3(
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_X),
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y),
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z)
        );
        long shipId = tag.contains(LaserDesignationWeaponSupport.NBT_TARGET_SHIP)
                ? tag.getLong(LaserDesignationWeaponSupport.NBT_TARGET_SHIP)
                : Long.MIN_VALUE;
        UUID designatorId = tag.hasUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR)
                ? tag.getUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR)
                : null;
        int frequency = tag.contains(LaserDesignationWeaponSupport.NBT_FREQUENCY)
                ? tag.getInt(LaserDesignationWeaponSupport.NBT_FREQUENCY)
                : 0;

        LaserDesignation liveDesignation = LaserDesignationWeaponSupport.findLiveDesignation(
                level, shipId, designatorId, frequency);
        if (liveDesignation == null || liveDesignation.targetPosition() == null) {
            if (tag.getBoolean(NBT_HEAVY_STRIKE)) {
                tag.putBoolean(NBT_STRIKE_LOST_TARGET_CLIMB, true);
                tag.putInt(NBT_STRIKE_LOST_TARGET_CLIMB_TICKS, 0);
                lostTargetClimbTick(self, level);
                return;
            }
        } else {
            currentTarget = liveDesignation.targetPosition();
        }
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_X, currentTarget.x);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y, currentTarget.y);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z, currentTarget.z);

        int age = self.tickCount;
        self.setNoGravity(true);

        // 0.5s soft-launch coast before the rocket motor begins steering/thrusting.
        if (age < LASER_THRUSTER_DELAY_TICKS) {
            self.hasImpulse = true;
            return;
        }

        Vec3 pos = self.position();
        Vec3 v = self.getDeltaMovement();
        double horizontalToTarget = horizontalDistance(pos, currentTarget);
        double altitudeAboveTarget = pos.y - currentTarget.y;
        boolean terminal = tag.getBoolean(NBT_LASER_TERMINAL);

        // Force terminal dive once the rocket is high enough and reasonably near the target column,
        // or if it has been flying long enough that continued staging could become an orbit.
        if (!terminal) {
            boolean highEnough = age >= LASER_MIN_CLIMB_TICKS && altitudeAboveTarget >= LASER_TERMINAL_MIN_ALTITUDE;
            boolean overTargetColumn = horizontalToTarget <= LASER_TERMINAL_HORIZONTAL_RADIUS;
            if ((highEnough && overTargetColumn) || age >= LASER_FORCE_TERMINAL_TICKS) {
                terminal = true;
                tag.putBoolean(NBT_LASER_TERMINAL, true);
                tag.putBoolean(LaserDesignationWeaponSupport.NBT_APEX_REACHED, true);
            }
        }

        Vec3 desiredDir;
        double commandedSpeed;
        if (terminal) {
            // Aim slightly through the painted point so the impact ray crosses into the VS vehicle
            // instead of flattening out above the surface point.
            Vec3 terminalAimPoint = currentTarget.add(0.0D, -2.0D, 0.0D);
            desiredDir = safeDirection(terminalAimPoint.subtract(pos), new Vec3(0.0D, -1.0D, 0.0D));
            commandedSpeed = Math.max(Math.max(v.length(), LASER_TERMINAL_SPEED), 3.25D);

            // Terminal phase is deterministic: do not keep a low turn-rate orbit. Drive directly
            // down the current laser line and detonate if this tick's path crosses the paint point.
            Vec3 newVel = desiredDir.scale(commandedSpeed);
            if (willCrossLaserTarget(pos, newVel, currentTarget)) {
                detonateLaserTopAttack(self, level, currentTarget);
                return;
            }
            applyVelocityAndRotation(self, newVel);
            return;
        }

        if (age < LASER_VERTICAL_CLIMB_TICKS) {
            // Immediate post-launch climb. Add only a small lateral component so it visibly pops up
            // before it starts translating toward the overhead attack point.
            Vec3 lateral = new Vec3(currentTarget.x - pos.x, 0.0D, currentTarget.z - pos.z);
            if (lateral.lengthSqr() > 1.0E-6D) lateral = lateral.normalize().scale(0.18D);
            desiredDir = safeDirection(new Vec3(lateral.x, 1.0D, lateral.z), new Vec3(0.0D, 1.0D, 0.0D));
            commandedSpeed = Math.max(v.length(), LASER_CLIMB_SPEED);
        } else {
            // Staging phase: fly to a point directly above the live laser paint point. If the target
            // moves, the staging point moves with it through latestTargetPosition().
            Vec3 overheadPoint = currentTarget.add(0.0D, LASER_APEX_HEIGHT, 0.0D);
            desiredDir = safeDirection(overheadPoint.subtract(pos), new Vec3(0.0D, 1.0D, 0.0D));
            commandedSpeed = Math.max(v.length(), LASER_CRUISE_SPEED);
        }

        Vec3 curDir = v.lengthSqr() > 1.0E-6D ? v.normalize() : desiredDir;
        double angle = Math.acos(Mth.clamp(curDir.dot(desiredDir), -1.0D, 1.0D));
        Vec3 newVel;
        if (angle < 1.0E-4D) {
            newVel = desiredDir.scale(commandedSpeed);
        } else {
            double step = Math.min(angle, Math.toRadians(LASER_TOP_ATTACK_TURN_DEG));
            Vec3 axis = curDir.cross(desiredDir);
            Vec3 turned = axis.lengthSqr() < 1.0E-8D
                    ? curDir.lerp(desiredDir, LASER_TOP_ATTACK_STEER).normalize()
                    : rodriguesRotate(curDir, axis.normalize(), step).normalize();
            newVel = v.lerp(turned.scale(commandedSpeed), LASER_TOP_ATTACK_STEER);
        }

        if (willCrossLaserTarget(pos, newVel, currentTarget)) {
            detonateLaserTopAttack(self, level, currentTarget);
            return;
        }
        applyVelocityAndRotation(self, newVel);
    }

    /** Heavy strike fallback after its original live laser paint disappears. */
    private static void lostTargetClimbTick(RocketEntity self, ServerLevel level) {
        var tag = self.getPersistentData();
        int elapsed = tag.getInt(NBT_STRIKE_LOST_TARGET_CLIMB_TICKS) + 1;
        tag.putInt(NBT_STRIKE_LOST_TARGET_CLIMB_TICKS, elapsed);

        self.setNoGravity(true);
        applyVelocityAndRotation(self, new Vec3(0.0D, STRIKE_LOST_TARGET_CLIMB_SPEED, 0.0D));

        if (elapsed >= STRIKE_LOST_TARGET_CLIMB_TICKS) {
            Vec3 position = self.position();
            WariumExplosionCompat.large(level, position.x, position.y, position.z);
            self.discard();
        }
    }

    private static Vec3 safeDirection(Vec3 vec, Vec3 fallback) {
        if (vec == null || vec.lengthSqr() < 1.0E-8D) return fallback.normalize();
        return vec.normalize();
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean willCrossLaserTarget(Vec3 pos, Vec3 velocity, Vec3 target) {
        if (pos == null || velocity == null || target == null) return false;
        double radius = LASER_TERMINAL_DETONATE_RADIUS;
        if (pos.distanceToSqr(target) <= radius * radius) return true;
        Vec3 next = pos.add(velocity);
        return distancePointToSegmentSqr(target, pos, next) <= radius * radius;
    }

    private static double distancePointToSegmentSqr(Vec3 point, Vec3 start, Vec3 end) {
        Vec3 seg = end.subtract(start);
        double lenSqr = seg.lengthSqr();
        if (lenSqr < 1.0E-8D) return point.distanceToSqr(start);
        double t = Mth.clamp(point.subtract(start).dot(seg) / lenSqr, 0.0D, 1.0D);
        Vec3 closest = start.add(seg.scale(t));
        return point.distanceToSqr(closest);
    }

    private static void detonateLaserTopAttack(RocketEntity self, ServerLevel level, Vec3 hit) {
        if (self == null || level == null || hit == null || self.isRemoved()) return;
        self.setPos(hit.x, hit.y, hit.z);
        sendLaserHitConfirm(self, level);
        if (self.getPersistentData().getBoolean(NBT_HEAVY_STRIKE)) {
            WariumExplosionCompat.large(level, hit.x, hit.y, hit.z);
        } else {
            RocketHitProcedure.execute(level, hit.x, hit.y, hit.z, self);
        }
        self.discard();
    }

    private static void sendLaserHitConfirm(RocketEntity self, ServerLevel level) {
        if (self == null || level == null) return;
        if (!self.getPersistentData().hasUUID(NBT_CONTROLLER)) return;
        UUID controllerId = self.getPersistentData().getUUID(NBT_CONTROLLER);
        ServerPlayer controller = level.getServer().getPlayerList().getPlayer(controllerId);
        if (controller != null) {
            ModNetworking.sendToPlayer(controller, new LaserDesignationHitConfirmS2CPacket());
        }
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
