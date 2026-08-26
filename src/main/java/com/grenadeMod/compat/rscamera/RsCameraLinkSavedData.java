package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** Mapping of vehicle control node -> linked RS camera block positions. */
public class RsCameraLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "WariumTacticsRsCameraLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_CONTROL = "Control";
    private static final String TAG_CAMERAS = "Cameras";

    private final Map<BlockPos, Set<BlockPos>> links = new HashMap<>();
    /** Reverse lookup: camera -> control node. Rebuilt on load and maintained on link/unlink. */
    private final Map<BlockPos, BlockPos> cameraToControl = new HashMap<>();

    public static RsCameraLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(RsCameraLinkSavedData::load, RsCameraLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getLinkedCameras(BlockPos controlPos) {
        return links.getOrDefault(controlPos, Collections.emptySet());
    }

    /** Returns the first linked camera if any (useful for simple single-camera setups). */
    public BlockPos getFirstLinkedCamera(BlockPos controlPos) {
        Set<BlockPos> s = links.get(controlPos);
        if (s == null || s.isEmpty()) return null;
        return s.iterator().next();
    }

    public Map<BlockPos, Set<BlockPos>> getLinksView() {
        return Collections.unmodifiableMap(links);
    }

    /** Returns the control node linked to this camera, or null if not linked. */
    public BlockPos getLinkedControlForCamera(BlockPos cameraPos) {
        return cameraToControl.get(cameraPos);
    }

    public void linkCamera(BlockPos controlPos, BlockPos cameraPos) {
        links.computeIfAbsent(controlPos, p -> new HashSet<>()).add(cameraPos);
        cameraToControl.put(cameraPos, controlPos);
        setDirty();
    }

    public void unlinkCamera(BlockPos controlPos, BlockPos cameraPos) {
        Set<BlockPos> set = links.get(controlPos);
        if (set == null) return;
        set.remove(cameraPos);
        cameraToControl.remove(cameraPos);
        if (set.isEmpty()) links.remove(controlPos);
        setDirty();
    }

    public void remapPositions(Set<BlockPos> moved, BlockPos delta) {
        if (moved == null || moved.isEmpty() || delta == null) return;
        Map<BlockPos, Set<BlockPos>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : links.entrySet()) {
            BlockPos control = remap(entry.getKey(), moved, delta);
            Set<BlockPos> cameras = remapped.computeIfAbsent(control, ignored -> new HashSet<>());
            for (BlockPos camera : entry.getValue()) {
                cameras.add(remap(camera, moved, delta));
            }
        }
        links.clear();
        links.putAll(remapped);
        rebuildReverseLookup();
        setDirty();
    }

    private void rebuildReverseLookup() {
        cameraToControl.clear();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : links.entrySet()) {
            for (BlockPos camera : entry.getValue()) {
                cameraToControl.put(camera, entry.getKey());
            }
        }
    }

    private static BlockPos remap(BlockPos pos, Set<BlockPos> moved, BlockPos delta) {
        return moved.contains(pos) ? pos.offset(delta) : pos;
    }

    public static RsCameraLinkSavedData load(CompoundTag tag) {
        RsCameraLinkSavedData data = new RsCameraLinkSavedData();
        if (!tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) return data;

        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos controlPos = BlockPos.of(entry.getLong(TAG_CONTROL));

            ListTag camsTag = entry.getList(TAG_CAMERAS, Tag.TAG_COMPOUND);
            if (camsTag.isEmpty()) continue;

            Set<BlockPos> cams = new HashSet<>();
            for (int j = 0; j < camsTag.size(); j++) {
                BlockPos camPos = BlockPos.of(camsTag.getCompound(j).getLong("P"));
                cams.add(camPos);
                data.cameraToControl.put(camPos, controlPos);
            }

            if (!cams.isEmpty()) {
                data.links.put(controlPos, cams);
            }
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();

        for (Map.Entry<BlockPos, Set<BlockPos>> e : links.entrySet()) {
            if (e.getValue().isEmpty()) continue;

            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_CONTROL, e.getKey().asLong());

            ListTag cams = new ListTag();
            for (BlockPos p : e.getValue()) {
                CompoundTag pt = new CompoundTag();
                pt.putLong("P", p.asLong());
                cams.add(pt);
            }

            entry.put(TAG_CAMERAS, cams);
            entries.add(entry);
        }

        tag.put(TAG_ENTRIES, entries);
        return tag;
    }
}
