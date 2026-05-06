package com.grenadeMod.compat;

import net.mcreator.valkyrienwarium.ships.GravityInducedShips;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Direct bridge into WariumVS GravityInducedShips attachment. */
final class GravityShipApi {
    private GravityShipApi() {}

    static double getShipGravityIfPossible(Level level, BlockPos shaftPos) {
        try {
            GravityInducedShips gis = GravityInducedShips.get(level, shaftPos);
            if (gis == null) return 1.0;
            Number out = gis.getGravity();
            return out != null ? out.doubleValue() : 1.0;
        } catch (Throwable ignored) {
            return 1.0;
        }
    }

    static void setShipGravityIfPossible(Level level, BlockPos shaftPos, double gravity) {
        try {
            GravityInducedShips gis = GravityInducedShips.get(level, shaftPos);
            if (gis == null) return;
            gis.setGravity(Double.valueOf(gravity));
        } catch (Throwable ignored) {
        }
    }
}
