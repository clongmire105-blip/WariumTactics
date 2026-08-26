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

@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.RadarscriptProcedure", remap = false)
public abstract class SmallRadarHudRadarScriptMixin {
    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"),
            require = 0
    )
    private static void wariumtactics$rememberLinkedSmallRadarLegacy(LevelAccessor world,
                                                                    double x,
                                                                    double y,
                                                                    double z,
                                                                    BlockState blockstate,
                                                                    CallbackInfo ci) {
        wariumtactics$rememberLinkedSmallRadar(world, x, y, z, blockstate);
    }

    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/level/block/state/BlockState;DDDD)V",
            at = @At("HEAD"),
            require = 0
    )
    private static void wariumtactics$rememberLinkedSmallRadarCurrent(LevelAccessor world,
                                                                     double x,
                                                                     double y,
                                                                     double z,
                                                                     BlockState blockstate,
                                                                     double linkedX,
                                                                     double linkedY,
                                                                     double linkedZ,
                                                                     double radarRange,
                                                                     CallbackInfo ci) {
        wariumtactics$rememberLinkedSmallRadar(world, x, y, z, blockstate);
    }

    private static void wariumtactics$rememberLinkedSmallRadar(LevelAccessor world,
                                                               double x,
                                                               double y,
                                                               double z,
                                                               BlockState blockstate) {
        if (!(world instanceof ServerLevel level)) return;
        BlockPos pos = BlockPos.containing(x, y, z);
        ModularRadarSnapshotBuilder.rememberSmallRadarIfLinked(level, pos, blockstate);
    }
}
