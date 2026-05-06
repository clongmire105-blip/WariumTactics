package com.grenadeMod.mixin;

import com.grenadeMod.compat.rpl.RplProjectileThrustCompat;
import net.mcreator.crustychunks.procedures.LargeRadarMissileFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * RPL-only thrust override for LargeRadarMissileFlightProcedure.
 * Stock: 1.02 -> 1.04
 */
@Mixin(value = LargeRadarMissileFlightProcedure.class, remap = false)
public abstract class RplThrustLargeRadarMissileMixin {

    @ModifyArg(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;m_82490_(D)Lnet/minecraft/world/phys/Vec3;"),
            index = 0,
            require = 0,
            remap = false
    )
    private static double wariumtactics$overrideRplThrust(double originalFactor) {
        return RplProjectileThrustCompat.useRplThrust(originalFactor, RplProjectileThrustCompat.LARGE_RADAR_MISSILE_RPL_THRUST);
    }
}
