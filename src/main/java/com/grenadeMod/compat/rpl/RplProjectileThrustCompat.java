package com.grenadeMod.compat.rpl;

import net.minecraftforge.fml.ModList;

/**
 * Central tuning point for the RPL-only thrust-factor overrides applied to the
 * Warium rocket / missile procedures that do not already use ProjectilelibsProcedure.
 *
 * These values are direct per-tick Vec3.scale(...) factors, not full final-speed multipliers.
 * Small changes matter a lot here. A value like 1.04 means +4% velocity on each thrust tick.
 */
public final class RplProjectileThrustCompat {

    private static final String RPL_MODID = "ritchiesprojectilelib";

    /**
     * Edit these values to tune how aggressive each projectile feels when RPL is installed.
     */
    public static final double SMALL_ROCKET_RPL_THRUST = 1.12D;
    public static final double FIRE_SPEAR_RPL_THRUST = 1.12D;
    public static final double RADAR_SPEAR_RPL_THRUST = 1.05D;
    public static final double SEEKER_SPEAR_RPL_THRUST = 1.05D;
    public static final double STRIKE_SPEAR_RPL_THRUST = 1.05D;
    public static final double IR_MISSILE_RPL_THRUST = 1.05D;
    public static final double LARGE_RADAR_MISSILE_RPL_THRUST = 1.05D;

    private RplProjectileThrustCompat() {}

    public static double useRplThrust(double originalFactor, double rplFactor) {
        return ModList.get().isLoaded(RPL_MODID) ? rplFactor : originalFactor;
    }
}
