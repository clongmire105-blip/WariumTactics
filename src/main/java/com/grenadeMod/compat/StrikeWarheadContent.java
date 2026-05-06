package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.item.context.BlockPlaceContext;

import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class StrikeWarheadContent {

    // ---------------------------
    // Registries
    // ---------------------------
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    // Block ID: wariumtactics:ordinance_heavy_strike_warhead_block
    public static final RegistryObject<Block> ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK =
            BLOCKS.register("ordinance_heavy_strike_warhead_block", StrikeWarheadBlock::new);

    // Item ID: wariumtactics:ordinance_heavy_strike_warhead
    public static final RegistryObject<Item> ORDINANCE_HEAVY_STRIKE_WARHEAD_ITEM =
            ITEMS.register("ordinance_heavy_strike_warhead",
                    () -> new BlockItem(ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get(), new Item.Properties()) {
                        @Override
                        public String getDescriptionId() {
                            // Force your custom item name
                            return "item." + grenadeMod.MODID + ".ordinance_heavy_strike_warhead";
                        }
                    });

    @SubscribeEvent
    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SEARCH) {
            event.accept(ORDINANCE_HEAVY_STRIKE_WARHEAD_ITEM.get());
        }
    }

    // ---------------------------
    // Block class
    // ---------------------------
    /**
     * Match Warium ordinance heads: placeable on floor/ceiling/walls, with a horizontal facing.
     * This uses the same state keys Warium uses (face + facing), so blockstate json can mirror theirs.
     */
    public static class StrikeWarheadBlock extends Block {

        // Match Warium's state keys exactly (face + horizontal facing).
        public static final EnumProperty<AttachFace> FACE = BlockStateProperties.ATTACH_FACE;
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

        // Smaller hitbox/outline like other ordinance heads (values are 0..16)
        private static final VoxelShape SHAPE = Block.box(
                3.0, 0.0, 3.0,   // minX, minY, minZ
                13.0, 12.0, 13.0 // maxX, maxY, maxZ
        );

        public StrikeWarheadBlock() {
            super(BlockBehaviour.Properties.of()
                    .strength(1.0f, 5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .requiresCorrectToolForDrops());

            // Default: sitting on the floor, pointing north (same convention as other ordinance heads).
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
            // Mirrors Warium's ordinance heads: face is derived from the clicked face, and facing is player's yaw.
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
            // Intentionally inert as a *munition head block*.
            // Detonation is handled when the launched projectile impacts (see HeavyStrikeWarheadImpactHandler).
            super.wasExploded(level, pos, explosion);
        }
    }
}
