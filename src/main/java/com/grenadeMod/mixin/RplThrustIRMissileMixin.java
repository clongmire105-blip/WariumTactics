package com.grenadeMod.mixin;

import com.grenadeMod.compat.rpl.RplProjectileThrustCompat;
import net.mcreator.crustychunks.procedures.IRMissileFlightTickProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * RPL-only thrust override for IRMissileFlightTickProcedure.
 * Stock: 1.01 -> 1.035
 */
@Mixin(value = IRMissileFlightTickProcedure.class, remap = false)
public abstract class RplThrustIRMissileMixin {

    @ModifyArg(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82490_(D)Lnet/minecraft/world/phys/Vec3;"),
            index = 0,
            require = 0,
            remap = false
    )
    private static double wariumtactics$overrideRplThrust(double originalFactor) {
        return RplProjectileThrustCompat.useRplThrust(originalFactor, RplProjectileThrustCompat.IR_MISSILE_RPL_THRUST);
    }
}
