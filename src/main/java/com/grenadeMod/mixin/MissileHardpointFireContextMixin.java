package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.StrikeSpearLaunchContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.mcreator.crustychunks.procedures.MissileHardpointFireProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MissileHardpointFireProcedure.class, remap = false)
public abstract class MissileHardpointFireContextMixin {
    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$beginStrikeSpearLaunch(
            LevelAccessor world, double x, double y, double z, BlockState blockState,
            CallbackInfo ci) {
        if (world instanceof ServerLevel level) {
            StrikeSpearLaunchContext.begin(level, BlockPos.containing(x, y, z));
        }
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$endStrikeSpearLaunch(
            LevelAccessor world, double x, double y, double z, BlockState blockState,
            CallbackInfo ci) {
        if (world instanceof ServerLevel) {
            StrikeSpearLaunchContext.end();
        }
    }
}
