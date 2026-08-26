package com.grenadeMod.compat.client;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Position;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Client-only Valkyrien Skies helpers.
 *
 * WARNING:
 * - This class references client-only Minecraft classes (ClientLevel).
 * - Do NOT reference it from common/server code.
 */
@OnlyIn(Dist.CLIENT)
public final class ValkyrienSkiesClientHelper {

    private ValkyrienSkiesClientHelper() {}

    /**
     * Convert shipyard coordinates -> WORLD RENDER coordinates.
     *
     * Uses VS's interpolated render transform so it remains perfectly smooth while a ship is moving.
     */


    /** Resolve the client ship managing the given block position, if any. */
    public static ClientShip getLoadedShipManagingPos(Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel cl) || pos == null) return null;

        try {
            return VSGameUtilsKt.getLoadedShipManagingPos(cl, Vec3.atCenterOf(pos));
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * True only when the local viewer is mounted to the SAME VS ship that owns the given camera block.
     *
     * This distinction matters for remote RS cameras: when the viewer is seated on ship A but the camera
     * lives on ship B, we must NOT reuse ship A's mounted-camera rotation basis.
     */
    public static boolean isPlayerMountedToSameShipAsCamera(Level level, net.minecraft.world.entity.Entity viewer, BlockPos cameraPos) {
        if (!(level instanceof ClientLevel cl) || viewer == null || cameraPos == null) return false;

        try {
            var mount = org.valkyrienskies.mod.common.VSGameUtilsKt.getShipMountedToData(viewer, null);
            if (mount == null || mount.getShipMountedTo() == null) return false;

            ClientShip cameraShip = VSGameUtilsKt.getLoadedShipManagingPos(cl, Vec3.atCenterOf(cameraPos));
            if (cameraShip == null) return false;

            return mount.getShipMountedTo().getId() == cameraShip.getId();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Vec3 toWorldRenderCoordinates(Level level, Vec3 shipyardPos) {
        if (level == null || shipyardPos == null) return shipyardPos;

        try {
            if (level instanceof ClientLevel cl) {
                // Vec3 implements Position; VS uses it as a lookup key.
                ClientShip ship = VSGameUtilsKt.getLoadedShipManagingPos(cl, (Position) shipyardPos);
                if (ship != null) {
                    ShipTransform rt = ship.getRenderTransform();
                    if (rt != null) {
                        Vector3d tmp = new Vector3d(shipyardPos.x, shipyardPos.y, shipyardPos.z);
                        rt.getShipToWorld().transformPosition(tmp);
                        return new Vec3(tmp.x, tmp.y, tmp.z);
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // Fallback: physics transform.
        return VSGameUtilsKt.toWorldCoordinates(level, shipyardPos);
    }

    public static Vec3 toWorldRenderCoordinates(Level level, BlockPos anchorPos, Vec3 shipyardPos) {
        if (level == null || anchorPos == null || shipyardPos == null) return shipyardPos;
        return toWorldRenderCoordinates(level, shipyardPos);
    }

    public static Vec3 toWorldRenderDirection(Level level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;

        try {
            ClientShip ship = getLoadedShipManagingPos(level, anchorPos);
            if (ship != null) {
                ShipTransform rt = ship.getRenderTransform();
                if (rt != null) {
                    Vec3 origin = Vec3.atCenterOf(anchorPos);
                    Vector3d a = new Vector3d(origin.x, origin.y, origin.z);
                    Vector3d b = new Vector3d(
                            origin.x + localDirection.x,
                            origin.y + localDirection.y,
                            origin.z + localDirection.z);
                    rt.getShipToWorld().transformPosition(a);
                    rt.getShipToWorld().transformPosition(b);
                    return new Vec3(b.x - a.x, b.y - a.y, b.z - a.z);
                }
            }
        } catch (Throwable ignored) {
        }

        return localDirection;
    }
}
