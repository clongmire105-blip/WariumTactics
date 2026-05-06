package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterSupport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.mcreator.crustychunks.procedures.ClusterBombTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ClusterBombTickProcedure.class, remap = false)
public abstract class ClusterBombTickMineMixin {
    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false
    )
    private static boolean wariumtactics$tagSpawnedMineBomblets(ServerLevel level, Entity spawned, LevelAccessor world, double x, double y, double z, Entity source) {
        if (MineClusterSupport.isMineCluster(source)) {
            MineClusterSupport.markMineCluster(spawned);
        }
        return level.addFreshEntity(spawned);
    }
}
