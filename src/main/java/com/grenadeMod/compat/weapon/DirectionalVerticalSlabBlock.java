package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;

/**
 * A Quark-style vertical slab whose left/right half is local to the weapon's
 * facing. Keeping the half local lets the cannon and its barrels rotate as one
 * assembly without changing which pair of firing lanes each half owns.
 */
public class DirectionalVerticalSlabBlock extends Block implements SimpleWaterloggedBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<VerticalSlabType> TYPE =
            EnumProperty.create("type", VerticalSlabType.class);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private static final VoxelShape WEST_HALF = Block.box(0, 0, 0, 8, 16, 16);
    private static final VoxelShape EAST_HALF = Block.box(8, 0, 0, 16, 16, 16);
    private static final VoxelShape NORTH_HALF = Block.box(0, 0, 0, 16, 16, 8);
    private static final VoxelShape SOUTH_HALF = Block.box(0, 0, 8, 16, 16, 16);

    public DirectionalVerticalSlabBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.NORTH)
                .setValue(TYPE, VerticalSlabType.LEFT)
                .setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TYPE, WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState existing = context.getLevel().getBlockState(pos);
        if (existing.is(this)) {
            return existing.setValue(TYPE, VerticalSlabType.DOUBLE).setValue(WATERLOGGED, false);
        }

        Direction facing = context.getHorizontalDirection().getOpposite();
        FluidState fluid = context.getLevel().getFluidState(pos);
        return defaultBlockState()
                .setValue(FACING, facing)
                .setValue(TYPE, halfForNewPlacement(context, facing))
                .setValue(WATERLOGGED, fluid.getType() == Fluids.WATER);
    }

    private static VerticalSlabType halfForNewPlacement(BlockPlaceContext context, Direction facing) {
        Direction right = facing.getClockWise();
        Direction clickedFace = context.getClickedFace();
        if (clickedFace.getAxis().isHorizontal() && clickedFace.getAxis() == right.getAxis()) {
            Direction touchingHalf = clickedFace.getOpposite();
            return touchingHalf == right ? VerticalSlabType.RIGHT : VerticalSlabType.LEFT;
        }

        return halfFromHitPosition(context, facing);
    }

    private static VerticalSlabType halfForReplacement(BlockPlaceContext context, Direction facing) {
        Direction right = facing.getClockWise();
        Direction clickedFace = context.getClickedFace();
        if (clickedFace.getAxis().isHorizontal() && clickedFace.getAxis() == right.getAxis()) {
            return clickedFace == right ? VerticalSlabType.RIGHT : VerticalSlabType.LEFT;
        }

        return halfFromHitPosition(context, facing);
    }

    private static VerticalSlabType halfFromHitPosition(BlockPlaceContext context, Direction facing) {
        Direction right = facing.getClockWise();
        BlockPos pos = context.getClickedPos();
        Vec3 click = context.getClickLocation();
        double x = click.x - pos.getX() - 0.5D;
        double z = click.z - pos.getZ() - 0.5D;
        double lateral = x * right.getStepX() + z * right.getStepZ();
        return lateral >= 0.0D ? VerticalSlabType.RIGHT : VerticalSlabType.LEFT;
    }

    @Override
    public boolean canBeReplaced(BlockState state, @NotNull BlockPlaceContext context) {
        ItemStack held = context.getItemInHand();
        if (state.getValue(TYPE) == VerticalSlabType.DOUBLE || held.getItem() != asItem()) {
            return false;
        }
        return halfForReplacement(context, state.getValue(FACING)) != state.getValue(TYPE);
    }

    @Override
    public @NotNull VoxelShape getShape(
            BlockState state, @NotNull BlockGetter level, @NotNull BlockPos pos,
            @NotNull CollisionContext context) {
        VerticalSlabType type = state.getValue(TYPE);
        if (type == VerticalSlabType.DOUBLE) {
            return Shapes.block();
        }

        Direction side = type == VerticalSlabType.RIGHT
                ? state.getValue(FACING).getClockWise()
                : state.getValue(FACING).getCounterClockWise();
        return switch (side) {
            case WEST -> WEST_HALF;
            case EAST -> EAST_HALF;
            case NORTH -> NORTH_HALF;
            case SOUTH -> SOUTH_HALF;
            default -> Shapes.block();
        };
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state) {
        return state.getValue(TYPE) != VerticalSlabType.DOUBLE;
    }

    @Override
    public @NotNull FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public boolean placeLiquid(
            @NotNull LevelAccessor level, @NotNull BlockPos pos, BlockState state,
            @NotNull FluidState fluidState) {
        return state.getValue(TYPE) != VerticalSlabType.DOUBLE
                && SimpleWaterloggedBlock.super.placeLiquid(level, pos, state, fluidState);
    }

    @Override
    public boolean canPlaceLiquid(
            @NotNull BlockGetter level, @NotNull BlockPos pos,
            BlockState state, @NotNull Fluid fluid) {
        return state.getValue(TYPE) != VerticalSlabType.DOUBLE
                && SimpleWaterloggedBlock.super.canPlaceLiquid(level, pos, state, fluid);
    }

    @Override
    public @NotNull BlockState updateShape(
            BlockState state, @NotNull Direction direction, @NotNull BlockState neighbor,
            @NotNull LevelAccessor level, @NotNull BlockPos pos, @NotNull BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        Direction facing = state.getValue(FACING);
        Direction halfDirection = state.getValue(TYPE) == VerticalSlabType.RIGHT
                ? facing.getClockWise()
                : facing.getCounterClockWise();
        Direction mirroredFacing = mirror.mirror(facing);
        Direction mirroredHalf = mirror.mirror(halfDirection);
        VerticalSlabType mirroredType = state.getValue(TYPE) == VerticalSlabType.DOUBLE
                ? VerticalSlabType.DOUBLE
                : mirroredHalf == mirroredFacing.getClockWise()
                        ? VerticalSlabType.RIGHT
                        : VerticalSlabType.LEFT;
        return state.setValue(FACING, mirroredFacing).setValue(TYPE, mirroredType);
    }
}
