package com.grenadeMod.mixin;

import com.grenadeMod.compat.HydraWhitePhosphorusCloudEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.BlockHitResult;
import net.mcreator.crustychunks.entity.PhosphorusParticleEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = PhosphorusParticleEntity.class, remap = false)
public abstract class PhosphorusParticleWpCloudMixin {
    private static final String WT_WP_CLOUD_SPAWNED = "WT_WpCloudSpawned";

    @Inject(method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V", at = @At("TAIL"), remap = false)
    private void wariumtactics$spawnWpCloud(BlockHitResult result, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!(self.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (self.getPersistentData().getBoolean(WT_WP_CLOUD_SPAWNED)) {
            return;
        }
        self.getPersistentData().putBoolean(WT_WP_CLOUD_SPAWNED, true);

        Entity owner = self instanceof Projectile projectile ? projectile.getOwner() : null;
        HydraWhitePhosphorusCloudEntity.spawnFromPhosphorus(serverLevel, result.getLocation(), owner);
    }
}
