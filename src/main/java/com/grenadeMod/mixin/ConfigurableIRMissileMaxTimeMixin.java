package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.IRMissileFlightTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Makes crusty_chunks:ir_missile active lifetime configurable.
 */
@Mixin(value = IRMissileFlightTickProcedure.class, remap = false)
public abstract class ConfigurableIRMissileMaxTimeMixin {

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 130.0D), remap = false)
    private static double wariumtactics$configurableMaxTime(double original) {
        return Math.max(1, WariumTacticsServerConfig.IR_MISSILE_MAX_TIME_TICKS.get());
    }
}
