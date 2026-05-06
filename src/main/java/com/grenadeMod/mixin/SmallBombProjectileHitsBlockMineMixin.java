package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterSupport;
import net.mcreator.crustychunks.procedures.SmallBombProjectileHitsBlockProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SmallBombProjectileHitsBlockProcedure.class, remap = false)
public abstract class SmallBombProjectileHitsBlockMineMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$placeMineInsteadOfExploding(LevelAccessor world, Entity entity, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level) || entity == null || !MineClusterSupport.isMineCluster(entity)) return;
        if (MineClusterSupport.tryPlaceNearEntity(level, entity)) {
            entity.discard();
            ci.cancel();
        }
    }
}
