package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.UUID;

/**
 * Direct RS-camera guidance for Warium strike spear projectiles.
 *
 * Warium's stock strike spear flight reads laser tags from the launcher block entity.
 * That path is fragile for remote-camera guidance because the projectile can miss the
 * laser-tag handoff or stock Warium can ignore the laser vector while the launcher's
 * native X/Z aim values are neutral. This mixin keeps the normal launch behavior, but
 * while a linked RS camera is actively being viewed it turns the projectile toward the
 * center of that camera's screen every server tick.
 */
@Mixin(value = StrikeSpearProjectileEntity.class, remap = false)
public abstract class StrikeSpearCameraGuidanceMixin {

    private static final double MAX_TURN_DEG_PER_TICK = 7.5;
    private static final double STEER_SMOOTH = 0.45;
    private static final double EPSILON = 1.0e-6;

    // StrikeSpearProjectileEntity#tick is named m_8119_()V in the shipped Warium jar.
    @Inject(method = "m_8119_()V", at = @At("TAIL"), remap = false)
    private void wt_cameraGuidanceTick(CallbackInfo ci) {
        StrikeSpearProjectileEntity self = (StrikeSpearProjectileEntity) (Object) this;
        Level rawLevel = self.level();
        if (rawLevel.isClientSide || !(rawLevel instanceof ServerLevel level)) return;

        CameraGuidanceTarget target = findCameraGuidanceTarget(level, self);
        if (target == null) return;

        Vec3 v = self.getDeltaMovement();
        double speed = v.length();
        if (speed < 0.05) return;

        Vec3 desiredDir;
        try {
            desiredDir = RsCameraWeaponAimBridge.computeLookWorldFromCamera(
                    level,
                    target.cameraPos(),
                    RsCameraAimState.getYaw(target.playerId()),
                    RsCameraAimState.getPitch(target.playerId())
            );
        } catch (Throwable ignored) {
            return;
        }
        if (desiredDir.lengthSqr() < EPSILON) return;
        desiredDir = desiredDir.normalize();

        Vec3 curDir = v.normalize();
        double dot = Mth.clamp(curDir.dot(desiredDir), -1.0, 1.0);
        double angle = Math.acos(dot);
        if (angle < 1.0e-4) return;

        double maxTurn = Math.toRadians(MAX_TURN_DEG_PER_TICK);
        double step = Math.min(angle, maxTurn);
        Vec3 axis = curDir.cross(desiredDir);

        Vec3 newVel;
        if (axis.lengthSqr() < 1.0e-8) {
            newVel = v.lerp(desiredDir.scale(speed), STEER_SMOOTH);
        } else {
            Vec3 turnedDir = rodriguesRotate(curDir, axis.normalize(), step).normalize();
            newVel = v.lerp(turnedDir.scale(speed), STEER_SMOOTH);
        }

        applyVelocityAndRotation(self, newVel);
    }

    private record CameraGuidanceTarget(UUID playerId, BlockPos cameraPos) {}

    private static CameraGuidanceTarget findCameraGuidanceTarget(ServerLevel level, Entity projectile) {
        BlockPos launcherPos = readLauncherPos(projectile);
        if (launcherPos == null) return null;

        BlockPos cameraPos;
        try {
            cameraPos = RsCameraAimLinkSavedData.get(level).getCameraForWeapon(launcherPos);
        } catch (Throwable ignored) {
            return null;
        }
        if (cameraPos == null) return null;

        if (!(level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity camBe)) return null;
        if (!camBe.hasRemoteWeaponsComputerUpgrade() || !camBe.hasLaserDesignatorUpgrade()) return null;

        for (Map.Entry<UUID, RsCameraViewState.Entry> entry : RsCameraViewState.getViewingEntries()) {
            RsCameraViewState.Entry viewing = entry.getValue();
            if (viewing == null) continue;
            if (!viewing.cameraDim().equals(level.dimension())) continue;
            if (!viewing.cameraPos().equals(cameraPos)) continue;

            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null) return new CameraGuidanceTarget(entry.getKey(), cameraPos);
        }

        return null;
    }

    private static BlockPos readLauncherPos(Entity projectile) {
        try {
            var tag = projectile.getPersistentData();
            if (!tag.contains("LX") || !tag.contains("LY") || !tag.contains("LZ")) return null;
            return BlockPos.containing(tag.getDouble("LX"), tag.getDouble("LY"), tag.getDouble("LZ"));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vec3 rodriguesRotate(Vec3 v, Vec3 axis, double theta) {
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return v.scale(cos)
                .add(axis.cross(v).scale(sin))
                .add(axis.scale(axis.dot(v) * (1.0 - cos)));
    }

    private static void applyVelocityAndRotation(Entity self, Vec3 newVel) {
        self.setDeltaMovement(newVel);
        self.hasImpulse = true;

        Vec3 d = newVel.normalize();
        float yRot = (float) (Mth.atan2(d.x, d.z) * (180F / Math.PI));
        float xRot = (float) (Mth.atan2(d.y, d.horizontalDistance()) * (180F / Math.PI));
        self.setYRot(yRot);
        self.setXRot(xRot);
    }
}
