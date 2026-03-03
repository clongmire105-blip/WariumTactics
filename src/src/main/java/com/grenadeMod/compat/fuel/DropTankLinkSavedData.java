package com.grenadeMod.compat.fuel;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * SavedData mapping from a crusty_chunks:fuel_tank_input position -> set of linked Drop Fuel Tank positions.
 *
 * We keep this separate from FuelTankLinkSavedData (which maps control node -> set of internal tanks)
 * so we can aggregate "EXTERNAL" fuel quickly without doing world scans every tick.
 */
public class DropTankLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "WariumTacticsDropTankLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_INPUT = "Input";
    private static final String TAG_TANKS = "Tanks";

    private final Map<BlockPos, Set<BlockPos>> links = new HashMap<>();

    public static DropTankLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DropTankLinkSavedData::load, DropTankLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getLinkedDropTanks(BlockPos inputPos) {
        return links.getOrDefault(inputPos, Collections.emptySet());
    }

    public void link(BlockPos inputPos, BlockPos dropTankPos) {
        links.computeIfAbsent(inputPos, p -> new HashSet<>()).add(dropTankPos);
        setDirty();
    }

    public void unlink(BlockPos inputPos, BlockPos dropTankPos) {
        Set<BlockPos> set = links.get(inputPos);
        if (set == null) return;
        if (set.remove(dropTankPos)) {
            if (set.isEmpty()) links.remove(inputPos);
            setDirty();
        }
    }

    public void pruneInvalid(ServerLevel level) {
        boolean dirty = false;
        Iterator<Map.Entry<BlockPos, Set<BlockPos>>> it = links.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Set<BlockPos>> e = it.next();
            Set<BlockPos> tanks = e.getValue();
            tanks.removeIf(p -> level.getBlockEntity(p) == null);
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
            entry.putLong(TAG_INPUT, e.getKey().asLong());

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

    public static DropTankLinkSavedData load(CompoundTag tag) {
        DropTankLinkSavedData data = new DropTankLinkSavedData();

        if (!tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) return data;
        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);

        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos inputPos = BlockPos.of(entry.getLong(TAG_INPUT));

            Set<BlockPos> tanks = new HashSet<>();
            ListTag tanksTag = entry.getList(TAG_TANKS, Tag.TAG_COMPOUND);
            for (int j = 0; j < tanksTag.size(); j++) {
                CompoundTag t = tanksTag.getCompound(j);
                tanks.add(BlockPos.of(t.getLong("P")));
            }

            if (!tanks.isEmpty()) {
                data.links.put(inputPos, tanks);
            }
        }

        return data;
    }
}
