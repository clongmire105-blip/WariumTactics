package com.grenadeMod.mixin;

import net.mcreator.valkyrienwarium.procedures.DragHandleOnBlockRightClickedProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DragHandleOnBlockRightClickedProcedure.class, remap = false)
public abstract class DragHandlePushMixin {
    @Inject(method = "execute", at = @At("TAIL"), remap = false)
    private static void wariumtactics$reverseForceWhenSneaking(LevelAccessor world,
                                                                double x,
                                                                double y,
                                                                double z,
                                                                Entity entity,
                                                                CallbackInfo ci) {
        if (world.isClientSide() || entity == null || !entity.isShiftKeyDown()) return;

        BlockPos pos = BlockPos.containing(x, y, z);
        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity == null) return;

        CompoundTag data = blockEntity.getPersistentData();
        data.putDouble("PullX", -data.getDouble("PullX"));
        data.putDouble("PullY", -data.getDouble("PullY"));
        data.putDouble("PullZ", -data.getDouble("PullZ"));
        blockEntity.setChanged();

        if (world instanceof Level level) {
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }
}
