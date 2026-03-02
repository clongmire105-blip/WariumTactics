package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.fml.ModList;

/**
 * Heavy mine that detonates when a Valkyrien Skies ship is near it.
 *
 * Dedicated-server safe: detection uses reflection and does not rely on client-only VS codepaths.
 */
public class HeavyMineBlock extends Block {

    public static final net.minecraft.world.level.block.state.properties.IntegerProperty DELAY =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("delay", 0, 9);

    // Hitbox: low, squat mine in the middle of the block
    private static final VoxelShape SHAPE = Block.box(
            2.0D, 0.0D, 2.0D,
            14.0D, 6.0D, 14.0D
    );

    /**
     * Explosion strength equivalent to your "heavy ordnance bomb" from Warium.
     */
    private static final float HEAVY_ORDNANCE_POWER = 12.0F;

    /**
     * Ship detection volume.
     *
     * The user request: "detect if a VS vehicle is in a one block radius of it".
     * We interpret that as 1-block horizontal radius around the mine.
     *
     * VS ships are usually above ground; verticalRadius covers that.
     */
    private static final double SHIP_DETECT_HORIZONTAL_RADIUS = 1.0D;
    private static final double SHIP_DETECT_VERTICAL_RADIUS = 8.0D;

    /**
     * Polling interval (ticks).
     * Keep this modest so detection is responsive on servers.
     */
    private static final int POLL_TICKS = 3;

    public HeavyMineBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(3.0F, 1200.0F)
                .sound(SoundType.METAL)
                .noOcclusion()
                .requiresCorrectToolForDrops()
        );
        this.registerDefaultState(this.stateDefinition.any().setValue(DELAY, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DELAY);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    // ------- VS ship detection loop -------

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);

        if (!level.isClientSide) {
            level.scheduleTick(pos, this, POLL_TICKS);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide && state.getValue(DELAY) == 0) {
            level.scheduleTick(pos, this, POLL_TICKS);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int currentDelay = state.getValue(DELAY);

        if (currentDelay == 1) {
            explodeAsHeavyOrdnance(level, pos);
            return;
        }

        if (currentDelay > 1) {
            level.setBlock(pos, state.setValue(DELAY, currentDelay - 1), 3);
            level.scheduleTick(pos, this, POLL_TICKS);
            return;
        }

        // Only call into VS integration if Valkyrien Skies is actually loaded.
        boolean shipNearby = false;
        if (ModList.get().isLoaded("valkyrienskies")) {
            shipNearby = ValkyrienSkiesHelper.isAnyShipWithin(
                    level,
                    pos,
                    SHIP_DETECT_HORIZONTAL_RADIUS,
                    SHIP_DETECT_VERTICAL_RADIUS
            );
        }

        if (shipNearby) {
            // Prime for ~2 seconds. DELAY counts down every POLL_TICKS.
            // With POLL_TICKS=3, DELAY=14 would be 42 ticks. But property max is 9.
            // We keep the original 9 and shorten poll interval to keep ~2s.
            level.setBlock(pos, state.setValue(DELAY, 9), 3);
            level.scheduleTick(pos, this, POLL_TICKS);
        } else {
            level.scheduleTick(pos, this, POLL_TICKS);
        }
    }

    // ------- Explosion logic -------

    private static void explodeAsHeavyOrdnance(ServerLevel level, BlockPos pos) {
        if (level.isClientSide) return;

        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.25D;
        double z = pos.getZ() + 0.5D;

        SoundEvent explosionLarge = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("warium", "explosionlarge"));
        SoundEvent explosionLargeFar = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("warium", "explosionlargefar"));

        if (explosionLarge != null) {
            level.playSound(null, x, y, z, explosionLarge, SoundSource.BLOCKS, 4.0F, 1.0F);
        }
        if (explosionLargeFar != null) {
            level.playSound(null, x, y, z, explosionLargeFar, SoundSource.BLOCKS, 10.0F, 1.0F);
        }

        level.removeBlock(pos, false);

        level.explode(
                null,
                x, y, z,
                HEAVY_ORDNANCE_POWER,
                WariumHelper.getBlockBusterInteraction()
        );
    }

    // ------- Registration -------

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    public static final RegistryObject<Block> HEAVY_LAND_MINE =
            BLOCKS.register("heavy_land_mine", HeavyMineBlock::new);

    public static final RegistryObject<Item> HEAVY_LAND_MINE_ITEM =
            ITEMS.register("heavy_land_mine",
                    () -> new BlockItem(HEAVY_LAND_MINE.get(), new Item.Properties()));
}
