package com.grenadeMod.mixin;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import com.grenadeMod.compat.SmallFlakAutocannonCompat;
import net.mcreator.crustychunks.procedures.LACFireScriptProcedure;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Targeting a method in an external mod (Warium). Disable remapping so the Mixin
// annotation processor doesn't try to SRG-map the mod-defined method name "execute".
@Mixin(value = LACFireScriptProcedure.class, remap = false)
public class LACFireScriptAmmoPoolMixin {

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$consolidateDrums(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        AutocannonDrumAmmoPool.refillFeeder(world, x, y, z, 200);
        if (world instanceof net.minecraft.world.level.Level level) {
            SmallFlakAutocannonCompat.pushFireContext(level, net.minecraft.core.BlockPos.containing(x, y, z));
        }
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$clearSmallFlakContext(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        SmallFlakAutocannonCompat.popFireContext();
    }
}
