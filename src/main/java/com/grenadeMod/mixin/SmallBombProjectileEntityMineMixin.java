package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterSupport;
import net.mcreator.crustychunks.entity.SmallBombProjectileEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SmallBombProjectileEntity.class, remap = false)
public abstract class SmallBombProjectileEntityMineMixin {
    @Inject(method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wariumtactics$placeMineOnBlockHit(BlockHitResult hit, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (MineClusterSupport.handleTaggedSmallBombBlockHit(hit, self)) {
            ci.cancel();
        }
    }

    @Inject(method = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wariumtactics$placeMineOnEntityHit(EntityHitResult hit, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (hit != null && self.level() instanceof net.minecraft.server.level.ServerLevel level
                && MineClusterSupport.isMineCluster(self)
                && MineClusterSupport.tryPlaceNearEntity(level, self)) {
            self.discard();
            ci.cancel();
        }
    }
}
