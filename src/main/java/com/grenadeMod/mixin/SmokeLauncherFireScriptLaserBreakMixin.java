package com.grenadeMod.mixin;

import com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Breaks laser-designator paint when a Warium smoke launcher fires from the painted VS ship. */
@Mixin(value = net.mcreator.crustychunks.procedures.SmokeLauncherFireScriptProcedure.class, remap = false)
public class SmokeLauncherFireScriptLaserBreakMixin {
    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/level/block/state/BlockState;)V",
            at = @At("HEAD"),
            remap = false
    )
    private static void wt$breakLaserPaintOnSmokeLaunch(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        if (!(world instanceof Level level) || level.isClientSide()) return;

        BlockPos pos = BlockPos.containing(x, y, z);
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        double cooldown = be.getPersistentData().getDouble("Cooldown");
        double ammo = be.getPersistentData().getDouble("Ammo");
        if (cooldown < 1.0D && ammo >= 1.0D) {
            LaserDesignationServerEvents.smokeLauncherFired(level, pos);
        }
    }
}
