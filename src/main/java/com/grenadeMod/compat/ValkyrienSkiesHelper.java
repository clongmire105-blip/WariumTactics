package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Valkyrien Skies compatibility helpers.
 *
 * Dedicated-server reality:
 *  - VS utility methods / signatures vary across builds (especially dedicated server).
 *  - Some "getShipsIntersecting" calls can validly return empty even when a ship is nearby (API semantics differ).
 *
 * Strategy:
 *  1) Try VSGameUtils "managing pos" and "ships intersecting" fast paths (best when available).
 *  2) If they return no ships, fall back to iterating loaded ships and intersecting against each ship's WORLD AABB
 *     (resolved via reflection, supports AABBd or AABB-like returns).
 *
 * This file also keeps legacy methods used elsewhere in the project:
 *   getLoadedShips(Level), getShipName(Object), toWorldCoordinates(Level, Vec3)
 */
public class ValkyrienSkiesHelper {

    // VS has moved these helpers across releases.
    private static final String[] VS_GAME_UTILS_CANDIDATES = new String[] {
            "org.valkyrienskies.mod.common.VSGameUtilsKt",
            "org.valkyrienskies.mod.common.util.VSGameUtilsKt",
            "org.valkyrienskies.mod.common.util.VSGameUtils"
    };

    private static Class<?> VS_UTILS_CLASS;
    private static boolean warnedOnce;

    private static Method m_getShipObjectWorld;
    private static Method m_getLoadedShips;

    private static Method m_getShipManagingPos;
    private static Method m_getShipsIntersecting;

    private static Method m_toWorldCoordinates;

    // Fallback: cache "world AABB getter" per ship class
    private static final Map<Class<?>, Method> SHIP_WORLD_AABB_GETTER = new ConcurrentHashMap<>();

    // If you want one-time debug on dedicated server, launch with:
    //   -Dwariumtactics.vsdebug=true
    private static final boolean VS_DEBUG = Boolean.getBoolean("wariumtactics.vsdebug");

    private static Class<?> utilsClass() throws ClassNotFoundException {
        if (VS_UTILS_CLASS != null) return VS_UTILS_CLASS;
        for (String name : VS_GAME_UTILS_CANDIDATES) {
            try {
                VS_UTILS_CLASS = Class.forName(name);
                if (VS_DEBUG) System.out.println("[WT][VS] Using utils class: " + name);
                return VS_UTILS_CLASS;
            } catch (ClassNotFoundException ignored) {}
        }
        throw new ClassNotFoundException("No VSGameUtils* class found (VS2 not present or package changed)");
    }

    private static void warnOnce(String msg, Exception e) {
        if (warnedOnce) return;
        warnedOnce = true;
        System.out.println("[WT][VS] " + msg + " : " + e);
    }

    /** Find a public static 1-param method by exact name that can accept the runtime Level instance. */
    private static Method findStatic1ParamAcceptingLevel(String preferredName, Level level) throws Exception {
        Class<?> cls = utilsClass();
        Class<?> runtime = level.getClass();

        Method levelParamFallback = null;

        for (Method m : cls.getMethods()) {
            if (!m.getName().equals(preferredName)) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 1) continue;

            // Exact/runtime-compatible first (e.g., ServerLevel when running dedicated server).
            if (p[0].isAssignableFrom(runtime)) {
                m.setAccessible(true);
                return m;
            }

            // Keep a generic Level overload as fallback, but don't select it over a runtime match.
            if (p[0] == Level.class) {
                levelParamFallback = m;
            }
        }

        if (levelParamFallback != null) {
            levelParamFallback.setAccessible(true);
            return levelParamFallback;
        }

