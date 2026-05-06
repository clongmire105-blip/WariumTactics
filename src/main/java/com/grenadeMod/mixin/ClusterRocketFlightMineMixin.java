package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterSupport;
import net.mcreator.crustychunks.entity.SmallBombProjectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.ClusterRocketFlightTickProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = ClusterRocketFlightTickProcedure.class, remap = false)
public abstract class ClusterRocketFlightMineMixin {
    @Redirect(method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"), remap = false)
    private static boolean wariumtactics$tagSpawnedSubmunition(ServerLevel level, Entity spawned, LevelAccessor world, double x, double y, double z, Entity source) {
        if (MineClusterSupport.isMineCluster(source)) {
            SmallBombProjectileEntity bomblet = new SmallBombProjectileEntity(CrustyChunksModEntities.SMALL_BOMB_PROJECTILE.get(), level);
            bomblet.setPos(spawned.getX(), spawned.getY(), spawned.getZ());
            MineClusterSupport.markMineCluster(bomblet);

            Vec3 motion = spawned.getDeltaMovement();
            double speed = motion.length();
            if (speed < 1.0E-4D) {
                motion = new Vec3(0.0D, -1.0D, 0.0D);
                speed = 0.3D;
            }
            bomblet.shoot(motion.x, motion.y, motion.z, (float) speed, 0.0f);
            return level.addFreshEntity(bomblet);
        }

        return level.addFreshEntity(spawned);
    }
}
