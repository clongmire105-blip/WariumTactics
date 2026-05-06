package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.SeekerSpearFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Makes crusty_chunks:seeker_spear_missile_projectile active lifetime configurable.
 */
@Mixin(value = SeekerSpearFlightProcedure.class, remap = false)
public abstract class ConfigurableSeekerSpearMaxTimeMixin {

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 130.0D), remap = false)
    private static double wariumtactics$configurableMaxTime(double original) {
        return Math.max(1, WariumTacticsServerConfig.SEEKER_SPEAR_MISSILE_MAX_TIME_TICKS.get());
    }
}
