package com.grenadeMod.compat.fuel;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.nbt.LongTag;

import java.util.*;

/**
 * SavedData mapping from a vehicle control node position -> set of linked Drop Fuel Tank positions.
 *
 * This mirrors WariumVS "linker" patterns: player uses valkyrien_warium:linker on the control node first,
 * then on the Drop Fuel Tank. We store that association so the HUD can show EXTERNAL fuel without scanning.
 */
public class DropFuelTankHudLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "WariumTacticsDropFuelHudLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_CONTROL = "Control";
    private static final String TAG_TANKS = "Tanks";

    private final Map<BlockPos, Set<BlockPos>> links = new HashMap<>();

    public static DropFuelTankHudLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DropFuelTankHudLinkSavedData::load, DropFuelTankHudLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getLinkedDropTanks(BlockPos controlPos) {
        return links.getOrDefault(controlPos, Collections.emptySet());
    }

    public void link(BlockPos controlPos, BlockPos dropTankPos) {
        links.computeIfAbsent(controlPos, p -> new HashSet<>()).add(dropTankPos);
        setDirty();
    }

    public void unlink(BlockPos controlPos, BlockPos dropTankPos) {
        Set<BlockPos> set = links.get(controlPos);
        if (set == null) return;
        if (set.remove(dropTankPos)) {
            if (set.isEmpty()) links.remove(controlPos);
            setDirty();
        }
    }


    /**
     * Prune only the link set for a specific control node.
     *
     * IMPORTANT: only prune when chunks are loaded to avoid forced chunk loads and to avoid
     * deleting links just because something is temporarily unloaded.
     */
    public void pruneInvalidFor(ServerLevel level, BlockPos controlPos) {
        Set<BlockPos> tanks = links.get(controlPos);
        if (tanks == null) return;

        boolean changed = false;

        if (level.hasChunkAt(controlPos) && level.getBlockState(controlPos).isAir()) {
            links.remove(controlPos);
            setDirty();
            return;
        }

        changed = tanks.removeIf(p -> level.hasChunkAt(p) && level.getBlockState(p).isAir());

        if (tanks.isEmpty()) {
            links.remove(controlPos);
            changed = true;
        }

        if (changed) setDirty();
    }

    public void pruneInvalid(ServerLevel level) {
        boolean dirty = false;
        Iterator<Map.Entry<BlockPos, Set<BlockPos>>> it = links.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Set<BlockPos>> e = it.next();
            BlockPos controlPos = e.getKey();
            // Control node might be removed; keep a soft prune (only prune if chunk loaded and block is air)
            if (level.hasChunkAt(controlPos) && level.getBlockState(controlPos).isAir()) {
                it.remove();
                dirty = true;
                continue;
            }

            Set<BlockPos> tanks = e.getValue();
            tanks.removeIf(p -> level.hasChunkAt(p) && level.getBlockState(p).isAir());
            if (tanks.isEmpty()) {
                it.remove();
                dirty = true;
            }
        }
        if (dirty) setDirty();
    }

    public static DropFuelTankHudLinkSavedData load(CompoundTag tag) {
        DropFuelTankHudLinkSavedData data = new DropFuelTankHudLinkSavedData();
        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag e = entries.getCompound(i);
            BlockPos control = BlockPos.of(e.getLong(TAG_CONTROL));
            ListTag tanks = e.getList(TAG_TANKS, Tag.TAG_LONG);
            Set<BlockPos> set = new HashSet<>();
            for (int j = 0; j < tanks.size(); j++) {
                set.add(BlockPos.of(((LongTag) tanks.get(j)).getAsLong()));

            }
            if (!set.isEmpty()) data.links.put(control, set);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();
        for (Map.Entry<BlockPos, Set<BlockPos>> e : links.entrySet()) {
            CompoundTag ct = new CompoundTag();
            ct.putLong(TAG_CONTROL, e.getKey().asLong());
            ListTag tanks = new ListTag();
            for (BlockPos p : e.getValue()) {
                tanks.add(net.minecraft.nbt.LongTag.valueOf(p.asLong()));
            }
            ct.put(TAG_TANKS, tanks);
            entries.add(ct);
        }
        tag.put(TAG_ENTRIES, entries);
        return tag;
    }
}
