package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hides Valkyrien Warium's pilot speed/throttle HUD while the player is looking
 * through the TV missile camera. The local player can still remain seated; only
 * the overlay condition is suppressed.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.SPDDisplayOverlayIngameProcedure", remap = false)
public abstract class TvMissileSuppressWariumVsSpeedHudMixin {
    @Inject(method = "execute(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$hideSpeedHudDuringTvMissile(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (TvMissileClientState.isViewing()) {
            cir.setReturnValue(false);
        }
    }
}
