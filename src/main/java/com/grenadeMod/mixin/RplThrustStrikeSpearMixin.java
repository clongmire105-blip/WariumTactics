package com.grenadeMod.mixin;

import com.grenadeMod.compat.rpl.RplProjectileThrustCompat;
import net.mcreator.crustychunks.procedures.StrikeSpearFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * RPL-only thrust override for StrikeSpearFlightProcedure.
 * Stock: 1.02 -> 1.04
 */
@Mixin(value = StrikeSpearFlightProcedure.class, remap = false)
public abstract class RplThrustStrikeSpearMixin {

    @ModifyArg(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82490_(D)Lnet/minecraft/world/phys/Vec3;"),
            index = 0,
            require = 0,
            remap = false
    )
    private static double wariumtactics$overrideRplThrust(double originalFactor) {
        return RplProjectileThrustCompat.useRplThrust(originalFactor, RplProjectileThrustCompat.STRIKE_SPEAR_RPL_THRUST);
    }
}
