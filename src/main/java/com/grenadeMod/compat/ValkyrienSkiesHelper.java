package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.Iterator;

import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.core.internal.world.VsiShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.entity.ShipMountedToData;

/**
 * Valkyrien Skies compatibility helpers (as provided by the VS devs).
 *
 * IMPORTANT:
 *  - This class has direct VS imports. Do NOT call into it unless Valkyrien Skies is loaded.
 *  - Call sites MUST be wrapped with:  if (ModList.get().isLoaded("valkyrienskies")) { ... }
 *    Otherwise, classloading can crash when VS isn't present.
 */
public class ValkyrienSkiesHelper {

    @SuppressWarnings("unused")
    private static final boolean VS_DEBUG = Boolean.getBoolean("wariumtactics.vsdebug");

    public static Iterable<?> getLoadedShips(Level level) {
        VsiShipWorld shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
        return shipWorld.getLoadedShips();
    }

    public static boolean isAnyShipWithin(Level level, BlockPos pos, double horizontalRadius, double verticalRadius) {
        if (level == null || pos == null) return false;

        AABB aabb = new AABB(
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
        ).inflate(horizontalRadius, verticalRadius, horizontalRadius);

        Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
        if (ship != null) return true;
        return VSGameUtilsKt.getShipsIntersecting(level, aabb).iterator().hasNext();
    }

    public static boolean isAnyShipAtPos(Level level, BlockPos pos) {
        return isAnyShipWithin(level, pos, 0.0, 0.0);
    }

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

    /**
     * Exact ownership lookup for coordinate-sensitive operations such as ordnance
     * launch transforms. Unlike tryResolveShipAtPos, this never borrows a nearby ship.
     */
    public static Ship getShipManagingPosExact(Level level, BlockPos pos) {
        if (level == null || pos == null) return null;
        return VSGameUtilsKt.getShipManagingPos(level, pos);
    }

    /**
     * Matches WariumVS's rotator lookup. Rotator bearings only act on loaded
     * child ships, so this intentionally does not return an unloaded ship record.
     */
    public static Ship getLoadedShipManagingPos(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return null;
        return VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
    }

    public static Long tryResolveShipId(Level level, BlockPos pos) {
        Ship ship = tryResolveShipAtPos(level, pos);
        if (ship == null) return null;
        return ship.getId();
    }

    public static String getShipName(Ship ship) {
        if (ship == null) return "Unknown Ship";
        return ship.getSlug();
    }

    public static String getShipName(Object ship) {
        if (ship instanceof Ship s) return getShipName(s);
        return ship == null ? "Unknown Ship" : String.valueOf(ship);
    }

    public static ShipMountedToData getShipMountedToData(Entity entity, Float partialTick) {
        if (entity == null) return null;
        return VSGameUtilsKt.getShipMountedToData(entity, partialTick);
    }

    /**
     * Resolves an entity's physical world position even when a VS-mounted entity is
     * represented at a shipyard-space mount position on the server.
     */
    public static Vec3 getEntityWorldPosition(Entity entity, Float partialTick) {
        if (entity == null) return Vec3.ZERO;

        ShipMountedToData mounted = VSGameUtilsKt.getShipMountedToData(entity, partialTick);
        if (mounted != null && mounted.getShipMountedTo() != null && mounted.getMountPosInShip() != null
                && mounted.getShipMountedTo().getTransform() != null) {
            Vector3d world = new Vector3d(mounted.getMountPosInShip());
            mounted.getShipMountedTo().getTransform().getShipToWorld().transformPosition(world);
            return new Vec3(world.x, world.y, world.z);
        }

        // This is a no-op for ordinary world-space entities, and transforms entities
        // whose raw position is managed by a ship but has no explicit mount provider.
        return VSGameUtilsKt.toWorldCoordinates(entity.level(), entity.position());
    }

    public static Vec3 toWorldCoordinates(Level level, Vec3 shipyardPos) {
        if (level == null || shipyardPos == null) return shipyardPos;
        return VSGameUtilsKt.toWorldCoordinates(level, shipyardPos);
    }

    public static Vec3 toWorldCoordinates(Level level, BlockPos anchorPos, Vec3 maybeShipyardPos) {
        if (level == null || anchorPos == null || maybeShipyardPos == null) return maybeShipyardPos;
        Ship ship = tryResolveShipAtPos(level, anchorPos);
        if (ship == null) return maybeShipyardPos;
        return VSGameUtilsKt.toWorldCoordinates(level, maybeShipyardPos);
    }

    public static Vec3 toWorldCoordinatesExact(Level level, BlockPos anchorPos, Vec3 shipyardPos) {
        if (level == null || anchorPos == null || shipyardPos == null) return shipyardPos;
        Ship ship = getShipManagingPosExact(level, anchorPos);
        if (ship == null || ship.getTransform() == null) return shipyardPos;

        Vector3d vec = new Vector3d(shipyardPos.x, shipyardPos.y, shipyardPos.z);
        ship.getTransform().getShipToWorld().transformPosition(vec);
        return new Vec3(vec.x, vec.y, vec.z);
    }

    public static Vec3 toWorldDirection(Level level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;
        Ship ship = tryResolveShipAtPos(level, anchorPos);
        if (ship == null) return localDirection;
        ShipTransform tx = ship.getTransform();
        if (tx == null) return localDirection;

        Quaterniond q = new Quaterniond(tx.getShipToWorldRotation());
        Vector3d vec = new Vector3d(localDirection.x, localDirection.y, localDirection.z);
        q.transform(vec);
        return new Vec3(vec.x, vec.y, vec.z);
    }

    public static Vec3 toWorldDirectionExact(Level level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;
        Ship ship = getShipManagingPosExact(level, anchorPos);
        if (ship == null || ship.getTransform() == null) return localDirection;

        Quaterniond q = new Quaterniond(ship.getTransform().getShipToWorldRotation());
        Vector3d vec = new Vector3d(localDirection.x, localDirection.y, localDirection.z);
        q.transform(vec);
        return new Vec3(vec.x, vec.y, vec.z);
    }
}
