package com.grenadeMod.mixin;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import net.mcreator.crustychunks.procedures.RACFireScriptProcedure;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RACFireScriptProcedure.class, remap = false)
public class RACFireScriptAmmoPoolMixin {

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$consolidateDrums(
            LevelAccessor world, double x, double y, double z, BlockState state, CallbackInfo ci) {
        AutocannonDrumAmmoPool.refillFeeder(world, x, y, z, 200);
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
