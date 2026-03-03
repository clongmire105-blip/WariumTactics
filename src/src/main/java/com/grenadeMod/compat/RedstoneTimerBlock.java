package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

public class RedstoneTimerBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock {
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    protected static final VoxelShape FLOOR_SHAPE = Block.box(2.0D, 0.0D, 2.0D, 14.0D, 4.0D, 14.0D);
    protected static final VoxelShape CEILING_SHAPE = Block.box(2.0D, 12.0D, 2.0D, 14.0D, 16.0D, 14.0D);
    protected static final VoxelShape WALL_NORTH_SHAPE = Block.box(2.0D, 2.0D, 12.0D, 14.0D, 14.0D, 16.0D);
    protected static final VoxelShape WALL_SOUTH_SHAPE = Block.box(2.0D, 2.0D, 0.0D, 14.0D, 14.0D, 4.0D);
    protected static final VoxelShape WALL_WEST_SHAPE = Block.box(12.0D, 2.0D, 2.0D, 16.0D, 14.0D, 14.0D);
    protected static final VoxelShape WALL_EAST_SHAPE = Block.box(0.0D, 2.0D, 2.0D, 4.0D, 14.0D, 14.0D);

    public RedstoneTimerBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(1.0F)
                .sound(SoundType.METAL)
                .noOcclusion()
        );
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(FACE, AttachFace.FLOOR)
                .setValue(POWERED, Boolean.FALSE));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        AttachFace face = state.getValue(FACE);
        Direction direction = state.getValue(FACING);
        if (face == AttachFace.FLOOR) {
            return FLOOR_SHAPE;
        } else if (face == AttachFace.CEILING) {
            return CEILING_SHAPE;
        } else {
            switch (direction) {
                case NORTH: return WALL_NORTH_SHAPE;
                case SOUTH: return WALL_SOUTH_SHAPE;
                case WEST: return WALL_WEST_SHAPE;
                case EAST:
                default: return WALL_EAST_SHAPE;
            }
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FACE, POWERED);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedstoneTimerBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        } else {
            BlockEntity blockentity = level.getBlockEntity(pos);
            if (blockentity instanceof RedstoneTimerBlockEntity timerBE) {
                NetworkHooks.openScreen((net.minecraft.server.level.ServerPlayer) player, timerBE, buf -> buf.writeBlockPos(pos));
            }
            return InteractionResult.CONSUME;
        }
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player) {
            BlockEntity blockentity = level.getBlockEntity(pos);
            if (blockentity instanceof RedstoneTimerBlockEntity timerBE) {
                NetworkHooks.openScreen((net.minecraft.server.level.ServerPlayer) player, timerBE, buf -> buf.writeBlockPos(pos));
            }
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide) {
            // Ideally trigger GUI here for the player who placed it.
            // But onPlace doesn't give us the player easily. 
            // We might need to handle this in Item.useOn or similar.
        }
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return this.getSignal(state, level, pos, direction);
    }

    private static final ThreadLocal<Set<BlockPos>> CALCULATING_POSITIONS = ThreadLocal.withInitial(HashSet::new);

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (direction != state.getValue(FACING)) {
            return 0;
        }

        int baseSignal = state.getValue(POWERED) ? 15 : 0;

        if (level instanceof Level l) {
            Set<BlockPos> calculating = CALCULATING_POSITIONS.get();
            if (!calculating.contains(pos)) {
                calculating.add(pos);
                try {
                    int maxIncoming = 0;
                    for (Direction dir : Direction.values()) {
                        int incoming = l.getSignal(pos.relative(dir), dir);
                        if (incoming > maxIncoming) maxIncoming = incoming;
                    }
                    return Math.max(baseSignal, maxIncoming);
                } finally {
                    calculating.remove(pos);
                }
            }
        }
        return baseSignal;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        level.updateNeighborsAt(pos, this);
    }

    @Override
    public void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        // Handled by BlockEntity ticker
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == BLOCK_ENTITY_TYPE.get() ? (level1, pos1, state1, blockEntity) -> RedstoneTimerBlockEntity.tick(level1, pos1, state1, (RedstoneTimerBlockEntity) blockEntity) : null;
    }

    // --- Block Entity ---

    public static class RedstoneTimerBlockEntity extends BlockEntity implements MenuProvider {
        private int delay = 10;
        private int remainingTicks = -1;

        public RedstoneTimerBlockEntity(BlockPos pos, BlockState state) {
            super(BLOCK_ENTITY_TYPE.get(), pos, state);
        }

        @Override
        public net.minecraft.network.chat.Component getDisplayName() {
            return net.minecraft.network.chat.Component.translatable("block.wariumtactics.redstone_timer");
        }

        @Nullable
        @Override
        public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
            return new RedstoneTimerMenu(id, inventory, this);
        }

        public int getDelay() {
            return delay;
        }

        public void setDelay(int delay) {
            this.delay = delay;
            this.remainingTicks = -1; // Reset countdown on change
            setChanged();
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
        }

        @Override
        public void load(net.minecraft.nbt.CompoundTag tag) {
            super.load(tag);
            this.delay = tag.getInt("Delay");
            this.remainingTicks = tag.getInt("RemainingTicks");
        }

        @Override
        protected void saveAdditional(net.minecraft.nbt.CompoundTag tag) {
            super.saveAdditional(tag);
            tag.putInt("Delay", this.delay);
            tag.putInt("RemainingTicks", this.remainingTicks);
        }

        @Override
        public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public net.minecraft.nbt.CompoundTag getUpdateTag() {
            return saveWithoutMetadata();
        }

        public static void tick(Level level, BlockPos pos, BlockState state, RedstoneTimerBlockEntity blockEntity) {
            if (level.isClientSide) return;

            boolean isPowered = state.getValue(POWERED);
            Direction facing = state.getValue(FACING);

            if (isPowered) {
                // We are in the 1-tick ON pulse
                if (blockEntity.remainingTicks > 0) {
                    blockEntity.remainingTicks--;
                } else {
                    // Pulse finished
                    level.setBlock(pos, state.setValue(POWERED, false), 3);
                    blockEntity.remainingTicks = -1;
                }
            } else {
                int maxIncoming = 0;
                for (Direction dir : Direction.values()) {
                    int incoming = level.getSignal(pos.relative(dir), dir);
                    if (incoming > maxIncoming) maxIncoming = incoming;
                }

                if (maxIncoming > 0) {
                    if (blockEntity.remainingTicks == -1) {
                        blockEntity.remainingTicks = blockEntity.delay;
                    }

                    if (blockEntity.remainingTicks > 0) {
                        blockEntity.remainingTicks--;
                    } else {
                        // Delay finished, start pulse
                        level.setBlock(pos, state.setValue(POWERED, true), 3);
                        blockEntity.remainingTicks = 1; // 1 tick pulse
                    }
                } else {
                    // No input signal, reset countdown
                    blockEntity.remainingTicks = -1;
                }
            }
        }
    }

    // --- Registration ---

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, grenadeMod.MODID);

    public static final RegistryObject<Block> REDSTONE_TIMER =
            BLOCKS.register("redstone_timer", RedstoneTimerBlock::new);

    public static final RegistryObject<Item> REDSTONE_TIMER_ITEM =
            ITEMS.register("redstone_timer",
                    () -> new BlockItem(REDSTONE_TIMER.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<RedstoneTimerBlockEntity>> BLOCK_ENTITY_TYPE =
            BLOCK_ENTITIES.register("redstone_timer",
                    () -> BlockEntityType.Builder.of(RedstoneTimerBlockEntity::new, REDSTONE_TIMER.get()).build(null));

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, grenadeMod.MODID);

    public static final RegistryObject<MenuType<RedstoneTimerMenu>> REDSTONE_TIMER_MENU =
            MENUS.register("redstone_timer", () -> net.minecraftforge.common.extensions.IForgeMenuType.create(RedstoneTimerMenu::new));

    // --- Menu ---

    public static class RedstoneTimerMenu extends AbstractContainerMenu {
        private final RedstoneTimerBlockEntity blockEntity;

        // Client constructor
        public RedstoneTimerMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
            this(id, inv, (RedstoneTimerBlockEntity) inv.player.level().getBlockEntity(extraData.readBlockPos()));
        }

        // Server constructor
        public RedstoneTimerMenu(int id, Inventory inv, RedstoneTimerBlockEntity entity) {
            super(REDSTONE_TIMER_MENU.get(), id);
            this.blockEntity = entity;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        public RedstoneTimerBlockEntity getBlockEntity() {
            return blockEntity;
        }
    }
}
