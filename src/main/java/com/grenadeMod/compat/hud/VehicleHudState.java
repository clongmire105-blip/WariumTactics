package com.grenadeMod.compat.hud;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.mcreator.valkyrienwarium.procedures.SpeedProcedure;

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
        Entity vehicle = player.getVehicle();
        if (vehicle == null) {
            clear();
            return;
        }

        active = true;

        // -------------------------
        // Heading (smoothed)
        // -------------------------
        // Minecraft yaw: 0=south, 90=west, -90=east, 180/-180=north
        // Convert to compass heading where 0=north:
        float yaw = player.getYRot();
        float targetHeading = yaw + 180.0F;
        targetHeading = targetHeading % 360.0F;
        if (targetHeading < 0) targetHeading += 360.0F;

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
