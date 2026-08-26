package com.grenadeMod.mixin;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import net.mcreator.crustychunks.procedures.ACFireScriptProcedure;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Targeting a method in an external mod (Warium). Disable remapping so the Mixin
// annotation processor doesn't try to SRG-map the mod-defined method name "execute".
@Mixin(value = ACFireScriptProcedure.class, remap = false)
public class ACFireScriptAmmoPoolMixin {

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$consolidateDrums(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        AutocannonDrumAmmoPool.refillFeeder(world, x, y, z, 75);
    }

    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;",
                    remap = true),
            remap = false)
    private static BlockState wariumtactics$recognizeSlabDrum(
            LevelAccessor world, net.minecraft.core.BlockPos pos) {
        return AutocannonDrumAmmoPool.asNativeDrumForWarium(world.getBlockState(pos));
    }
}
