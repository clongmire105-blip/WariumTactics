package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * When seated on VS ships, other mods (including seat/vehicle handlers) may repeatedly
 * re-assert the player's entity as the camera entity. While viewing an RS camera,
 * we must keep the camera entity pinned to the spawned RsRemoteCameraEntity.
 */
@Mixin(Minecraft.class)
public class RsCameraPreventCameraResetMixin {

    @Inject(method = "setCameraEntity(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rs$blockCameraReset(Entity newCameraEntity, CallbackInfo ci) {
        if (!RsCameraClientState.isViewing() && !TvMissileClientState.isViewing()) return;

        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null) return;

        Entity desired;
        if (TvMissileClientState.isViewing()) {
            desired = TvMissileClientState.getOrCreateCameraEntity(mc);
        } else {
            int desiredId = RsCameraClientState.getCameraEntityId();
            if (desiredId < 0) return;
            desired = mc.level.getEntity(desiredId);
        }
        if (desired == null) return;

        // Allow setting to our possessed camera entity; block everything else.
        if (newCameraEntity != desired) {
            ci.cancel();
        }
    }
}
