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

/**
 * Heavy mine that detonates when:
 *  - a Valkyrien Skies ship passes above it.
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
     * Set this to match whatever value you use there.
     * (Vanilla TNT is 4.0F for reference.)
     */
    private static final float HEAVY_ORDNANCE_POWER = 12.0F;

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

    // ------- Shape / visuals -------

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    // ------- VS ship detection loop -------

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);

        if (!level.isClientSide) {
            // Start a polling loop: check for ships every 5 ticks
            level.scheduleTick(pos, this, 5);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide && state.getValue(DELAY) == 0) {
            level.scheduleTick(pos, this, 5);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int currentDelay = state.getValue(DELAY);

        if (currentDelay == 1) {
            // BOOM!
            System.out.println("[DEBUG_LOG] HeavyMineBlock timer finished. Detonating at " + pos);
            explodeAsHeavyOrdnance(level, pos);
            return;
        }

        if (currentDelay > 1) {
            // Counting down...
            level.setBlock(pos, state.setValue(DELAY, currentDelay - 1), 3);
            level.scheduleTick(pos, this, 5);
            return;
        }

        // Only trigger from VS ships nearby
        boolean shipAtPos = ValkyrienSkiesHelper.isAnyShipAtPos(level, pos);
        boolean shipAbove1 = ValkyrienSkiesHelper.isAnyShipAtPos(level, pos.above());
        boolean shipAbove2 = ValkyrienSkiesHelper.isAnyShipAtPos(level, pos.above(2));
        boolean shipAbove3 = ValkyrienSkiesHelper.isAnyShipAtPos(level, pos.above(3));
        
        if (shipAtPos || shipAbove1 || shipAbove2 || shipAbove3) {
            System.out.println("[DEBUG_LOG] Ship detected! Priming for 2 seconds (40 ticks)...");
            // Set delay to 9. Next tick in 5 ticks will make it 8, etc. 
            // 8 steps * 5 ticks = 40 ticks.
            level.setBlock(pos, state.setValue(DELAY, 9), 3);
            level.scheduleTick(pos, this, 5);
        } else {
            // Keep polling every 5 ticks for performance
            level.scheduleTick(pos, this, 5);
        }
    }

    // ------- Explosion logic -------

    private static void explodeAsHeavyOrdnance(ServerLevel level, BlockPos pos) {
        if (level.isClientSide) return;

        double x = pos.getX() + 0.5D;
        double y = pos.getY() + 0.25D;
        double z = pos.getZ() + 0.5D;

        // Play explosion sounds
        // explosionlarge.ogg for nearby
        // explosionlargefar.ogg for far away
        
        // Use ForgeRegistries to get existing sounds from the 'warium' namespace
        SoundEvent explosionLarge = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("warium", "explosionlarge"));
        SoundEvent explosionLargeFar = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("warium", "explosionlargefar"));

        // Play sounds on the server so they are synced to clients
        if (explosionLarge != null) {
            level.playSound(null, x, y, z, explosionLarge, SoundSource.BLOCKS, 4.0F, 1.0F);
        } else {
            // Fallback check: maybe it's under crusty_chunks?
            SoundEvent fallbackNear = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "explosion"));
            if (fallbackNear != null) {
                level.playSound(null, x, y, z, fallbackNear, SoundSource.BLOCKS, 4.0F, 1.0F);
            } else {
                System.out.println("[DEBUG_LOG] Could not find sound warium:explosionlarge or crusty_chunks:explosion");
            }
        }

        if (explosionLargeFar != null) {
            level.playSound(null, x, y, z, explosionLargeFar, SoundSource.BLOCKS, 10.0F, 1.0F);
        } else {
            // Fallback check: maybe it's under crusty_chunks?
            SoundEvent fallbackFar = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "farblast"));
            if (fallbackFar != null) {
                level.playSound(null, x, y, z, fallbackFar, SoundSource.BLOCKS, 10.0F, 1.0F);
            } else {
                System.out.println("[DEBUG_LOG] Could not find sound warium:explosionlargefar or crusty_chunks:farblast");
            }
        }

        // Remove the mine block before/after the explosion
        level.removeBlock(pos, false);

        // Strong explosion, using the Warium "Block Buster" explosion type
        level.explode(
                null,           // no specific entity source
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
