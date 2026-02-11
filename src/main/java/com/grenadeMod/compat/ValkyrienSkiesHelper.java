package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Iterator;

public class ValkyrienSkiesHelper {

    private static final String VS_GAME_UTILS = "org.valkyrienskies.mod.common.VSGameUtilsKt";
    private static Method getShipObjectWorld;
    private static Method getAllShips;
    private static Method getLoadedShips;
    private static Method getShipManagingPos;
    private static Method getInertiaData;
    private static Method getCenterOfMassInWorld;
    private static Method getShipsIntersecting;

    private static Method vecX, vecY, vecZ;


    public static Iterable<?> getLoadedShips(Level level) {
        try {
            Object shipWorld = getShipObjectWorld(level);
            if (shipWorld == null) return Collections.emptyList();
            
            if (getLoadedShips == null) {
                // ShipObjectWorld.getLoadedShips()
                getLoadedShips = shipWorld.getClass().getMethod("getLoadedShips");
                getLoadedShips.setAccessible(true);
            }
            return (Iterable<?>) getLoadedShips.invoke(shipWorld);
        } catch (Exception e) {
            System.out.println("[DEBUG_LOG] Exception in getLoadedShips: " + e);
            e.printStackTrace();
            return Collections.emptyList();
        }
    }

    public static String getShipName(Object ship) {
        if (ship == null) return "Unknown Ship";
        try {
            // Try methods directly on the ship object
            String name = tryMethods(ship, "getSlug", "slug", "getName", "getShipName", "getId");
            if (name != null) return name;

            // Try metadata if it exists
            try {
                Method getMetadata = ship.getClass().getMethod("getMetadata");
                getMetadata.setAccessible(true);
                Object metadata = getMetadata.invoke(ship);
                if (metadata != null) {
                    name = tryMethods(metadata, "getSlug", "slug", "getName");
                    if (name != null) return name;
                }
            } catch (Throwable ignored) {}

            return "Unknown Ship";
        } catch (Exception e) {
            return "Unknown Ship";
        }
    }

    private static String tryMethods(Object obj, String... names) {
        for (String name : names) {
            try {
                Method m = obj.getClass().getMethod(name);
                m.setAccessible(true);
                Object res = m.invoke(obj);
                if (res != null) return res.toString();
            } catch (Throwable ignored) {}
        }
        return null;
    }


    public static boolean isAnyShipAtPos(Level level, BlockPos pos) {
        try {
            Object ship = getShipManagingPos(level, pos);
            if (ship != null) {
                System.out.println("[DEBUG_LOG] Ship detected via getShipManagingPos at " + pos + ": " + ship);
                return true;
            }

            // Fallback: Check if any ship's AABB intersects this block position
            // getShipsIntersecting(level, AABB)
            Iterable<?> ships = getShipsIntersecting(level, new net.minecraft.world.phys.AABB(pos));
            if (ships != null) {
                Iterator<?> it = ships.iterator();
                if (it.hasNext()) {
                    System.out.println("[DEBUG_LOG] Ship detected via getShipsIntersecting at " + pos);
                    return true;
                }
            }

        } catch (Exception e) {
            System.out.println("[DEBUG_LOG] Exception in isAnyShipAtPos at " + pos + ": " + e);
            e.printStackTrace();
        }
        return false;
    }

    private static Iterable<?> getShipsIntersecting(Level level, net.minecraft.world.phys.AABB aabb) throws Exception {
        if (getShipsIntersecting == null) {
            Class<?> cls = Class.forName(VS_GAME_UTILS);
            // VSGameUtilsKt.getShipsIntersecting(Level level, AABB aabb)
            getShipsIntersecting = cls.getMethod("getShipsIntersecting", Level.class, net.minecraft.world.phys.AABB.class);
            getShipsIntersecting.setAccessible(true);
        }
        return (Iterable<?>) getShipsIntersecting.invoke(null, level, aabb);
    }

    private static Object getShipManagingPos(Level level, BlockPos pos) throws Exception {
        if (getShipManagingPos == null) {
            Class<?> cls = Class.forName(VS_GAME_UTILS);
            // VSGameUtilsKt.getShipManagingPos(Level level, BlockPos pos)
            getShipManagingPos = cls.getMethod("getShipManagingPos", Level.class, BlockPos.class);
            getShipManagingPos.setAccessible(true);
        }
        return getShipManagingPos.invoke(null, level, pos);
    }

    private static Object getShipObjectWorld(Level level) throws Exception {
        if (getShipObjectWorld == null) {
            Class<?> cls = Class.forName(VS_GAME_UTILS);
            getShipObjectWorld = cls.getMethod("getShipObjectWorld", Level.class);
            getShipObjectWorld.setAccessible(true);
        }
        return getShipObjectWorld.invoke(null, level);
    }

    private static Iterable<?> getAllShips(Object shipWorld) throws Exception {
        if (getAllShips == null) {
            getAllShips = shipWorld.getClass().getMethod("getAllShips");
            getAllShips.setAccessible(true);
        }
        return (Iterable<?>) getAllShips.invoke(shipWorld);
    }

    private static Vec3 getCenterOfMassInWorld(Object ship) throws Exception {
        // We want the transform to get the center of mass in world coordinates
        // Ship has getTransform() which returns ShipTransform
        // ShipTransform has getCenterOfMassInWorld()
        
        Method getTransform = ship.getClass().getMethod("getTransform");
        getTransform.setAccessible(true);
        Object transform = getTransform.invoke(ship);
        if (transform == null) {
            System.out.println("[DEBUG_LOG] transform is null for ship " + ship);
            return null;
        }

        // Try getCenterOfMassInWorld first
        Object vec = null;
        try {
            Method getCOM = transform.getClass().getMethod("getCenterOfMassInWorld");
            getCOM.setAccessible(true);
            vec = getCOM.invoke(transform);
        } catch (NoSuchMethodException e) {
            // Fallback: inertiaData might still be useful if Transform doesn't have it directly
            System.out.println("[DEBUG_LOG] getCenterOfMassInWorld not found on transform, trying inertiaData");
            Method getInertia = ship.getClass().getMethod("getInertiaData");
            getInertia.setAccessible(true);
            Object inertia = getInertia.invoke(ship);
            if (inertia != null) {
                Method getCOM = inertia.getClass().getMethod("getCenterOfMassInWorld");
                getCOM.setAccessible(true);
                vec = getCOM.invoke(inertia);
            }
        }

        if (vec == null) {
            System.out.println("[DEBUG_LOG] COM vec is null for ship " + ship);
            return null;
        }

        return new Vec3(callVec(vec, 'x'), callVec(vec, 'y'), callVec(vec, 'z'));
    }

    private static double callVec(Object vec, char axis) throws Exception {
        Method m;
        String methodName = String.valueOf(axis); // JOML often uses x(), y(), z()
        try {
            m = vec.getClass().getMethod(methodName);
        } catch (NoSuchMethodException e) {
            // Fallback to getX(), getY(), getZ()
            methodName = "get" + Character.toUpperCase(axis);
            m = vec.getClass().getMethod(methodName);
        }
        m.setAccessible(true);
        return ((Number) m.invoke(vec)).doubleValue();
    }
}
