package com.grenadeMod.compat;

import com.grenadeMod.compat.weapon.WeaponHudLinkSavedData;
import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class MineClusterBombContent {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, grenadeMod.MODID);

    public static final RegistryObject<Block> CLUSTER_OF_MINES_BLOCK = BLOCKS.register("cluster_of_mines", ClusterOfMinesBlock::new);
    public static final RegistryObject<Item> CLUSTER_OF_MINES_ITEM = ITEMS.register("cluster_of_mines",
            () -> new BlockItem(CLUSTER_OF_MINES_BLOCK.get(), new Item.Properties()) {
                @Override public String getDescriptionId() { return "block." + grenadeMod.MODID + ".cluster_of_mines"; }
            });
    public static final RegistryObject<BlockEntityType<ClusterOfMinesBlockEntity>> CLUSTER_OF_MINES_BE = BLOCK_ENTITIES.register(
            "cluster_of_mines",
            () -> BlockEntityType.Builder.of(ClusterOfMinesBlockEntity::new, CLUSTER_OF_MINES_BLOCK.get()).build(null)
    );

    @SubscribeEvent
    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SEARCH) event.accept(CLUSTER_OF_MINES_ITEM.get());
    }


    public static class ClusterOfMinesBlock extends Block implements EntityBlock {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
        private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 16.0, 14.0);

        public ClusterOfMinesBlock() {
            super(BlockBehaviour.Properties.of().strength(1.0f, 10.0f).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops());
            registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.WALL));
        }

        private static AttachFace faceForDirection(Direction dir) {
            if (dir == Direction.DOWN) return AttachFace.CEILING;
            if (dir == Direction.UP) return AttachFace.FLOOR;
            return AttachFace.WALL;
        }

        private static Direction launchDirection(BlockState state) {
            return state.getValue(FACE) == AttachFace.FLOOR ? Direction.UP : state.getValue(FACE) == AttachFace.CEILING ? Direction.DOWN : state.getValue(FACING);
        }


        private static void fireMineCluster(ServerLevel level, BlockPos pos, BlockState state, net.minecraft.util.RandomSource random) {
            double yOffset = net.mcreator.crustychunks.procedures.OffsetReturnProcedure.execute(level, pos.getX(), pos.getY(), pos.getZ());
            Direction localDirection = launchDirection(state);
            Vec3 spawn = new Vec3(pos.getX() + 0.5D, pos.getY() + yOffset, pos.getZ() + 0.5D);
            Vec3 launch = new Vec3(localDirection.getStepX(), localDirection.getStepY(), localDirection.getStepZ());

            if (ModList.get().isLoaded("valkyrienskies")) {
                try {
                    spawn = ValkyrienSkiesHelper.toWorldCoordinates(level, pos, spawn);
                    launch = ValkyrienSkiesHelper.toWorldDirection(level, pos, launch);
                } catch (Throwable ignored) {}
            }

            MineClusterSupport.spawnMineClusterBomblets(level, spawn, launch.scale(Mth.nextFloat(random, 0.2f, 0.4f)), 0.3f, 30.0f);
            level.removeBlock(pos, false);
        }

        private static boolean tryFireFromControlTrigger(ServerLevel level, BlockPos pos, BlockState state, net.minecraft.util.RandomSource random) {
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof ClusterOfMinesBlockEntity)) return false;

            CompoundTag pd = be.getPersistentData();
            BlockPos controlPos = MineClusterControlSupport.readControlPos(pd);
            if (controlPos == null) return false;

            BlockEntity controlBe = level.getBlockEntity(controlPos);
            if (controlBe == null) return false;

            double trigger = MineClusterControlSupport.readControlTrigger(controlBe, MineClusterControlSupport.readChannel(pd));
            pd.putDouble("Trigger", trigger);
            be.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);

            if (trigger <= 0.0D) return false;

            fireMineCluster(level, pos, state, random);
            return true;
        }


        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) { return defaultBlockState().setValue(FACE, faceForDirection(ctx.getClickedFace())).setValue(FACING, ctx.getHorizontalDirection().getOpposite()); }
        @Override public BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
        @Override public BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, FACE); }
        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
        @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
        @Override public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, Direction direction) { return true; }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ClusterOfMinesBlockEntity(pos, state); }
        @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
            super.onPlace(state, level, pos, oldState, movedByPiston);
            if (!level.isClientSide) level.scheduleTick(pos, this, 1);
        }
        @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
            super.neighborChanged(state, level, pos, block, fromPos, moving);
            if (!level.isClientSide) level.scheduleTick(pos, this, 1);
        }

        @Override
        public void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            boolean fired = tryFireFromControlTrigger(level, pos, state, random);
            if (!fired && level.hasNeighborSignal(pos)) {
                fireMineCluster(level, pos, state, random);
                fired = true;
            }

            if (!fired && level.getBlockState(pos).getBlock() == this) {
                level.scheduleTick(pos, this, 1);
            }
        }
    }

    public static class ClusterOfMinesBlockEntity extends BlockEntity {
        public ClusterOfMinesBlockEntity(BlockPos pos, BlockState state) {
            super(CLUSTER_OF_MINES_BE.get(), pos, state);
        }

        @Override
        public void load(CompoundTag tag) {
            super.load(tag);
        }

        @Override
        protected void saveAdditional(CompoundTag tag) {
            super.saveAdditional(tag);
        }

        @Override
        public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public CompoundTag getUpdateTag() {
            return this.saveWithoutMetadata();
        }
    }

    @Mod.EventBusSubscriber(modid = grenadeMod.MODID)
    public static class ClusterOfMinesLinkHandler {
        private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
        private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");

        private static boolean isLinkerTool(ItemStack stack) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            return id != null && (id.equals(LINKER_ID) || id.equals(MULTI_LINKER_ID));
        }


        @SubscribeEvent
        public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
            Level level = event.getLevel();
            if (level.isClientSide) return;

            Player player = event.getEntity();
            ItemStack held = player.getItemInHand(event.getHand());
            if (!isLinkerTool(held)) return;
            if (level.getBlockState(event.getPos()).getBlock() != CLUSTER_OF_MINES_BLOCK.get()) return;

            CompoundTag heldTag = held.getTag();
            if (heldTag == null || !heldTag.contains("SelectedX") || !heldTag.contains("SelectedY") || !heldTag.contains("SelectedZ")) return;

            BlockEntity be = level.getBlockEntity(event.getPos());
            if (!(be instanceof ClusterOfMinesBlockEntity)) return;

            BlockPos controlPos = BlockPos.containing(
                    heldTag.getDouble("SelectedX"),
                    heldTag.getDouble("SelectedY"),
                    heldTag.getDouble("SelectedZ")
            );

            CompoundTag pd = be.getPersistentData();
            boolean alreadyLinked = pd.contains("ControlPos") && BlockPos.of(pd.getLong("ControlPos")).equals(controlPos);

            pd.putDouble("ControlX", controlPos.getX());
            pd.putDouble("ControlY", controlPos.getY());
            pd.putDouble("ControlZ", controlPos.getZ());
            pd.putLong("ControlPos", controlPos.asLong());
            pd.putLong("WeaponControlPos", controlPos.asLong());
            if (!pd.contains("Channel")) pd.putDouble("Channel", 0);
            be.setChanged();

            if (level instanceof ServerLevel sl) {
                int channel = MineClusterControlSupport.clampChannel((int) Math.floor(MineClusterControlSupport.readChannel(pd)));
                WeaponHudLinkSavedData.get(sl).linkWeapon(controlPos, channel, event.getPos());
                sl.scheduleTick(event.getPos(), level.getBlockState(event.getPos()).getBlock(), 1);
            }

            BlockState state = level.getBlockState(event.getPos());
            level.sendBlockUpdated(event.getPos(), state, state, 3);

            if (!alreadyLinked) {
                player.displayClientMessage(Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD), true);
            }

            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
