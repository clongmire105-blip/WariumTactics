package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;

import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.internal.world.VsiShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Valkyrien Skies compatibility helpers (as provided by the VS devs).
 *
 * IMPORTANT:
 *  - This class has direct VS imports. Do NOT call into it unless Valkyrien Skies is loaded.
 *  - Call sites MUST be wrapped with:  if (ModList.get().isLoaded("valkyrienskies")) { ... }
 *    Otherwise, classloading can crash when VS isn't present.
 */
public class ValkyrienSkiesHelper {

    // If you want one-time debug on dedicated server, launch with:
    //   -Dwariumtactics.vsdebug=true
    @SuppressWarnings("unused")
    private static final boolean VS_DEBUG = Boolean.getBoolean("wariumtactics.vsdebug");

    /** Used by RadarSlugFilterFeature and other ship detection logic. */
    public static Iterable<?> getLoadedShips(Level level) {
        VsiShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
        return shipWorld.getLoadedShips();
    }

    /** Ship detection used by mines and other world features. */
    public static boolean isAnyShipWithin(Level level, BlockPos pos, double horizontalRadius, double verticalRadius) {
        if (level == null || pos == null) return false;

        // World AABB centered at block center, expanded.
        AABB aabb = new AABB(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
        ).inflate(horizontalRadius, verticalRadius, horizontalRadius);

        Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
        if (ship != null) return true;
        return VSGameUtilsKt.getShipsIntersecting(level, aabb).iterator().hasNext();
    }

    /** Backwards-compatible alias used by older code. */
    public static boolean isAnyShipAtPos(Level level, BlockPos pos) {
        return isAnyShipWithin(level, pos, 0.0, 0.0);
    }

    /** Resolve the ship managing a world position, using VS utilities. */
    public static Ship tryResolveShipAtPos(Level level, BlockPos pos) {
        if (level == null || pos == null) return null;

        Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
        if (ship != null) return ship;

        AABB probe = new AABB(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
        );

        double r = 1.5;
        for (int i = 0; i < 6; i++) {
            Iterator<Ship> it = VSGameUtilsKt.getShipsIntersecting(level, probe.inflate(r)).iterator();
            if (it.hasNext()) {
                ship = it.next();
                if (ship != null) return ship;
            }
            r *= 2.0;
        }
        return null;
    }

    /** Resolve a numeric VS ship id, or null when unavailable. */
    public static Long tryResolveShipId(Level level, BlockPos pos) {
        Ship ship = tryResolveShipAtPos(level, pos);
        if (ship == null) return null;
        return ship.getId();
    }

    public static String getShipName(Ship ship) {
        if (ship == null) return "Unknown Ship";
        return ship.getSlug();
    }

    /** Backwards-compatible: some call sites pass Object. */
    public static String getShipName(Object ship) {
        if (ship instanceof Ship s) return getShipName(s);
        return ship == null ? "Unknown Ship" : String.valueOf(ship);
    }

    public static Vec3 toWorldCoordinates(Level level, Vec3 shipyardPos) {
        if (level == null || shipyardPos == null) return shipyardPos;
        return VSGameUtilsKt.toWorldCoordinates(level, shipyardPos);
    }
}
