package com.grenadeMod.compat.hud;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mcreator.valkyrienwarium.procedures.SpeedProcedure;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.mod.api.ValkyrienSkies;

/**
 * Client-only telemetry estimates for the currently ridden seat/vehicle.
 * Speed is sourced from Valkyrien Warium's own SpeedProcedure to match its in-game indicator.
 */



public class VehicleHudState {

    private static final String[] COMPASS_16 = {
            "N", "NNE", "NE", "ENE",
            "E", "ESE", "SE", "SSE",
            "S", "SSW", "SW", "WSW",
            "W", "WNW", "NW", "NNW"
    };

    public static boolean active = false;

    // Heading in degrees, 0 = North, 90 = East, 180 = South, 270 = West
    public static float headingDeg = 0.0F;

    // Speed in blocks per second (B/s)
    public static double speedBps = 0.0D;

    // Smoothing factors (0..1). Higher = snappier, lower = smoother.
    // These are purely visual and do not affect physics/controls.
    private static final float HEADING_ALPHA = 0.18F;
    private static final double SPEED_ALPHA = 0.12D;

    // Used as a fallback if no VS ship is found.
    private static Vec3 lastVehiclePos = null;

    public static void clear() {
        active = false;
        headingDeg = 0.0F;
        speedBps = 0.0D;
        lastVehiclePos = null;
    }

    public static void update(Player player) {
        update(player, null);
    }

    public static void update(Player player, BlockPos controlPos) {
        Entity vehicle = player.getVehicle();
        if (vehicle == null) {
            clear();
            return;
        }

        active = true;

        // -------------------------
        // Heading (smoothed)
        // -------------------------
        // Prefer the vehicle/control-node facing transformed through the active VS ship.
        // This keeps the compass tied to the aircraft/ship nose instead of the seated
        // player's camera yaw. If no VS ship/control-node facing can be resolved, fall
        // back to the old player-yaw conversion for non-ship or unusual seats.
        Float shipHeading = readVehicleNoseHeadingDeg(player, vehicle, controlPos);
        float targetHeading;
        if (shipHeading != null) {
            targetHeading = shipHeading;
        } else {
            // Minecraft yaw: 0=south, 90=west, -90=east, 180/-180=north
            // Convert to compass heading where 0=north:
            float yaw = player.getYRot();
            targetHeading = yaw + 180.0F;
            targetHeading = targetHeading % 360.0F;
            if (targetHeading < 0) targetHeading += 360.0F;
        }

        // Smooth with shortest angular distance to avoid wrap glitches at 359 -> 0.
        float delta = Mth.wrapDegrees(targetHeading - headingDeg);
        headingDeg = (headingDeg + (delta * HEADING_ALPHA)) % 360.0F;
        if (headingDeg < 0) headingDeg += 360.0F;

        // Use Valkyrien Warium's implementation so we match its behavior and avoid VS API mismatch.
        // SpeedProcedure internally resolves the managing ship and reads its velocity.
        double instBps = SpeedProcedure.execute(player.level(), player);
        if (instBps > 0.0D) {
            speedBps = speedBps + ((instBps - speedBps) * SPEED_ALPHA);
            lastVehiclePos = null;
            return;
        }

        // Fallback: ridden entity delta, converted to blocks/sec.
        Vec3 pos = vehicle.position();
        if (lastVehiclePos != null) {
            double distPerTick = pos.distanceTo(lastVehiclePos);
            instBps = distPerTick * 20.0D;
            speedBps = speedBps + ((instBps - speedBps) * SPEED_ALPHA);
        } else {
            speedBps = 0.0D;
        }
        lastVehiclePos = pos;
    }


    /**
     * Resolve the vehicle nose direction for the pilot compass.
     *
     * WariumTactics' HUD previously used player yaw, which is wrong when the pilot
     * looks around or when VS mount/camera transforms decouple the player from the
     * ship. The vehicle control node already has a block facing, so we treat that
     * facing as the vehicle's local nose direction and rotate it by the VS ship's
     * ship-to-world rotation.
     */
    private static Float readVehicleNoseHeadingDeg(Player player, Entity vehicle, BlockPos controlPos) {
        try {
            if (player == null || vehicle == null) return null;

            Level level = player.level();
            Direction localForward = readControlNodeFacing(level, controlPos);

            Ship ship = null;
            if (level != null && controlPos != null) {
                ship = ValkyrienSkies.getShipManagingBlock(level, controlPos);
            }
            if (ship == null) {
                ship = ValkyrienSkies.getShipManagingEntity(vehicle);
            }
            if (ship == null) {
                ship = ValkyrienSkies.getShipManagingEntity(player);
            }

            Vector3d forward;
            if (localForward != null) {
                forward = new Vector3d(localForward.getStepX(), localForward.getStepY(), localForward.getStepZ());
            } else {
                // Fallback convention used by the existing pitch/roll code.
                forward = new Vector3d(0, 0, -1);
            }

            if (ship != null) {
                ShipTransform tx = ship.getTransform();
                if (tx != null) {
                    Quaterniond q = new Quaterniond(tx.getShipToWorldRotation());
                    q.transform(forward);
                }
            } else if (localForward == null) {
                return null;
            }

            return headingFromWorldVector(forward);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Direction readControlNodeFacing(Level level, BlockPos controlPos) {
        try {
            if (level == null || controlPos == null) return null;
            BlockState state = level.getBlockState(controlPos);
            if (state == null) return null;

            if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            }
            if (state.hasProperty(BlockStateProperties.FACING)) {
                Direction dir = state.getValue(BlockStateProperties.FACING);
                return dir.getAxis().isHorizontal() ? dir : null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Float headingFromWorldVector(Vector3d forward) {
        if (forward == null) return null;

        // Project onto the horizontal plane; compass heading ignores pitch.
        double x = forward.x;
        double z = forward.z;
        double len2 = (x * x) + (z * z);
        if (len2 < 1.0e-9) return null;

        // 0 = north (-Z), 90 = east (+X), 180 = south (+Z), 270 = west (-X).
        double deg = Math.toDegrees(Math.atan2(x, -z));
        deg %= 360.0D;
        if (deg < 0.0D) deg += 360.0D;
        return (float) deg;
    }

    public static String getCompassLabel() {
        float deg = headingDeg;
        // Normalize just in case
        deg = (deg % 360.0F + 360.0F) % 360.0F;

        int index = Math.round(deg / 22.5F) & 15;
        return COMPASS_16[index];
    }

    public static float getHeadingDegrees() {
        return headingDeg;
    }


}
