package com.grenadeMod.compat;

import net.mcreator.crustychunks.entity.RocketEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;

/**
 * Owned heavy-strike ordnance projectile. Extending Warium's rocket preserves its
 * launch, collision, countermeasure, and shoot-down behavior while giving the
 * strike warhead its own entity type and renderer.
 */
public class StrikeOrdinanceMissileEntity extends RocketEntity {
    public StrikeOrdinanceMissileEntity(EntityType<? extends StrikeOrdinanceMissileEntity> type, Level level) {
        super(type, level);
    }

    public StrikeOrdinanceMissileEntity(EntityType<? extends StrikeOrdinanceMissileEntity> type,
                                        double x, double y, double z, Level level) {
        super(type, x, y, z, level);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && !this.isRemoved() && this.level() instanceof ServerLevel serverLevel) {
            double flightTime = this.getPersistentData().getDouble("Time");
            if (flightTime <= 180.0D) {
                MineClusterSupport.emitNativeClusterRocketFlightEffects(serverLevel, this, flightTime);
            }
        }
    }
}
