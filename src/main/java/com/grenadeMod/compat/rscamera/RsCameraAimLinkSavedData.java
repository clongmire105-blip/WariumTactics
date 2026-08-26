package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * SavedData mapping of:
 *  - RS Camera block -> set of weapon block positions that should take aim from that camera.
 *
 * NOTE: positions are stored in the level's block coordinate system (VS shipyard coords for ship blocks).
 */
public class RsCameraAimLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "WariumTacticsRsCameraAimLinks";
    private static final String TAG_CAMERAS = "Cameras";
    private static final String TAG_CAM_POS = "Cam";
    private static final String TAG_WEAPONS = "Weapons";

    // cameraPos -> weapons
    private final Map<BlockPos, Set<BlockPos>> camToWeapons = new HashMap<>();
    // weaponPos -> cameraPos
    private final Map<BlockPos, BlockPos> weaponToCam = new HashMap<>();

    public static RsCameraAimLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(RsCameraAimLinkSavedData::load, RsCameraAimLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getWeaponsForCamera(BlockPos cameraPos) {
        if (cameraPos == null) return Collections.emptySet();
        Set<BlockPos> s = camToWeapons.get(cameraPos);
        if (s == null || s.isEmpty()) return Collections.emptySet();
        return Collections.unmodifiableSet(s);
    }

    public BlockPos getCameraForWeapon(BlockPos weaponPos) {
        return weaponPos == null ? null : weaponToCam.get(weaponPos);
    }

    public boolean isWeaponLinked(BlockPos weaponPos) {
        return weaponPos != null && weaponToCam.containsKey(weaponPos);
    }

    public void link(BlockPos cameraPos, BlockPos weaponPos) {
        if (cameraPos == null || weaponPos == null) return;

        // Remove any previous camera association for this weapon.
        BlockPos oldCam = weaponToCam.get(weaponPos);
        if (oldCam != null && !oldCam.equals(cameraPos)) {
            Set<BlockPos> oldSet = camToWeapons.get(oldCam);
            if (oldSet != null) {
                oldSet.remove(weaponPos);
                if (oldSet.isEmpty()) camToWeapons.remove(oldCam);
            }
        }

        camToWeapons.computeIfAbsent(cameraPos, k -> new HashSet<>()).add(weaponPos);
        weaponToCam.put(weaponPos, cameraPos);
        setDirty();
    }

    public void unlinkWeapon(BlockPos weaponPos) {
        if (weaponPos == null) return;
        BlockPos cam = weaponToCam.remove(weaponPos);
        if (cam != null) {
            Set<BlockPos> s = camToWeapons.get(cam);
            if (s != null) {
                s.remove(weaponPos);
                if (s.isEmpty()) camToWeapons.remove(cam);
            }
            setDirty();
        }
    }

    public void unlinkAllForCamera(BlockPos cameraPos) {
        if (cameraPos == null) return;
        Set<BlockPos> s = camToWeapons.remove(cameraPos);
        if (s != null) {
            for (BlockPos w : s) weaponToCam.remove(w);
            setDirty();
        }
    }

    public void remapPositions(Set<BlockPos> moved, BlockPos delta) {
        if (moved == null || moved.isEmpty() || delta == null) return;
        Map<BlockPos, Set<BlockPos>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : camToWeapons.entrySet()) {
            BlockPos camera = remap(entry.getKey(), moved, delta);
            Set<BlockPos> weapons = remapped.computeIfAbsent(camera, ignored -> new HashSet<>());
            for (BlockPos weapon : entry.getValue()) {
                weapons.add(remap(weapon, moved, delta));
            }
        }
        camToWeapons.clear();
        camToWeapons.putAll(remapped);
        weaponToCam.clear();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : camToWeapons.entrySet()) {
            for (BlockPos weapon : entry.getValue()) {
                weaponToCam.put(weapon, entry.getKey());
            }
        }
        setDirty();
    }

    private static BlockPos remap(BlockPos pos, Set<BlockPos> moved, BlockPos delta) {
        return moved.contains(pos) ? pos.offset(delta) : pos;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag cams = new ListTag();
        for (Map.Entry<BlockPos, Set<BlockPos>> e : camToWeapons.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putLong(TAG_CAM_POS, e.getKey().asLong());

            ListTag ws = new ListTag();
            for (BlockPos w : e.getValue()) {
                CompoundTag t = new CompoundTag();
                t.putLong("P", w.asLong());
                ws.add(t);
            }
            c.put(TAG_WEAPONS, ws);
            cams.add(c);
        }
        tag.put(TAG_CAMERAS, cams);
        return tag;
    }

    public static RsCameraAimLinkSavedData load(CompoundTag tag) {
        RsCameraAimLinkSavedData data = new RsCameraAimLinkSavedData();
        if (tag == null) return data;

        ListTag cams = tag.getList(TAG_CAMERAS, Tag.TAG_COMPOUND);
        for (int i = 0; i < cams.size(); i++) {
            CompoundTag c = cams.getCompound(i);
            BlockPos camPos = BlockPos.of(c.getLong(TAG_CAM_POS));
            ListTag ws = c.getList(TAG_WEAPONS, Tag.TAG_COMPOUND);
            for (int j = 0; j < ws.size(); j++) {
                BlockPos w = BlockPos.of(ws.getCompound(j).getLong("P"));
                data.camToWeapons.computeIfAbsent(camPos, k -> new HashSet<>()).add(w);
                data.weaponToCam.put(w, camPos);
            }
        }

        return data;
    }
}