        // fallback: any 1-param overload with the right name
        for (Method m : cls.getMethods()) {
            if (!m.getName().equals(preferredName)) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 1) continue;
            m.setAccessible(true);
            return m;
        }

        throw new NoSuchMethodException("No matching " + preferredName + "(?) in " + cls.getName());
    }

    /** Find a public static method by exact name OR contains, with 2 params and exact second param type. */
    private static Method findStatic2ParamFuzzy(String preferredName, String containsName, Class<?> secondParam) throws Exception {
        Class<?> cls = utilsClass();

        // exact name first
        for (Method m : cls.getMethods()) {
            if (!m.getName().equals(preferredName)) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 2) continue;
            if (p[1] != secondParam) continue;
            m.setAccessible(true);
            return m;
        }

        // contains fallback
        for (Method m : cls.getMethods()) {
            if (!m.getName().contains(containsName)) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length != 2) continue;
            if (p[1] != secondParam) continue;
            m.setAccessible(true);
            return m;
        }

        throw new NoSuchMethodException("No matching " + preferredName + "(?, " + secondParam.getName() + ") in " + cls.getName());
    }

    private static Object getShipObjectWorld(Level level) throws Exception {
        if (m_getShipObjectWorld == null) {
            m_getShipObjectWorld = findStatic1ParamAcceptingLevel("getShipObjectWorld", level);
        }
        return m_getShipObjectWorld.invoke(null, level);
    }

    /** Used by RadarSlugFilterFeature and also by our fallback ship detection. */
    public static Iterable<?> getLoadedShips(Level level) {
        try {
            Object shipWorld = getShipObjectWorld(level);
            if (shipWorld == null) return Collections.emptyList();

            if (m_getLoadedShips == null) {
                m_getLoadedShips = shipWorld.getClass().getMethod("getLoadedShips");
                m_getLoadedShips.setAccessible(true);
            }
            Object out = m_getLoadedShips.invoke(shipWorld);
            if (out instanceof Iterable<?> it) return it;
            if (out instanceof Iterator<?> i) {
                @SuppressWarnings({"rawtypes", "unchecked"})
                Iterable wrap = (Iterable) new Iterable() {
                    @Override public Iterator iterator() { return (Iterator) i; }
                };
                return wrap;
            }
            return Collections.emptyList();
        } catch (Exception e) {
            warnOnce("getLoadedShips failed (ships will not be detected)", e);
            return Collections.emptyList();
        }
    }

    /** One-block-radius ship detection used by HeavyMineBlock. */
    public static boolean isAnyShipWithin(Level level, BlockPos pos, double horizontalRadius, double verticalRadius) {
        if (level == null || pos == null) return false;

        // World AABB centered at block center, expanded.
        AABB aabb = new AABB(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
        ).inflate(horizontalRadius, verticalRadius, horizontalRadius);

        // ----- Fast path: VS utility calls -----
        try {
            Object ship = getShipManagingPos(level, pos);
            if (ship != null) return true;

            Iterable<?> ships = getShipsIntersecting(level, aabb);
            if (ships != null) {
                Iterator<?> it = ships.iterator();
                if (it.hasNext()) return true;
            }
        } catch (Exception e) {
            // If this fails, we still continue with fallback below.
            warnOnce("VS fast-path ship queries failed; using fallback AABB scan", e);
        }

        // ----- Fallback: iterate loaded ships and intersect with world AABB -----
        try {
            for (Object ship : getLoadedShips(level)) {
                if (ship == null) continue;
                AABB shipAabb = tryGetShipWorldAabb(ship);
                if (shipAabb != null && shipAabb.intersects(aabb)) {
                    return true;
                }
            }
        } catch (Exception e) {
            warnOnce("Fallback loaded-ship AABB scan failed (ships will not be detected)", e);
        }

        return false;
    }

    /** Backwards-compatible alias used by older code. */
    public static boolean isAnyShipAtPos(Level level, BlockPos pos) {
        return isAnyShipWithin(level, pos, 0.0, 0.0);
    }

    /** Resolve the ship managing a world position, using robust dedicated-server-safe fallbacks. */
    public static Object tryResolveShipAtPos(Level level, BlockPos pos) {
        if (level == null || pos == null) return null;

        try {
            Object ship = getShipManagingPos(level, pos);
            if (ship != null) return ship;
        } catch (Exception ignored) {}

        try {
            AABB probe = new AABB(
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
            );

            double r = 1.5;
            for (int i = 0; i < 6; i++) {
                Iterable<?> it = getShipsIntersecting(level, probe.inflate(r));
                if (it != null) {
                    Iterator<?> iter = it.iterator();
                    if (iter.hasNext()) {
                        Object ship = iter.next();
                        if (ship != null) return ship;
                    }
                }
                r *= 2.0;
            }
        } catch (Exception ignored) {}

        return null;
    }

    /** Resolve a numeric VS ship id, or null when unavailable. */
    public static Long tryResolveShipId(Level level, BlockPos pos) {
        Object ship = tryResolveShipAtPos(level, pos);
        if (ship == null) return null;

        for (String methodName : new String[]{"getId", "getShipId", "id"}) {
            try {
                Method m = ship.getClass().getMethod(methodName);
                m.setAccessible(true);
                Object out = m.invoke(ship);
                if (out instanceof Number n) return n.longValue();
            } catch (Exception ignored) {}
        }

        for (String fieldName : new String[]{"id", "shipId"}) {
            try {
                var f = ship.getClass().getField(fieldName);
                f.setAccessible(true);
                Object out = f.get(ship);
                if (out instanceof Number n) return n.longValue();
            } catch (Exception ignored) {}
        }

        return null;
    }

    private static Object getShipManagingPos(Level level, BlockPos pos) throws Exception {
        if (m_getShipManagingPos == null) {
            m_getShipManagingPos = findStatic2ParamFuzzy("getShipManagingPos", "getShipManaging", BlockPos.class);
        }
        return m_getShipManagingPos.invoke(null, level, pos);
    }

    private static Iterable<?> getShipsIntersecting(Level level, AABB aabb) throws Exception {
        // Some VS versions use AABBd; try minecraft AABB first, then AABBd.
        try {
            if (m_getShipsIntersecting == null) {
                m_getShipsIntersecting = findStatic2ParamFuzzy("getShipsIntersecting", "getShipsIntersect", AABB.class);
            }
            Object out = m_getShipsIntersecting.invoke(null, level, aabb);
            if (out instanceof Iterable<?> it) return it;
            if (out instanceof Iterator<?> i) {
                @SuppressWarnings({"rawtypes", "unchecked"})
                Iterable wrap = (Iterable) new Iterable() {
                    @Override public Iterator iterator() { return (Iterator) i; }
                };
                return wrap;
            }
            return Collections.emptyList();
        } catch (NoSuchMethodException e) {
            // Attempt AABBd signature
            Class<?> aabbd = Class.forName("org.joml.primitives.AABBd");
            Method m = findStatic2ParamFuzzy("getShipsIntersecting", "getShipsIntersect", aabbd);
            Constructor<?> ctor = aabbd.getConstructor(double.class, double.class, double.class, double.class, double.class, double.class);
            Object aabbdObj = ctor.newInstance(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
            Object out = m.invoke(null, level, aabbdObj);
            if (out instanceof Iterable<?> it) return it;
            if (out instanceof Iterator<?> i) {
                @SuppressWarnings({"rawtypes", "unchecked"})
                Iterable wrap = (Iterable) new Iterable() {
                    @Override public Iterator iterator() { return (Iterator) i; }
                };
                return wrap;
            }
            return Collections.emptyList();
        }
    }

    /**
     * Try to get a ship's WORLD bounding box as a Minecraft AABB.
     * Supports:
     *  - org.joml.primitives.AABBd
     *  - net.minecraft.world.phys.AABB
     *  - Any object with public fields minX/minY/minZ/maxX/maxY/maxZ
     */
    private static AABB tryGetShipWorldAabb(Object ship) {
        Method getter = SHIP_WORLD_AABB_GETTER.computeIfAbsent(ship.getClass(), cls -> resolveShipWorldAabbGetter(cls));
        if (getter == null) return null;

        try {
            Object out = getter.invoke(ship);
            if (out == null) return null;

            if (out instanceof AABB mc) {
                return mc;
            }

            // AABBd
            if (out.getClass().getName().equals("org.joml.primitives.AABBd")) {
                // AABBd has fields: minX/minY/minZ/maxX/maxY/maxZ (public doubles)
                double minX = out.getClass().getField("minX").getDouble(out);
                double minY = out.getClass().getField("minY").getDouble(out);
                double minZ = out.getClass().getField("minZ").getDouble(out);
                double maxX = out.getClass().getField("maxX").getDouble(out);
                double maxY = out.getClass().getField("maxY").getDouble(out);
                double maxZ = out.getClass().getField("maxZ").getDouble(out);
                return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
            }

            // Generic field-based AABB-ish
            try {
                double minX = out.getClass().getField("minX").getDouble(out);
                double minY = out.getClass().getField("minY").getDouble(out);
                double minZ = out.getClass().getField("minZ").getDouble(out);
                double maxX = out.getClass().getField("maxX").getDouble(out);
                double maxY = out.getClass().getField("maxY").getDouble(out);
                double maxZ = out.getClass().getField("maxZ").getDouble(out);
                return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
            } catch (Exception ignored) {}

        } catch (Exception e) {
            if (VS_DEBUG) System.out.println("[WT][VS] ship AABB getter failed: " + e);
        }
        return null;
    }

    /** Heuristic: find a no-arg method on ship class that likely returns world AABB / world bounds. */
    private static Method resolveShipWorldAabbGetter(Class<?> shipClass) {
        try {
            Method best = null;

            for (Method m : shipClass.getMethods()) {
                if (m.getParameterCount() != 0) continue;
                String ret = m.getReturnType().getName();
                String name = m.getName().toLowerCase();

                boolean returnsAabb = ret.equals("org.joml.primitives.AABBd") || ret.equals("net.minecraft.world.phys.AABB");
                if (!returnsAabb) continue;

                // Prefer world-space AABB getters
                int score = 0;
                if (name.contains("world")) score += 5;
                if (name.contains("aabb") || name.contains("bounds") || name.contains("bounding")) score += 3;
                if (name.contains("ship")) score += 1;

                if (best == null || score > 0) {
                    best = m;
                    if (score >= 8) break; // good enough
                }
            }

            if (best != null) {
                best.setAccessible(true);
                if (VS_DEBUG) System.out.println("[WT][VS] Using ship AABB getter: " + shipClass.getName() + "#" + best.getName());
                return best;
            }
        } catch (Exception ignored) {}

        if (VS_DEBUG) System.out.println("[WT][VS] No ship AABB getter found for " + shipClass.getName());
        return null;
    }

    // ----------------------------
    // Methods used elsewhere in your mod
    // ----------------------------

    public static String getShipName(Object ship) {
        if (ship == null) return "Unknown Ship";
        try {
            for (String mName : new String[]{"getName", "getShipName", "name", "getSlug", "getId", "getShipId"}) {
                try {
                    Method m = ship.getClass().getMethod(mName);
                    m.setAccessible(true);
                    Object v = m.invoke(ship);
                    if (v != null) return String.valueOf(v);
                } catch (NoSuchMethodException ignored) {}
            }
            for (String fName : new String[]{"name", "shipName", "slug"}) {
                try {
                    var f = ship.getClass().getField(fName);
                    f.setAccessible(true);
                    Object v = f.get(ship);
                    if (v != null) return String.valueOf(v);
                } catch (NoSuchFieldException ignored) {}
            }
        } catch (Exception ignored) {}
        return ship.getClass().getSimpleName();
    }

    public static Vec3 toWorldCoordinates(Level level, Vec3 shipyardPos) {
        if (level == null || shipyardPos == null) return shipyardPos;
        try {
            if (m_toWorldCoordinates == null) {
                m_toWorldCoordinates = findStatic2ParamFuzzy("toWorldCoordinates", "toWorld", Vec3.class);
            }
            Object out = m_toWorldCoordinates.invoke(null, level, shipyardPos);
            if (out instanceof Vec3 v) return v;
        } catch (Exception ignored) {}
        return shipyardPos;
    }
}
