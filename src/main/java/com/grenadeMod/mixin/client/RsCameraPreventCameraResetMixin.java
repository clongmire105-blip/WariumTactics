package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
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
        if (!RsCameraClientState.isViewing()) return;

        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null) return;

        int desiredId = RsCameraClientState.getCameraEntityId();
        if (desiredId < 0) return;

        Entity desired = mc.level.getEntity(desiredId);
        if (desired == null) return;

        // Allow setting to our remote camera entity; block everything else.
        if (newCameraEntity != desired) {
            ci.cancel();
        }
    }
}
