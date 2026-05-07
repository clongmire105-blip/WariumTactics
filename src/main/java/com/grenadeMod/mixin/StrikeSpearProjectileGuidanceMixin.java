package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = StrikeSpearProjectileEntity.class, remap = false)
public abstract class StrikeSpearProjectileGuidanceMixin {
    private static final double MAX_TURN_DEG_PER_TICK = 5.5;
    private static final double STEER_SMOOTH = 0.4;

    @Inject(method = "m_8119_()V", at = @At("TAIL"), remap = false)
    private void wariumtactics$cameraGuideStrikeSpear(CallbackInfo ci) {
        StrikeSpearProjectileEntity self = (StrikeSpearProjectileEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) return;
        if (!(level instanceof ServerLevel serverLevel)) return;

        ServerPlayer controller = findCameraControllerForProjectile(self, serverLevel);
        if (controller == null) return;

        Vec3 desiredDir = getRsCameraLookDirection(serverLevel, controller);
        if (desiredDir.lengthSqr() < 1.0e-6) return;
        desiredDir = desiredDir.normalize();

        Vec3 v = self.getDeltaMovement();
        double speed = v.length();
        if (speed < 0.05) return;

        Vec3 curDir = v.normalize();
        double dot = Mth.clamp(curDir.dot(desiredDir), -1.0, 1.0);
        double angle = Math.acos(dot);
        if (angle < 1.0e-4) return;

        double step = Math.min(angle, Math.toRadians(MAX_TURN_DEG_PER_TICK));
        Vec3 axis = curDir.cross(desiredDir);
        Vec3 turnedDir;
        if (axis.lengthSqr() < 1.0e-8) {
            turnedDir = curDir.lerp(desiredDir, STEER_SMOOTH).normalize();
        } else {
            turnedDir = rodriguesRotate(curDir, axis.normalize(), step).normalize();
        }

        Vec3 newVel = v.lerp(turnedDir.scale(speed), STEER_SMOOTH);
        self.setDeltaMovement(newVel);
        self.hasImpulse = true;

        Vec3 d = newVel.normalize();
        float yRot = (float) (Mth.atan2(d.x, d.z) * (180F / Math.PI));
        float xRot = (float) (Mth.atan2(d.y, d.horizontalDistance()) * (180F / Math.PI));
        self.setYRot(yRot);
        self.setXRot(xRot);
    }

    private static ServerPlayer findCameraControllerForProjectile(StrikeSpearProjectileEntity projectile, ServerLevel level) {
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

        for (var entry : RsCameraViewState.getViewingEntries()) {
            UUID playerId = entry.getKey();
            RsCameraViewState.Entry view = entry.getValue();
            if (view == null) continue;
            if (!view.cameraDim().equals(level.dimension())) continue;
            if (!view.cameraPos().equals(cameraPos)) continue;
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(playerId);
            if (p != null) return p;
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

    private static Vec3 getRsCameraLookDirection(ServerLevel level, ServerPlayer controller) {
        RsCameraViewState.Entry viewing = RsCameraViewState.get(controller);
        if (viewing == null) return controller.getLookAngle();
        float yawOff = RsCameraAimState.getYaw(controller.getUUID());
        float pitchOff = RsCameraAimState.getPitch(controller.getUUID());
        return RsCameraWeaponAimBridge.computeLookWorldFromCamera(level, viewing.cameraPos(), yawOff, pitchOff);
    }

    private static Vec3 rodriguesRotate(Vec3 v, Vec3 axis, double theta) {
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return v.scale(cos)
                .add(axis.cross(v).scale(sin))
                .add(axis.scale(axis.dot(v) * (1.0 - cos)));
    }
}
