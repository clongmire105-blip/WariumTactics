package com.grenadeMod.compat.rpl;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Adds an RPL-style speed boost to projectile flight procedures in Warium that do not already
 * call ProjectilelibsProcedure.execute().
 *
 * The boost is applied as an amplification of the procedure's per-tick velocity delta rather than
 * a blind scale of the entity's full motion vector. That keeps the result much closer to how the
 * vanilla Warium procedures already behave when they incorporate the ProjectilelibsProcedure
 * multiplier, and avoids runaway exponential speed growth.
 */
public final class RplProcedureSpeedCompat {
    // Default fallback for any projectile routed through the compat mixin but not listed below.
    private static final double DEFAULT_RPL_SPEED_MULTIPLIER = 2.0D;

    // Per-projectile tuning. Raise or lower these to taste.
    private static final double SMALL_ROCKET_MULTIPLIER = 3.0D;
    private static final double FIRE_SPEAR_ROCKET_MULTIPLIER = 2.5D;
    private static final double RADAR_SPEAR_MISSILE_MULTIPLIER = 2.75D;
    private static final double SEEKER_SPEAR_MISSILE_MULTIPLIER = 2.75D;
    private static final double STRIKE_SPEAR_MULTIPLIER = 3.0D;
    private static final double IR_MISSILE_MULTIPLIER = 2.5D;
    private static final double LARGE_RADAR_MISSILE_MULTIPLIER = 2.5D;
    private static final double TORPEDO_MULTIPLIER = 2.25D;
    private static final double LARGE_TORPEDO_MULTIPLIER = 2.25D;

    private static final double EPS = 1.0E-8D;

    private RplProcedureSpeedCompat() {}

    public static boolean shouldApply() {
        return ModList.get().isLoaded("ritchiesprojectilelib");
    }

    public static void boostProcedureDelta(Entity entity, Vec3 before) {
        if (entity == null || before == null || !shouldApply()) return;

        Vec3 after = entity.getDeltaMovement();
        if (after == null) return;

        double beforeLen2 = before.lengthSqr();
        double afterLen2 = after.lengthSqr();

        // Only boost flight steps that actually increased projectile speed.
        if (afterLen2 <= beforeLen2 + EPS) return;

        Vec3 delta = after.subtract(before);
        if (delta.lengthSqr() <= EPS) return;

        double mult = getMultiplier(entity);
        if (mult <= 1.0D + EPS) return;

        Vec3 boosted = before.add(delta.scale(mult));
        if (boosted.lengthSqr() <= afterLen2 + EPS) return;

        entity.setDeltaMovement(boosted);
    }

    private static double getMultiplier(Entity entity) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (key == null) return DEFAULT_RPL_SPEED_MULTIPLIER;

        return switch (key.toString()) {
            case "warium:small_rocket" -> SMALL_ROCKET_MULTIPLIER;
            case "warium:fire_spear_rocket_projectile" -> FIRE_SPEAR_ROCKET_MULTIPLIER;
            case "warium:radar_spear_missile_projectile" -> RADAR_SPEAR_MISSILE_MULTIPLIER;
            case "warium:seeker_spear_missile_projectile" -> SEEKER_SPEAR_MISSILE_MULTIPLIER;
            case "warium:strike_spear_projectile" -> STRIKE_SPEAR_MULTIPLIER;
            case "warium:ir_missile" -> IR_MISSILE_MULTIPLIER;
            case "warium:large_radar_missile_projectile" -> LARGE_RADAR_MISSILE_MULTIPLIER;
            case "warium:torpedo" -> TORPEDO_MULTIPLIER;
            case "warium:large_torpedo" -> LARGE_TORPEDO_MULTIPLIER;
            default -> DEFAULT_RPL_SPEED_MULTIPLIER;
        };
    }
}
