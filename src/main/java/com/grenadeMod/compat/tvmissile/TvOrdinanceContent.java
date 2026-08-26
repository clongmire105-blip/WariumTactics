package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class TvOrdinanceContent {
    private TvOrdinanceContent() {}

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    public static final RegistryObject<Block> TV_ORDINANCE_NOSE_WARHEAD_BLOCK =
            BLOCKS.register("tv_ordinance_nose_warhead_block", TvOrdinanceNoseWarheadBlock::new);

    public static final RegistryObject<Item> TV_ORDINANCE_NOSE_WARHEAD =
            ITEMS.register("tv_ordinance_nose_warhead",
                    () -> new BlockItem(TV_ORDINANCE_NOSE_WARHEAD_BLOCK.get(), new Item.Properties()) {
                        @Override
                        public String getDescriptionId() {
                            return "item." + grenadeMod.MODID + ".tv_ordinance_nose_warhead";
                        }
                    });

    @SubscribeEvent
    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        // Hidden from creative/search tabs. Content remains registered for existing worlds and command access.
    }

    public static class TvOrdinanceNoseWarheadBlock extends Block {
        public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

        private static final VoxelShape SHAPE = Block.box(3.0D, 0.0D, 3.0D, 13.0D, 12.0D, 13.0D);

        public TvOrdinanceNoseWarheadBlock() {
            super(BlockBehaviour.Properties.of()
                    .strength(1.0F, 5.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .requiresCorrectToolForDrops());
            this.registerDefaultState(this.stateDefinition.any()
                    .setValue(FACE, AttachFace.FLOOR)
                    .setValue(FACING, Direction.NORTH));
        }

        private static AttachFace faceForDirection(Direction dir) {
            if (dir == Direction.DOWN) return AttachFace.CEILING;
            if (dir == Direction.UP) return AttachFace.FLOOR;
            return AttachFace.WALL;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            return this.defaultBlockState()
                    .setValue(FACE, faceForDirection(ctx.getClickedFace()))
                    .setValue(FACING, ctx.getHorizontalDirection().getOpposite());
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
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACE, FACING);
        }

        @Override
        public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }

        @Override
        public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return SHAPE;
        }

        @Override
        public void wasExploded(Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
            super.wasExploded(level, pos, explosion);
        }
    }
}
