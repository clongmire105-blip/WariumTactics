package com.grenadeMod.mixin;

import net.mcreator.valkyrienwarium.procedures.PropellerScriptProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * Rebalances WariumVS propellers toward better hauling / low-speed pull while
 * making them hold speed very slightly worse than stock.
 *
 * Option B values requested by the user:
 * 2-blade:  9000  -> 10000, speed coeff 0.0400 -> 0.0410
 * 3-blade:  9250  -> 10250, speed coeff 0.0425 -> 0.0435
 * 4-blade:  9500  -> 10500, speed coeff 0.0450 -> 0.0460
 * 5-blade:  9750  -> 10750, speed coeff 0.0475 -> 0.0485
 * 6-blade: 10000  -> 11000, speed coeff 0.0500 -> 0.0510
 */
@Mixin(value = PropellerScriptProcedure.class, remap = false)
public abstract class PropellerScriptProcedureMixin {

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 0.04D), remap = false)
    private static double wariumtactics$prop2SpeedCoeff(double original) {
        return 0.041D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 9000.0D), remap = false)
    private static double wariumtactics$prop2Thrust(double original) {
        return 10000.0D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 0.0425D), remap = false)
    private static double wariumtactics$prop3SpeedCoeff(double original) {
        return 0.0435D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 9250.0D), remap = false)
    private static double wariumtactics$prop3Thrust(double original) {
        return 10250.0D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 0.045D), remap = false)
    private static double wariumtactics$prop4SpeedCoeff(double original) {
        return 0.046D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 9500.0D), remap = false)
    private static double wariumtactics$prop4Thrust(double original) {
        return 10500.0D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 0.0475D), remap = false)
    private static double wariumtactics$prop5SpeedCoeff(double original) {
        return 0.0485D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 9750.0D), remap = false)
    private static double wariumtactics$prop5Thrust(double original) {
        return 10750.0D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 0.05D), remap = false)
    private static double wariumtactics$prop6SpeedCoeff(double original) {
        return 0.051D;
    }

    @ModifyConstant(method = "execute", constant = @Constant(doubleValue = 10000.0D), remap = false)
    private static double wariumtactics$prop6Thrust(double original) {
        return 11000.0D;
    }
}
