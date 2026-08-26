package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

public class RsCameraBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final ResourceLocation ATTACHMENT_TOOL_ID = new ResourceLocation("valkyrien_warium", "vehicular_wrench");
    private static final ResourceLocation MULTI_ATTACHMENT_TOOL_ID = new ResourceLocation("valkyrien_warium", "multi_attatchment_tool");
    private static final ResourceLocation ALUMINUM_PLATING_ID = new ResourceLocation("crusty_chunks", "aluminum_plating");
    private static final ResourceLocation STEEL_PLATING_ID = new ResourceLocation("crusty_chunks", "steel_plating");

    // Exact outline/collision volumes from WariumVS's Laser Designator block.
    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(3.0D, 3.0D, 6.0D, 13.0D, 13.0D, 16.0D),
            Block.box(4.0D, 4.0D, 2.0D, 12.0D, 12.0D, 6.0D));
    private static final VoxelShape SHAPE_SOUTH = Shapes.or(
            Block.box(3.0D, 3.0D, 0.0D, 13.0D, 13.0D, 10.0D),
            Block.box(4.0D, 4.0D, 10.0D, 12.0D, 12.0D, 14.0D));
    private static final VoxelShape SHAPE_EAST = Shapes.or(
            Block.box(0.0D, 3.0D, 3.0D, 10.0D, 13.0D, 13.0D),
            Block.box(10.0D, 4.0D, 4.0D, 14.0D, 12.0D, 12.0D));
    private static final VoxelShape SHAPE_WEST = Shapes.or(
            Block.box(6.0D, 3.0D, 3.0D, 16.0D, 13.0D, 13.0D),
            Block.box(2.0D, 4.0D, 4.0D, 6.0D, 12.0D, 12.0D));

    public RsCameraBlock(Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) return InteractionResult.PASS;

        if (isAttachmentTool(stack)) {
            if (!level.isClientSide && player instanceof ServerPlayer sp) {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof RsCameraBlockEntity rbe) {
                    NetworkHooks.openScreen(sp, rbe, pos);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (stack.getItem() == ModItems.CAMERA_CONTROL_CARD.get()) {
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                CameraControlCardItem.linkToCamera(stack, sl, pos, (player instanceof ServerPlayer sp) ? sp : null);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.75f, 1.2f);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal("Linked camera control card."), true);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && state.getBlock() != newState.getBlock()) {
            try {
                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof RsCameraBlockEntity rbe && level instanceof ServerLevel sl) {
                    rbe.discardOwnedEntities(sl);
                    // Intentionally do NOT drop upgrades here. Player mining handles that separately.
                    rbe.clearUpgradesWithoutDrop();
                }
            } catch (Throwable ignored) {}
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof RsCameraBlockEntity rbe) {
                rbe.dropUpgrades();
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState ref = getReferenceArmorState(level, pos);
        if (ref != null && ref.getBlock() != this) {
            return ref.getBlock().getDestroyProgress(ref, player, level, pos);
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        BlockState ref = getReferenceArmorState(level, pos);
        if (ref != null && ref.getBlock() != this) {
            return ref.getExplosionResistance(level, pos, explosion);
        }
        return super.getExplosionResistance();
    }

    private static boolean isAttachmentTool(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && (ATTACHMENT_TOOL_ID.equals(key) || MULTI_ATTACHMENT_TOOL_ID.equals(key));
    }

    @Nullable
    private static BlockState getReferenceArmorState(BlockGetter level, BlockPos pos) {
        ResourceLocation key = STEEL_PLATING_ID;
        if (level.getBlockEntity(pos) instanceof RsCameraBlockEntity rbe && !rbe.hasSteelHousingUpgrade()) {
            key = ALUMINUM_PLATING_ID;
        }
        Block block = ForgeRegistries.BLOCKS.getValue(key);
        return block != null ? block.defaultBlockState() : null;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RsCameraBlockEntity(pos, state);
    }

    private static VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            default -> SHAPE_NORTH;
        };
    }
}
