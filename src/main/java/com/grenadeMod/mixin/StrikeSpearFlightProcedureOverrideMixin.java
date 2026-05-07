package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.mcreator.crustychunks.procedures.StrikeSpearFlightProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = StrikeSpearFlightProcedure.class, remap = false)
public abstract class StrikeSpearFlightProcedureOverrideMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$overrideWithRsGuidance(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || entity == null || level.isClientSide) return;

        ServerPlayer controller = findCameraControllerForProjectile(level, entity);
        if (controller == null) return;

        Vec3 desiredDir = getRsCameraLookDirection(level, controller);
        if (desiredDir.lengthSqr() < 1.0e-6) return;

        Vec3 v = entity.getDeltaMovement();
        double speed = Math.max(v.length(), 1.25D);
        Vec3 guided = desiredDir.normalize().scale(speed);

        entity.setDeltaMovement(guided);
        entity.hasImpulse = true;

        float yRot = (float) (Mth.atan2(guided.x, guided.z) * (180F / Math.PI));
        float xRot = (float) (Mth.atan2(guided.y, guided.horizontalDistance()) * (180F / Math.PI));
        entity.setYRot(yRot);
        entity.setXRot(xRot);

        // Skip the original Warium StrikeSpearFlightProcedure to avoid it immediately re-applying stock guidance.
        ci.cancel();
    }

    private static ServerPlayer findCameraControllerForProjectile(ServerLevel level, Entity projectile) {
        BlockPos launcherPos;
        try {
            var tag = projectile.getPersistentData();
            if (!tag.contains("LX") || !tag.contains("LY") || !tag.contains("LZ")) return null;
            launcherPos = BlockPos.containing(tag.getDouble("LX"), tag.getDouble("LY"), tag.getDouble("LZ"));
        } catch (Throwable ignored) {
            return null;
        }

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
            var view = entry.getValue();
            if (view == null) continue;
            if (!view.cameraDim().equals(level.dimension())) continue;
            if (!view.cameraPos().equals(cameraPos)) continue;
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player != null) return player;
        }
        return null;
    }

    private static Vec3 getRsCameraLookDirection(ServerLevel level, ServerPlayer controller) {
        var viewing = RsCameraViewState.get(controller);
        if (viewing == null) return controller.getLookAngle();
        float yawOff = RsCameraAimState.getYaw(controller.getUUID());
        float pitchOff = RsCameraAimState.getPitch(controller.getUUID());
        return RsCameraWeaponAimBridge.computeLookWorldFromCamera(level, viewing.cameraPos(), yawOff, pitchOff);
    }
}
