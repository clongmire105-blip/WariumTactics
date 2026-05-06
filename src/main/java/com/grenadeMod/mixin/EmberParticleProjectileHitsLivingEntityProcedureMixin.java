package com.grenadeMod.mixin;

import com.grenadeMod.compat.HydraWhitePhosphorusPayload;
import net.mcreator.crustychunks.procedures.EmberParticleProjectileHitsLivingEntityProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Makes flamethrower embers apply the same bonus WP fire-tick damage status used by Hydra WP payloads.
 */
@Mixin(value = EmberParticleProjectileHitsLivingEntityProcedure.class, remap = false)
public abstract class EmberParticleProjectileHitsLivingEntityProcedureMixin {
    private static final int FLAMETHROWER_WP_BURN_TICKS = 120;
    private static final int FLAMETHROWER_WP_FIRE_SECONDS = 6;

    @Inject(method = "execute", at = @At("TAIL"), remap = false)
    private static void wariumtactics$applyWpBurn(LevelAccessor level, Entity target, Entity projectile, CallbackInfo ci) {
        if (!(target instanceof LivingEntity living) || living.level().isClientSide()) {
            return;
        }

        HydraWhitePhosphorusPayload.markWhitePhosphorusBurn(living, FLAMETHROWER_WP_BURN_TICKS);
        living.setSecondsOnFire(FLAMETHROWER_WP_FIRE_SECONDS);
    }
}
