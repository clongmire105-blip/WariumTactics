package com.grenadeMod.mixin;

import com.grenadeMod.compat.radar.ModularRadarSnapshotBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.SmallRadarTickProcedure", remap = false)
public abstract class SmallRadarTickCacheMixin {
    @Inject(method = "execute", at = @At("HEAD"))
    private static void wariumtactics$rememberMountedRadar(LevelAccessor world,
                                                           double x,
                                                           double y,
                                                           double z,
                                                           BlockState blockstate,
                                                           CallbackInfo ci) {
        if (world instanceof ServerLevel level) {
            ModularRadarSnapshotBuilder.rememberSmallRadarIfLinked(
                    level, BlockPos.containing(x, y, z), blockstate);
        }
    }
}
