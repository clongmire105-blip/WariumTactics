package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.LargeRadarMissileFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Makes crusty_chunks:large_radar_missile_projectile active lifetime configurable.
 *
 * Warium's procedure writes MaxTime every tick, then keeps thrust/homing active while
 * Time <= MaxTime. Replacing this constant preserves the stock off-by-one behavior:
 * a config value of 200 remains active through tick 200 and self-destructs on tick 201.
 */
@Mixin(value = LargeRadarMissileFlightProcedure.class, remap = false)
public abstract class ConfigurableLargeRadarMissileMaxTimeMixin {

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 140.0D), remap = false)
    private static double wariumtactics$configurableMaxTime(double original) {
        return Math.max(1, WariumTacticsServerConfig.LARGE_RADAR_MISSILE_MAX_TIME_TICKS.get());
    }
}
