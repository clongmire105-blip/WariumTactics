package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;

/** Reflection bridge into WariumVS GravityInducedShips attachment. */
final class GravityShipApi {
    private GravityShipApi() {}

    private static Method m_get;
    private static Method m_getGravity;
    private static Method m_setGravity;

    static double getShipGravityIfPossible(Level level, BlockPos shaftPos) {
        try {
            Object gis = getGravityInducedShips(level, shaftPos);
            if (gis == null) return 1.0;
            if (m_getGravity == null) {
                m_getGravity = gis.getClass().getMethod("getGravity");
                m_getGravity.setAccessible(true);
            }
            Object out = m_getGravity.invoke(gis);
            if (out instanceof Number n) return n.doubleValue();
            return 1.0;
        } catch (Throwable ignored) {
            return 1.0;
        }
    }

    static void setShipGravityIfPossible(Level level, BlockPos shaftPos, double gravity) {
        try {
            Object gis = getGravityInducedShips(level, shaftPos);
            if (gis == null) return;
            if (m_setGravity == null) {
                m_setGravity = gis.getClass().getMethod("setGravity", Number.class);
                m_setGravity.setAccessible(true);
            }
            m_setGravity.invoke(gis, Double.valueOf(gravity));
        } catch (Throwable ignored) {
        }
    }

    private static Object getGravityInducedShips(Level level, BlockPos pos) throws Exception {
        if (m_get == null) {
            Class<?> c = Class.forName("net.mcreator.valkyrienwarium.ships.GravityInducedShips");
            m_get = c.getMethod("get", Level.class, BlockPos.class);
            m_get.setAccessible(true);
        }
        return m_get.invoke(null, level, pos);
    }
}
