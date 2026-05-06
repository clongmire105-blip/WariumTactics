package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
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
                .requiresCorrectToolForDrops());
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
        }

        BlockEntity blockentity = level.getBlockEntity(pos);
        if (blockentity instanceof RedstoneTimerBlockEntity timerBE) {
            NetworkHooks.openScreen((net.minecraft.server.level.ServerPlayer) player, timerBE, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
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
        if (!level.isClientSide && !oldState.is(state.getBlock())) {
            evaluateAndSchedule((ServerLevel) level, pos, state);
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

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) && direction == state.getValue(FACING) ? 15 : 0;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide) {
            evaluateAndSchedule((ServerLevel) level, pos, state);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof RedstoneTimerBlockEntity timerBE)) {
            return;
        }

        timerBE.scheduled = false;

        boolean powered = state.getValue(POWERED);
        boolean hasInput = hasTimerInput(level, pos, state);

        if (powered) {
            setPowered(level, pos, state, false);

            if (hasInput) {
                armAndSchedule(level, pos, level.getBlockState(pos), timerBE);
            } else if (timerBE.armed) {
                timerBE.armed = false;
                timerBE.setChanged();
            }
            return;
        }

        if (!timerBE.armed) {
            return;
        }

        if (!hasInput) {
            timerBE.armed = false;
            timerBE.setChanged();
            return;
        }

        timerBE.armed = false;
        timerBE.setChanged();
        setPowered(level, pos, state, true);
        timerBE.scheduled = true;
        level.scheduleTick(pos, this, 1);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return null;
    }

    private static boolean hasTimerInput(Level level, BlockPos pos, BlockState state) {
        Direction outputDir = state.getValue(FACING);
        for (Direction dir : Direction.values()) {
            if (dir == outputDir) {
                continue;
            }
            if (level.getSignal(pos.relative(dir), dir) > 0) {
                return true;
            }
        }
        return false;
    }

    private static void evaluateAndSchedule(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof RedstoneTimerBlockEntity timerBE)) {
            return;
        }

        if (state.getValue(POWERED)) {
            return;
        }

        boolean hasInput = hasTimerInput(level, pos, state);
        if (hasInput) {
            armAndSchedule(level, pos, state, timerBE);
        } else if (timerBE.armed || timerBE.scheduled) {
            timerBE.armed = false;
            timerBE.scheduled = false;
            timerBE.setChanged();
        }
    }

    private static void armAndSchedule(ServerLevel level, BlockPos pos, BlockState state, RedstoneTimerBlockEntity timerBE) {
        if (timerBE.scheduled) {
            return;
        }

        timerBE.armed = true;
        timerBE.scheduled = true;
        timerBE.setChanged();

        int delayTicks = Math.max(0, timerBE.delay);
        level.scheduleTick(pos, state.getBlock(), Math.max(1, delayTicks));
    }

    private static void setPowered(ServerLevel level, BlockPos pos, BlockState state, boolean powered) {
        if (state.getValue(POWERED) == powered) {
            return;
        }

        BlockState newState = state.setValue(POWERED, powered);
        level.setBlock(pos, newState, 3);
        level.updateNeighborsAt(pos, newState.getBlock());
        level.updateNeighborsAt(pos.relative(state.getValue(FACING)), newState.getBlock());
    }

    // --- Block Entity ---

    public static class RedstoneTimerBlockEntity extends BlockEntity implements MenuProvider {
        private int delay = 10;
        private boolean armed = false;
        private boolean scheduled = false;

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
            this.delay = Math.max(0, delay);
            this.armed = false;
            this.scheduled = false;
            setChanged();

            if (level instanceof ServerLevel serverLevel) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
                if (!getBlockState().getValue(POWERED) && hasTimerInput(serverLevel, worldPosition, getBlockState())) {
                    armAndSchedule(serverLevel, worldPosition, getBlockState(), this);
                }
            }
        }

        @Override
        public void load(net.minecraft.nbt.CompoundTag tag) {
            super.load(tag);
            this.delay = Math.max(0, tag.getInt("Delay"));
            this.armed = tag.getBoolean("Armed");
            this.scheduled = false;
        }

        @Override
        protected void saveAdditional(net.minecraft.nbt.CompoundTag tag) {
            super.saveAdditional(tag);
            tag.putInt("Delay", this.delay);
            tag.putBoolean("Armed", this.armed);
        }

        @Override
        public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public net.minecraft.nbt.CompoundTag getUpdateTag() {
            return saveWithoutMetadata();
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

        public RedstoneTimerMenu(int id, Inventory inv, FriendlyByteBuf extraData) {
            this(id, inv, (RedstoneTimerBlockEntity) inv.player.level().getBlockEntity(extraData.readBlockPos()));
        }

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
