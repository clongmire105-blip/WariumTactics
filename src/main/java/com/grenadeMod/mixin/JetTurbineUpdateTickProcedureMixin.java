package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.JetTurbineUpdateTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Overrides Warium's base jet turbine power.
 *
 * This is intentionally global: the stock jet gearbox simply inherits the
 * turbine's current power, so raising the turbine's base output raises the
 * gearbox's mechanical output as well.
 */
@Mixin(value = JetTurbineUpdateTickProcedure.class, remap = false)
public abstract class JetTurbineUpdateTickProcedureMixin {

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 51.0D), remap = false)
    private static double wariumtactics$jetBasePower(double original) {
        try {
            return WariumTacticsServerConfig.JET_ENGINE_BASE_POWER.get();
        } catch (Throwable t) {
            return original;
        }
    }
}
