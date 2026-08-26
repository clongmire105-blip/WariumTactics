package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides Valkyrien Warium's world-space radar/pilot HUD while the TV missile owns
 * the camera. This prevents the seated pilot HUD from drawing over the missile reticle.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.RadarHUDProcedure", remap = false)
public abstract class TvMissileSuppressWariumVsRadarHudMixin {
    @Inject(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$hideRadarHudDuringTvMissile(LevelAccessor level, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (TvMissileClientState.isViewing()) {
            ci.cancel();
        }
    }
}
