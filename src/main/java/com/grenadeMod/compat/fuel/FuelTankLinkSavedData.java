package com.grenadeMod.compat.fuel;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * Stores a mapping from a "control node" position to the set of linked fuel tank positions.
 * This avoids doing expensive world scans every tick.
 */
public class FuelTankLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "FuelTankLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_CONTROL = "Control";
    private static final String TAG_TANKS = "Tanks";

    private final Map<BlockPos, Set<BlockPos>> links = new HashMap<>();

    public static FuelTankLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FuelTankLinkSavedData::load, FuelTankLinkSavedData::new, TAG_ROOT);
    }

    public Map<BlockPos, Set<BlockPos>> getLinksView() {
        return Collections.unmodifiableMap(links);
    }

    public Set<BlockPos> getLinkedTanks(BlockPos controlPos) {
        return links.getOrDefault(controlPos, Collections.emptySet());
    }

    public void linkTank(BlockPos controlPos, BlockPos tankPos) {
        links.computeIfAbsent(controlPos, p -> new HashSet<>()).add(tankPos);
        setDirty();
    }

    public void unlinkTank(BlockPos controlPos, BlockPos tankPos) {
        Set<BlockPos> set = links.get(controlPos);
        if (set == null) return;
        if (set.remove(tankPos)) {
            if (set.isEmpty()) links.remove(controlPos);
            setDirty();
        }
    }

    public void remapPositions(Set<BlockPos> moved, BlockPos delta) {
        if (moved == null || moved.isEmpty() || delta == null) return;
        Map<BlockPos, Set<BlockPos>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : links.entrySet()) {
            BlockPos control = remap(entry.getKey(), moved, delta);
            Set<BlockPos> tanks = remapped.computeIfAbsent(control, ignored -> new HashSet<>());
            for (BlockPos tank : entry.getValue()) {
                tanks.add(remap(tank, moved, delta));
            }
        }
        links.clear();
        links.putAll(remapped);
        setDirty();
    }

    private static BlockPos remap(BlockPos pos, Set<BlockPos> moved, BlockPos delta) {
        return moved.contains(pos) ? pos.offset(delta) : pos;
    }


    /**
     * Prune only the link set for a specific control node.
     *
     * IMPORTANT: we only consider positions "invalid" if their chunk is currently loaded AND
     * the block entity is missing. This avoids forcing chunk loads (which can cause server lag)
     * and avoids deleting links just because a chunk is temporarily unloaded.
     */
    public void pruneInvalidFor(ServerLevel level, BlockPos controlPos) {
        Set<BlockPos> tanks = links.get(controlPos);
        if (tanks == null || tanks.isEmpty()) return;

        boolean changed = tanks.removeIf(p -> level.hasChunkAt(p) && level.getBlockEntity(p) == null);
        if (tanks.isEmpty()) {
            links.remove(controlPos);
            changed = true;
        }
        if (changed) setDirty();
    }

    public void pruneInvalid(ServerLevel level) {
        // Remove any tank positions that are no longer loaded / no longer exist.
        Iterator<Map.Entry<BlockPos, Set<BlockPos>>> it = links.entrySet().iterator();
        boolean dirty = false;

        while (it.hasNext()) {
            Map.Entry<BlockPos, Set<BlockPos>> e = it.next();
            Set<BlockPos> tanks = e.getValue();
            tanks.removeIf(p -> level.hasChunkAt(p) && level.getBlockEntity(p) == null);
            if (tanks.isEmpty()) {
                it.remove();
                dirty = true;
            }
        }

        if (dirty) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();

        for (Map.Entry<BlockPos, Set<BlockPos>> e : links.entrySet()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_CONTROL, e.getKey().asLong());

            ListTag tanks = new ListTag();
            for (BlockPos tankPos : e.getValue()) {
                CompoundTag t = new CompoundTag();
                t.putLong("P", tankPos.asLong());
                tanks.add(t);
            }
            entry.put(TAG_TANKS, tanks);

            entries.add(entry);
        }

        tag.put(TAG_ENTRIES, entries);
        return tag;
    }

    public static FuelTankLinkSavedData load(CompoundTag tag) {
        FuelTankLinkSavedData data = new FuelTankLinkSavedData();

        if (!tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) return data;
        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);

        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos controlPos = BlockPos.of(entry.getLong(TAG_CONTROL));

            Set<BlockPos> tanks = new HashSet<>();
            ListTag tanksTag = entry.getList(TAG_TANKS, Tag.TAG_COMPOUND);
            for (int j = 0; j < tanksTag.size(); j++) {
                CompoundTag t = tanksTag.getCompound(j);
                tanks.add(BlockPos.of(t.getLong("P")));
            }

            if (!tanks.isEmpty()) {
                data.links.put(controlPos, tanks);
            }
        }

        return data;
    }
}
