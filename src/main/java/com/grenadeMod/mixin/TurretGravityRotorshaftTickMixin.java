package com.grenadeMod.mixin;

import com.grenadeMod.compat.turret.TurretGravityRuntime;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same persistence hook for WariumVS rotorshaft-style turret assemblies. */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.RotorshaftTickProcedure", remap = false)
public class TurretGravityRotorshaftTickMixin {

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$reapplyStoredTurretGravity(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        TurretGravityRuntime.applyStoredGravityFromShaft(world, x, y, z);
    }
}
