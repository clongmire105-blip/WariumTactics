package com.grenadeMod.compat.rscamera;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Best-effort identity mapping from a BlockEntity's persistent CompoundTag to its owning BlockEntity.
 *
 * We use this only for guarding camera-aim-linked weapons from other systems briefly overwriting
 * Pitch/X/Z during the same tick.
 */
public final class RsCameraPersistentDataOwners {

    private static final Map<CompoundTag, BlockEntity> OWNERS = Collections.synchronizedMap(new IdentityHashMap<>());

    private RsCameraPersistentDataOwners() {}

    public static void record(BlockEntity be, CompoundTag tag) {
        if (be == null || tag == null) return;
        OWNERS.put(tag, be);
    }

    public static BlockEntity getOwner(CompoundTag tag) {
        if (tag == null) return null;
        return OWNERS.get(tag);
    }
}
