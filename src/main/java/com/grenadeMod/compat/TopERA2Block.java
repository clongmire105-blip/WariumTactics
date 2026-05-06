package com.grenadeMod.compat;

import net.mcreator.crustychunks.procedures.ERAProcedureProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class TopERA2Block extends Block {
    public static final DirectionProperty FACING = DirectionalBlock.FACING;

    /*
     * These shapes intentionally mirror crusty_chunks:era_2's placement frame.
     * Warium's ERA2 block stores FACING as context.getClickedFace().getOpposite(),
     * so the shape for a given FACING must follow that support-side convention.
     *
     * For this top-half variant, side-mounted faces use the same 4-block-thick,
     * two-tile footprint as ERA2, shifted from Y 0-8 up to Y 8-16. UP/DOWN keep
     * Warium's original floor/ceiling shapes so the block correctly attaches to
     * both tops and undersides of blocks.
     *
     * Warium's stock ERA blocks have an empty collision shape and react through
     * ERAProcedureProcedure when they are exploded. This variant also reacts when
     * a Warium projectile directly strikes the outline shape, which covers Peeler
     * rockets and other crusty_chunks projectiles before their own hit procedure
     * can consume the impact.
     */
    private static final VoxelShape NORTH_SHAPE = Shapes.or(
            box(0.0D, 8.0D, 0.0D, 8.0D, 16.0D, 4.0D),
            box(8.0D, 8.0D, 0.0D, 16.0D, 16.0D, 4.0D)
    );
    private static final VoxelShape SOUTH_SHAPE = Shapes.or(
            box(0.0D, 8.0D, 12.0D, 8.0D, 16.0D, 16.0D),
            box(8.0D, 8.0D, 12.0D, 16.0D, 16.0D, 16.0D)
    );
    private static final VoxelShape EAST_SHAPE = Shapes.or(
            box(12.0D, 8.0D, 0.0D, 16.0D, 16.0D, 8.0D),
            box(12.0D, 8.0D, 8.0D, 16.0D, 16.0D, 16.0D)
    );
    private static final VoxelShape WEST_SHAPE = Shapes.or(
            box(0.0D, 8.0D, 0.0D, 4.0D, 16.0D, 8.0D),
            box(0.0D, 8.0D, 8.0D, 4.0D, 16.0D, 16.0D)
    );
    private static final VoxelShape UP_SHAPE = Shapes.or(
            box(0.0D, 12.0D, 8.0D, 8.0D, 16.0D, 16.0D),
            box(8.0D, 12.0D, 8.0D, 16.0D, 16.0D, 16.0D)
    );
    private static final VoxelShape DOWN_SHAPE = Shapes.or(
            box(0.0D, 0.0D, 0.0D, 8.0D, 4.0D, 8.0D),
            box(8.0D, 0.0D, 0.0D, 16.0D, 4.0D, 8.0D)
    );

    public TopERA2Block() {
        super(BlockBehaviour.Properties.of()
                .sound(SoundType.METAL)
                .strength(7.0F, 10.0F)
                .noOcclusion()
        );
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter reader, BlockPos pos) {
        return true;
    }

    @Override
    public int getLightBlock(BlockState state, BlockGetter worldIn, BlockPos pos) {
        return 0;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH_SHAPE;
            case EAST -> EAST_SHAPE;
            case WEST -> WEST_SHAPE;
            case UP -> UP_SHAPE;
            case DOWN -> DOWN_SHAPE;
            case NORTH -> NORTH_SHAPE;
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    public void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        super.onProjectileHit(level, state, hit, projectile);

        if (!level.isClientSide && isWariumProjectile(projectile)) {
            BlockPos pos = hit.getBlockPos();
            ERAProcedureProcedure.execute(level, pos.getX(), pos.getY(), pos.getZ());
        }
    }

    private static boolean isWariumProjectile(Projectile projectile) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType());
        return id != null && "crusty_chunks".equals(id.getNamespace());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirrorIn) {
        return state.rotate(mirrorIn.getRotation(state.getValue(FACING)));
    }

    @Override
    public void wasExploded(Level level, BlockPos pos, Explosion explosion) {
        super.wasExploded(level, pos, explosion);
        ERAProcedureProcedure.execute(level, pos.getX(), pos.getY(), pos.getZ());
    }
}
