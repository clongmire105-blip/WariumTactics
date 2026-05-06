package com.grenadeMod.mixin;

import com.grenadeMod.compat.SmallFlakAutocannonCompat;
import net.mcreator.crustychunks.procedures.LACFireScriptProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LACFireScriptProcedure.class, remap = false)
public class LACFireScriptSmallFlakContextMixin {
    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$pushSmallFlakContext(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        if (world instanceof net.minecraft.world.level.Level level) {
            SmallFlakAutocannonCompat.pushFireContext(level, BlockPos.containing(x, y, z));
        }
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$popSmallFlakContext(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        SmallFlakAutocannonCompat.popFireContext();
    }
}
