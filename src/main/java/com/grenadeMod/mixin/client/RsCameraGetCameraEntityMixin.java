package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * When the player is riding a VS seat/ship, other code may continuously reset the camera back to the player.
 * Tallyho avoids this by pinning the camera entity while "possessing" a remote camera.
 *
 * This mixin makes the camera entity getter return our remote camera entity while viewing.
 * That prevents POV from snapping back to the seat, without relying on setCameraEntity calls.
 */
@Mixin(Minecraft.class)
public abstract class RsCameraGetCameraEntityMixin {

    @Inject(method = "getCameraEntity()Lnet/minecraft/world/entity/Entity;", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rsCameraOverrideCameraEntity(CallbackInfoReturnable<Entity> cir) {
        if (!RsCameraClientState.isViewing() && !TvMissileClientState.isViewing()) return;

        Minecraft mc = (Minecraft) (Object) this;
        if (mc.level == null) return;

        if (TvMissileClientState.isViewing()) {
            Entity e = TvMissileClientState.getOrCreateCameraEntity(mc);
            if (e != null) {
                cir.setReturnValue(e);
            }
            return;
        }

        int id = RsCameraClientState.getCameraEntityId();
        if (id < 0) return;

        Entity e = mc.level.getEntity(id);
        if (e != null) {
            cir.setReturnValue(e);
        }
    }
}
