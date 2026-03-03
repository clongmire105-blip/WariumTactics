package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/**
 * Mapping of vehicle control node -> channel -> linked weapon block positions.
 */
public class WeaponHudLinkSavedData extends SavedData {

    private static final String TAG_ROOT = "WariumTacticsWeaponHudLinks";
    private static final String TAG_ENTRIES = "Entries";
    private static final String TAG_CONTROL = "Control";
    private static final String TAG_CHANNEL = "Channel";
    private static final String TAG_WEAPONS = "Weapons";

    private final Map<BlockPos, Map<Integer, Set<BlockPos>>> links = new HashMap<>();

    public static WeaponHudLinkSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(WeaponHudLinkSavedData::load, WeaponHudLinkSavedData::new, TAG_ROOT);
    }

    public Set<BlockPos> getLinkedWeapons(BlockPos controlPos, int channel) {
        return links.getOrDefault(controlPos, Collections.emptyMap())
                .getOrDefault(channel, Collections.emptySet());
    }

    public Set<BlockPos> getLinkedWeaponsAnyChannel(BlockPos controlPos) {
        Map<Integer, Set<BlockPos>> perChannel = links.get(controlPos);
        if (perChannel == null || perChannel.isEmpty()) return Collections.emptySet();

        Set<BlockPos> out = new HashSet<>();
        for (Set<BlockPos> weapons : perChannel.values()) {
            out.addAll(weapons);
        }
        return out;
    }

    /**
     * Read-only view of the full link map (control -> channel -> weapons).
     *
     * Intended for server-side logic that needs to iterate all linked weapons.
     */
    public Map<BlockPos, Map<Integer, Set<BlockPos>>> getLinksView() {
        return Collections.unmodifiableMap(links);
    }

    public void linkWeapon(BlockPos controlPos, int channel, BlockPos weaponPos) {
        Map<Integer, Set<BlockPos>> perChannel = links.computeIfAbsent(controlPos, p -> new HashMap<>());

        // Remove this weapon from any previous channel at this control first.
        for (Iterator<Map.Entry<Integer, Set<BlockPos>>> it = perChannel.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Set<BlockPos>> e = it.next();
            e.getValue().remove(weaponPos);
            if (e.getValue().isEmpty()) it.remove();
        }

        perChannel.computeIfAbsent(channel, c -> new HashSet<>()).add(weaponPos);
        if (perChannel.isEmpty()) {
            links.remove(controlPos);
        }
        setDirty();
    }

    public void unlinkWeapon(BlockPos controlPos, BlockPos weaponPos) {
        Map<Integer, Set<BlockPos>> perChannel = links.get(controlPos);
        if (perChannel == null) return;

        for (Iterator<Map.Entry<Integer, Set<BlockPos>>> it = perChannel.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Set<BlockPos>> e = it.next();
            e.getValue().remove(weaponPos);
            if (e.getValue().isEmpty()) it.remove();
        }

        if (perChannel.isEmpty()) {
            links.remove(controlPos);
        }
        setDirty();
    }

    public static WeaponHudLinkSavedData load(CompoundTag tag) {
        WeaponHudLinkSavedData data = new WeaponHudLinkSavedData();
        if (!tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) return data;

        ListTag entries = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos controlPos = BlockPos.of(entry.getLong(TAG_CONTROL));
            int channel = entry.getInt(TAG_CHANNEL);

            ListTag weaponsTag = entry.getList(TAG_WEAPONS, Tag.TAG_COMPOUND);
            if (weaponsTag.isEmpty()) continue;

            Set<BlockPos> weapons = new HashSet<>();
            for (int j = 0; j < weaponsTag.size(); j++) {
                weapons.add(BlockPos.of(weaponsTag.getCompound(j).getLong("P")));
            }

            if (weapons.isEmpty()) continue;
            data.links.computeIfAbsent(controlPos, p -> new HashMap<>())
                    .computeIfAbsent(channel, c -> new HashSet<>())
                    .addAll(weapons);
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();

        for (Map.Entry<BlockPos, Map<Integer, Set<BlockPos>>> controlEntry : links.entrySet()) {
            BlockPos controlPos = controlEntry.getKey();
            for (Map.Entry<Integer, Set<BlockPos>> channelEntry : controlEntry.getValue().entrySet()) {
                if (channelEntry.getValue().isEmpty()) continue;

                CompoundTag entry = new CompoundTag();
                entry.putLong(TAG_CONTROL, controlPos.asLong());
                entry.putInt(TAG_CHANNEL, channelEntry.getKey());

                ListTag weapons = new ListTag();
                for (BlockPos weaponPos : channelEntry.getValue()) {
                    CompoundTag p = new CompoundTag();
                    p.putLong("P", weaponPos.asLong());
                    weapons.add(p);
                }

                entry.put(TAG_WEAPONS, weapons);
                entries.add(entry);
            }
        }

        tag.put(TAG_ENTRIES, entries);
        return tag;
    }
}
