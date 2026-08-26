package com.grenadeMod.compat.weapon;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Tactics-owned drum storage. Warium reads drum ammunition from ForgeData, so
 * this remains data-compatible without using Warium's block-entity type on an
 * invalid block.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AutocannonDrumSlabBlockEntity extends BlockEntity {
    public AutocannonDrumSlabBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.AUTOCANNON_DRUM_SLAB_BE.get(), pos, state);
    }

    /**
     * Early prototype builds saved slab drums as Warium's native drum entity.
     * Replace those invalid entities in-place while preserving their ForgeData.
     */
    @SubscribeEvent
    public static void migrateLegacyBlockEntities(ChunkEvent.Load event) {
        if (!(event.getChunk() instanceof LevelChunk chunk) || event.getLevel().isClientSide()) {
            return;
        }

        List<BlockPos> legacyDrums = new ArrayList<>();
        for (var entry : chunk.getBlockEntities().entrySet()) {
            if (entry.getValue() instanceof AutocannonDrumSlabBlockEntity) {
                continue;
            }
            if (chunk.getBlockState(entry.getKey()).getBlock() == ModBlocks.AUTOCANNON_DRUM_SLAB.get()) {
                legacyDrums.add(entry.getKey().immutable());
            }
        }

        for (BlockPos pos : legacyDrums) {
            BlockEntity legacy = chunk.getBlockEntity(pos);
            if (legacy == null) {
                continue;
            }
            CompoundTag forgeData = legacy.getPersistentData().copy();
            legacy.setRemoved();
            chunk.removeBlockEntity(pos);

            AutocannonDrumSlabBlockEntity replacement =
                    new AutocannonDrumSlabBlockEntity(pos, chunk.getBlockState(pos));
            replacement.getPersistentData().merge(forgeData);
            chunk.setBlockEntity(replacement);
            replacement.setChanged();
        }
    }
}
