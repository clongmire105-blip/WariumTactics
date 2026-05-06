package com.grenadeMod.mixin;

import com.grenadeMod.compat.MineClusterControlSupport;
import net.mcreator.crustychunks.procedures.OrdinanceCorePowerProcedure;
import net.mcreator.crustychunks.procedures.OrdinanceCoreTriggerProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = OrdinanceCoreTriggerProcedure.class, remap = false)
public abstract class OrdinanceCoreTriggerMineClusterMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$mineClusterControlTrigger(LevelAccessor world, double x, double y, double z, BlockState state, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;

        BlockPos corePos = BlockPos.containing(x, y, z);
        if (!MineClusterControlSupport.isMineClusterOrdinanceCore(level, corePos)) return;

        BlockEntity coreBe = level.getBlockEntity(corePos);
        if (coreBe == null) {
            ci.cancel();
            return;
        }

        CompoundTag coreTag = coreBe.getPersistentData();
        BlockPos controlPos = MineClusterControlSupport.readControlPos(coreTag);
        if (controlPos == null) {
            ci.cancel();
            return;
        }

        BlockEntity controlBe = level.getBlockEntity(controlPos);
        if (controlBe == null) {
            ci.cancel();
            return;
        }

        double trigger = MineClusterControlSupport.readControlTrigger(controlBe, MineClusterControlSupport.readChannel(coreTag));
        coreTag.putDouble("Trigger", trigger);
        coreBe.setChanged();
        level.sendBlockUpdated(corePos, state, state, 3);

        if (trigger > 0.0D) {
            OrdinanceCorePowerProcedure.execute(level, x, y, z, state);
            BlockEntity after = level.getBlockEntity(corePos);
            if (after != null) {
                after.getPersistentData().putDouble("Trigger", 0.0D);
                after.setChanged();
            }
        }

        ci.cancel();
    }
}
