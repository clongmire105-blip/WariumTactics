package com.grenadeMod.procedures;

import net.mcreator.crustychunks.entity.FlameThrowerEmberEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.BurnBlockProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * Copy of Warium's GasolineExplosionProcedure, but with a smaller radius.
 * Original radius check was < 3.0; this version uses < 1.5 (50% smaller radius).
 */
public class WariumTacticsGasolineExplosionProcedure {

    // 50% smaller than Warium's default 3.0 radius
    private static final double RADIUS = 1.5D;

    // Keep ember spam identical to base Warium so it "feels" the same
    private static final int EMBER_COUNT = 50;

    public static void execute(LevelAccessor world, double x, double y, double z) {
        // Base Warium loops a bigger cube and uses a radius check. We keep the same structure for identical "shape",
        // but change the radius threshold.
        double dx = -4.0D;
        for (int i = 0; i < 8; i++) {
            double dy = -3.0D;
            for (int j = 0; j < 4; j++) {
                double dz = -4.0D;
                for (int k = 0; k < 8; k++) {

                    // Original: sqrt(dx^2 + dz^2) < 3.0
                    // New:      sqrt(dx^2 + dz^2) < 1.5
                    double dist = Math.sqrt(Math.pow(dx, 2.0D) + Math.pow(dz, 2.0D));
                    if (dist < RADIUS) {
                        BurnBlockProcedure.execute(world, x + dx, y + dy, z + dz);
                    }

                    dz += 1.0D;
                }
                dy += 1.0D;
            }
            dx += 1.0D;
        }

        // Base Warium clears the impact block (set air). Keep that.
        world.destroyBlock(net.minecraft.core.BlockPos.containing(x, y, z), false);

        // Base Warium spawns 50 "FlameThrowerEmberEntity" projectiles going upward.
        if (world instanceof ServerLevel serverLevel) {
            for (int n = 0; n < EMBER_COUNT; n++) {
                Projectile ember = new FlameThrowerEmberEntity(CrustyChunksModEntities.FLAME_THROWER_EMBER.get(), serverLevel);

                ember.setPos(x, y, z);
                ember.shoot(0.0D, 1.0D, 0.0D, 0.2F, 180.0F);
                serverLevel.addFreshEntity(ember);
            }
        }
    }
}
