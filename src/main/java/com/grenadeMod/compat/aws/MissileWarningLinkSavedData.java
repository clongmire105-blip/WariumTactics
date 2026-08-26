package com.grenadeMod.compat.aws;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Vehicle control node -> linked Valkyrien Warium advanced warning system blocks.
 * This is HUD/link metadata only; the WariumVS warning block keeps doing its own missile detection.
 */
public class MissileWarningLinkSavedData extends SavedData {
    private static final String TAG_ROOT = "WariumTacticsMissileWarningLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_CONTROL = "Control";
    private static final String TAG_WARNINGS = "Warnings";

    private final Map<BlockPos, Set<BlockPos>> links = new HashMap<>();

    public static MissileWarningLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(MissileWarningLinkSavedData::load, MissileWarningLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getLinkedWarnings(BlockPos controlPos) {
        return links.getOrDefault(controlPos, Collections.emptySet());
    }

    public void link(BlockPos controlPos, BlockPos warningPos) {
        links.computeIfAbsent(controlPos, p -> new HashSet<>()).add(warningPos.immutable());
        setDirty();
    }

    public void unlink(BlockPos controlPos, BlockPos warningPos) {
        Set<BlockPos> warnings = links.get(controlPos);
        if (warnings == null) return;
        if (warnings.remove(warningPos)) {
            if (warnings.isEmpty()) links.remove(controlPos);
            setDirty();
        }
    }

    public void remapPositions(Set<BlockPos> moved, BlockPos delta) {
        if (moved == null || moved.isEmpty() || delta == null) return;
        Map<BlockPos, Set<BlockPos>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : links.entrySet()) {
            BlockPos control = remap(entry.getKey(), moved, delta);
            Set<BlockPos> warnings = remapped.computeIfAbsent(control, ignored -> new HashSet<>());
            for (BlockPos warning : entry.getValue()) {
                warnings.add(remap(warning, moved, delta));
            }
        }
        links.clear();
        links.putAll(remapped);
        setDirty();
    }

    private static BlockPos remap(BlockPos pos, Set<BlockPos> moved, BlockPos delta) {
        return moved.contains(pos) ? pos.offset(delta) : pos;
    }

    public void pruneInvalidFor(ServerLevel level, BlockPos controlPos) {
        Set<BlockPos> warnings = links.get(controlPos);
        if (warnings == null) return;

        boolean changed = false;
        if (level.hasChunkAt(controlPos) && level.getBlockState(controlPos).isAir()) {
            links.remove(controlPos);
            setDirty();
            return;
        }

        changed = warnings.removeIf(p -> level.hasChunkAt(p) && level.getBlockState(p).isAir());
        if (warnings.isEmpty()) {
            links.remove(controlPos);
            changed = true;
        }

        if (changed) setDirty();
    }

    public static MissileWarningLinkSavedData load(CompoundTag tag) {
        MissileWarningLinkSavedData data = new MissileWarningLinkSavedData();
        if (!tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) return data;

        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos control = BlockPos.of(entry.getLong(TAG_CONTROL));
            ListTag warningTags = entry.getList(TAG_WARNINGS, Tag.TAG_LONG);
            Set<BlockPos> warnings = new HashSet<>();
            for (int j = 0; j < warningTags.size(); j++) {
                warnings.add(BlockPos.of(((LongTag) warningTags.get(j)).getAsLong()));
            }
            if (!warnings.isEmpty()) data.links.put(control, warnings);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : links.entrySet()) {
            if (entry.getValue().isEmpty()) continue;
            CompoundTag out = new CompoundTag();
            out.putLong(TAG_CONTROL, entry.getKey().asLong());
            ListTag warnings = new ListTag();
            for (BlockPos pos : entry.getValue()) {
                warnings.add(LongTag.valueOf(pos.asLong()));
            }
            out.put(TAG_WARNINGS, warnings);
            entries.add(out);
        }
        tag.put(TAG_ENTRIES, entries);
        return tag;
    }
}
