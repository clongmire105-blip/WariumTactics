package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterSupport;
import net.mcreator.crustychunks.entity.ClusterBombProjectileEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClusterBombProjectileEntity.class, remap = false)
public abstract class ClusterBombProjectileEntityMineMixin {
    @Inject(method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wariumtactics$scatterMineBombletsOnBlockHit(BlockHitResult hit, CallbackInfo ci) {
        ClusterBombProjectileEntity self = (ClusterBombProjectileEntity) (Object) this;
        if (!MineClusterSupport.isMineCluster(self)) return;
        if (self.level() instanceof ServerLevel level) {
            Vec3 pos = hit != null ? hit.getLocation() : self.position();
            Vec3 motion = self.getDeltaMovement();
            MineClusterSupport.spawnMineClusterBomblets(level, pos, motion, 0.3f, 12.0f);
            self.discard();
        }
        ci.cancel();
    }

    @Inject(method = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wariumtactics$scatterMineBombletsOnEntityHit(EntityHitResult hit, CallbackInfo ci) {
        ClusterBombProjectileEntity self = (ClusterBombProjectileEntity) (Object) this;
        if (!MineClusterSupport.isMineCluster(self)) return;
        if (self.level() instanceof ServerLevel level) {
            Vec3 pos = hit != null ? hit.getLocation() : self.position();
            Vec3 motion = self.getDeltaMovement();
            MineClusterSupport.spawnMineClusterBomblets(level, pos, motion, 0.3f, 12.0f);
            self.discard();
        }
        ci.cancel();
    }
}