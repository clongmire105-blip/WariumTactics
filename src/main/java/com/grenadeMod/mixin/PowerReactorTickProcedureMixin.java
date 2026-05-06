package com.grenadeMod.mixin;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.PowerReactorTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Overrides Warium's Power Reactor FE/t output.
 *
 * Warium's PowerReactorTickProcedure injects FE into the adjacent energy storage via
 * IEnergyStorage.receiveEnergy(<amount>, false).
 *
 * We replace the hardcoded amount with a server-configurable value.
 */
@Mixin(value = PowerReactorTickProcedure.class, remap = false)
public abstract class PowerReactorTickProcedureMixin {

    @ModifyConstant(method = "execute", constant = @Constant(intValue = 3000), remap = false)
    private static int wariumtactics$powerReactorFePerTick(int original) {
        try {
            return WariumTacticsServerConfig.POWER_REACTOR_FE_PER_TICK.get();
        } catch (Throwable t) {
            return original;
        }
    }
}
