package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A thin, surface-mounted C4 block.
 *
 * <p>The {@code FACING} block-state property remembers which face was clicked.
 * Minecraft stores that value with every placed C4 block, allowing this class
 * to choose the matching shape, rotate correctly, and remove C4 when its
 * supporting block disappears.  {@link EntityBlock} indicates that
 * {@link C4BlockEntity} holds additional per-block data such as owner and
 * arming state.</p>
 */
public class C4Block extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    private static final VoxelShape SHAPE_UP = Block.box(1.0D, 0.0D, 4.0D, 15.0D, 3.0D, 12.0D);
    private static final VoxelShape SHAPE_DOWN = Block.box(1.0D, 13.0D, 4.0D, 15.0D, 16.0D, 12.0D);
    private static final VoxelShape SHAPE_NORTH = Block.box(1.0D, 4.0D, 13.0D, 15.0D, 12.0D, 16.0D);
    private static final VoxelShape SHAPE_SOUTH = Block.box(1.0D, 4.0D, 0.0D, 15.0D, 12.0D, 3.0D);
    private static final VoxelShape SHAPE_EAST = Block.box(0.0D, 4.0D, 1.0D, 3.0D, 12.0D, 15.0D);
    private static final VoxelShape SHAPE_WEST = Block.box(13.0D, 4.0D, 1.0D, 16.0D, 12.0D, 15.0D);

    /** Sets physical properties and the default orientation before registration. */
    public C4Block() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_GREEN)
                .strength(0.8F, 6.0F)
                .sound(SoundType.SLIME_BLOCK)
                .noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    /** Tells Minecraft that each C4 block stores a {@code FACING} value. */
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    /** Mounts the C4 against the face the player clicked. */
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    /**
     * Requires a non-air supporting block directly behind the mounted C4 and
     * prevents attaching C4 directly to another C4 block.
     */
    public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos supportPos = pos.relative(facing.getOpposite());
        BlockState support = level.getBlockState(supportPos);
        C4Block c4 = C4Content.c4Block();
        return !support.isAir() && (c4 == null || !support.is(c4));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new C4BlockEntity(pos, state);
    }

    private static VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            case UP -> SHAPE_UP;
        };
    }
}
