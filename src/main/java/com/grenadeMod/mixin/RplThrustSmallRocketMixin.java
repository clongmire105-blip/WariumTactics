package com.grenadeMod.mixin;

import com.grenadeMod.compat.rpl.RplProjectileThrustCompat;
import net.mcreator.crustychunks.procedures.SmallRocketFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * RPL-only thrust override for SmallRocketFlightProcedure.
 * Stock: 1.01 -> 1.05
 */
@Mixin(value = SmallRocketFlightProcedure.class, remap = false)
public abstract class RplThrustSmallRocketMixin {

    @ModifyArg(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82490_(D)Lnet/minecraft/world/phys/Vec3;"),
            index = 0,
            require = 0,
            remap = false
    )
    private static double wariumtactics$overrideRplThrust(double originalFactor) {
        return RplProjectileThrustCompat.useRplThrust(originalFactor, RplProjectileThrustCompat.SMALL_ROCKET_RPL_THRUST);
    }
}
