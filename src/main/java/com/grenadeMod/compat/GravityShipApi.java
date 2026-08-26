package com.grenadeMod.compat;

import com.grenadeMod.compat.turret.TurretGravityRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Direct bridge into WariumVS GravityInducedShips attachment. */
final class GravityShipApi {
    private GravityShipApi() {}

    static double getShipGravityIfPossible(Level level, BlockPos shaftPos) {
        return TurretGravityRuntime.getStoredOrLiveGravity(level, shaftPos);
    }

    static void setShipGravityIfPossible(Level level, BlockPos shaftPos, double gravity) {
        TurretGravityRuntime.setStoredGravityAndApply(level, shaftPos, gravity);
    }
}
