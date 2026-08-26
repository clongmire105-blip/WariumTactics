package com.grenadeMod.mixin;

import com.grenadeMod.compat.turret.TurretGravityRuntime;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Warium Tactics turret gravity applied to WariumVS bearing/rotator child ships after ship reloads or bearing respawns. */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.BearingOnTickProcedure", remap = false)
public class TurretGravityBearingTickMixin {

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$reapplyStoredTurretGravity(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        TurretGravityRuntime.applyStoredGravityFromShaft(world, x, y, z);
    }
}
