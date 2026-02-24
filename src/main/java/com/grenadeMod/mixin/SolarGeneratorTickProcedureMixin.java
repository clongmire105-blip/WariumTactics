package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.SolarGeneratorTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Boost Warium (crusty_chunks) Solar Generator output.
 *
 * Warium's SolarGeneratorTickProcedure injects FE into the block below via
 * IEnergyStorage.receiveEnergy(<amount>, false).
 *
 * We replace the hardcoded amount with a server-configurable value.
 */
@Mixin(value = SolarGeneratorTickProcedure.class, remap = false)
public abstract class SolarGeneratorTickProcedureMixin {

    @ModifyConstant(method = "execute", constant = @Constant(intValue = 10), remap = false)
    private static int wariumtactics$solarFePerTick(int original) {
        // IntValue is always present once config is registered; fall back to original if something is odd.
        try {
            return WariumTacticsServerConfig.SOLAR_FE_PER_TICK.get();
        } catch (Throwable t) {
            return original;
        }
    }
}
