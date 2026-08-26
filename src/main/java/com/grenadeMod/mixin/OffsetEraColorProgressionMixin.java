package com.grenadeMod.mixin;

import com.grenadeMod.compat.OffsetEraBlock;
import net.mcreator.crustychunks.init.CrustyChunksModBlocks;
import net.mcreator.crustychunks.procedures.ERAProcedureProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ERAProcedureProcedure.class, remap = false)
public abstract class OffsetEraColorProgressionMixin {
    private static final ThreadLocal<ColoredEraContext> WARIUMTACTICS$COLORED_ERA = new ThreadLocal<>();

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$startColoredOffsetEraAsNative(LevelAccessor world,
                                                                     double x,
                                                                     double y,
                                                                     double z,
                                                                     CallbackInfo ci) {
        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState coloredState = world.getBlockState(pos);
        if (!(coloredState.getBlock() instanceof OffsetEraBlock coloredBlock)) return;

        Direction facing = coloredState.getValue(OffsetEraBlock.FACING);
        int stage = coloredState.getValue(OffsetEraBlock.ERA_STAGE);
        WARIUMTACTICS$COLORED_ERA.set(new ColoredEraContext(pos, coloredBlock, facing));

        BlockState nativeState = stateWithFacing(nativeBlockForStage(stage).defaultBlockState(), facing);
        world.setBlock(pos, nativeState, 2);
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$restoreColoredOffsetEra(LevelAccessor world,
                                                               double x,
                                                               double y,
                                                               double z,
                                                               CallbackInfo ci) {
        ColoredEraContext context = WARIUMTACTICS$COLORED_ERA.get();
        WARIUMTACTICS$COLORED_ERA.remove();
        if (context == null) return;

        BlockState nativeResult = world.getBlockState(context.pos());
        int remainingStage = nativeStage(nativeResult.getBlock());
        if (remainingStage == 0) return;

        BlockState coloredResult = context.block().defaultBlockState()
                .setValue(OffsetEraBlock.FACING, context.facing())
                .setValue(OffsetEraBlock.ERA_STAGE, remainingStage);
        world.setBlock(context.pos(), coloredResult, 3);
    }

    private static Block nativeBlockForStage(int stage) {
        return switch (stage) {
            case 1 -> CrustyChunksModBlocks.OFFSET_ERA_1.get();
            case 2 -> CrustyChunksModBlocks.OFFSET_ERA_2.get();
            case 3 -> CrustyChunksModBlocks.OFFSET_ERA_3.get();
            default -> CrustyChunksModBlocks.OFFSET_ERA_4.get();
        };
    }

    private static int nativeStage(Block block) {
        if (block == CrustyChunksModBlocks.OFFSET_ERA_1.get()) return 1;
        if (block == CrustyChunksModBlocks.OFFSET_ERA_2.get()) return 2;
        if (block == CrustyChunksModBlocks.OFFSET_ERA_3.get()) return 3;
        if (block == CrustyChunksModBlocks.OFFSET_ERA_4.get()) return 4;
        return 0;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState stateWithFacing(BlockState state, Direction facing) {
        for (Property property : state.getProperties()) {
            if ("facing".equals(property.getName()) && property.getValueClass() == Direction.class) {
                return state.setValue(property, facing);
            }
        }
        return state;
    }

    private record ColoredEraContext(BlockPos pos, OffsetEraBlock block, Direction facing) {}
}
