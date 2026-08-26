package com.grenadeMod.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

public class HydraRocketPodBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final ResourceLocation ATTACHMENT_TOOL_ID = new ResourceLocation("valkyrien_warium", "vehicular_wrench");
    private static final ResourceLocation MULTI_ATTACHMENT_TOOL_ID = new ResourceLocation("valkyrien_warium", "multi_attatchment_tool");

    public HydraRocketPodBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(5.0F, 15.0F)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HydraRocketPodBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != HydraRocketContent.HYDRA_ROCKET_POD_BLOCK_ENTITY.get()) {
            return null;
        }
        return (lvl, pos, blockState, be) -> {
            if (be instanceof HydraRocketPodBlockEntity pod) {
                HydraRocketPodBlockEntity.serverTick(lvl, pos, blockState, pod);
            }
        };
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof HydraRocketPodBlockEntity pod)) {
            return InteractionResult.PASS;
        }

        if (isAttachmentTool(stack)) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            HydraRocketPodBlockEntity.FireMode mode = pod.cycleFireMode();
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.8F, 1.0F);
            player.displayClientMessage(Component.literal("Mosquito fire mode: " + mode.getDisplayName())
                    .withStyle(ChatFormatting.AQUA), true);
            return InteractionResult.CONSUME;
        }

        HydraRocketPodBlockEntity.AmmoType heldAmmoType = HydraRocketPodBlockEntity.AmmoType.fromStack(stack);
        if (level.isClientSide) {
            if (stack.isEmpty() || heldAmmoType != HydraRocketPodBlockEntity.AmmoType.NONE) {
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        if (heldAmmoType != HydraRocketPodBlockEntity.AmmoType.NONE) {
            if (!pod.canSwitchTo(heldAmmoType)) {
                player.displayClientMessage(Component.literal("Pod loaded with " + pod.getAmmoType().getDisplayName() + "s. Unload first to switch ammo types.")
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
            if (!pod.loadOne(heldAmmoType)) {
                player.displayClientMessage(Component.literal(pod.getAmmoType().getDisplayName() + "s: " + pod.getAmmoCount() + "/" + HydraRocketPodBlockEntity.MAX_AMMO)
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7F, 1.1F);
            player.displayClientMessage(Component.literal("Loaded " + heldAmmoType.getDisplayName() + " — " + pod.getAmmoCount() + "/" + HydraRocketPodBlockEntity.MAX_AMMO)
                    .withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.CONSUME;
        }

        if (stack.isEmpty()) {
            ItemStack unloaded = pod.unloadOne();
            if (unloaded.isEmpty()) {
                player.displayClientMessage(Component.literal("Pod Empty — 0/" + HydraRocketPodBlockEntity.MAX_AMMO)
                        .withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
            if (!player.addItem(unloaded)) {
                player.drop(unloaded, false);
            }
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.7F, 1.0F);
            player.displayClientMessage(Component.literal("Unloaded " + unloaded.getHoverName().getString() + " — " + pod.getAmmoCount() + "/" + HydraRocketPodBlockEntity.MAX_AMMO)
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.CONSUME;
        }

        return InteractionResult.PASS;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && !oldState.is(state.getBlock())) {
            updatePoweredState((ServerLevel) level, pos, state);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide) {
            updatePoweredState((ServerLevel) level, pos, state);
        }
    }

    private void updatePoweredState(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof HydraRocketPodBlockEntity pod)) {
            return;
        }

        boolean isPoweredNow = level.hasNeighborSignal(pos);
        if (isPoweredNow && !pod.isRedstonePowered()) {
            pod.setRedstonePowered(true);
            HydraRocketPodBlockEntity.FireResult result = pod.beginFiringSequence(level, pos, state);
            if (result == HydraRocketPodBlockEntity.FireResult.MISSING_CHAMBERS) {
                HydraRocketPodBlockEntity.notifyNearbyPlayers(level, pos, Component.literal("Unable to fire. Need one Mosquito chamber behind the pod").withStyle(ChatFormatting.RED));
            }
        } else if (!isPoweredNow && pod.isRedstonePowered()) {
            pod.setRedstonePowered(false);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity instanceof HydraRocketPodBlockEntity pod) {
                pod.dropAmmo();
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    private static boolean isAttachmentTool(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return ATTACHMENT_TOOL_ID.equals(key) || MULTI_ATTACHMENT_TOOL_ID.equals(key);
    }
}
