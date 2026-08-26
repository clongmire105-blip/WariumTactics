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
    private static final String TAG_ROTATOR_ENTRIES = "RotatorEntries";
    private static final String TAG_SEAT_ENTRIES = "SeatEntries";
    private static final String TAG_TARGETS = "Targets";

    private final Map<BlockPos, Map<Integer, Set<BlockPos>>> links = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> rotatorLinks = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> seatLinks = new HashMap<>();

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

    public Set<BlockPos> getLinkedRotators(BlockPos controlPos) {
        return rotatorLinks.getOrDefault(controlPos, Collections.emptySet());
    }

    public Set<BlockPos> getLinkedSeats(BlockPos controlPos) {
        return seatLinks.getOrDefault(controlPos, Collections.emptySet());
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

    public void linkRotator(BlockPos controlPos, BlockPos rotatorPos) {
        linkComponent(rotatorLinks, controlPos, rotatorPos);
    }

    public void unlinkRotator(BlockPos controlPos, BlockPos rotatorPos) {
        unlinkComponent(rotatorLinks, controlPos, rotatorPos);
    }

    public void linkSeat(BlockPos controlPos, BlockPos seatPos) {
        linkComponent(seatLinks, controlPos, seatPos);
    }

    public void unlinkSeat(BlockPos controlPos, BlockPos seatPos) {
        unlinkComponent(seatLinks, controlPos, seatPos);
    }

    private void linkComponent(Map<BlockPos, Set<BlockPos>> componentLinks,
                               BlockPos controlPos, BlockPos componentPos) {
        if (componentLinks.computeIfAbsent(controlPos, ignored -> new HashSet<>()).add(componentPos)) {
            setDirty();
        }
    }

    private void unlinkComponent(Map<BlockPos, Set<BlockPos>> componentLinks,
                                 BlockPos controlPos, BlockPos componentPos) {
        Set<BlockPos> components = componentLinks.get(controlPos);
        if (components == null) return;
        if (!components.remove(componentPos)) return;
        if (components.isEmpty()) componentLinks.remove(controlPos);
        setDirty();
    }

    public void remapPositions(Set<BlockPos> moved, BlockPos delta) {
        if (moved == null || moved.isEmpty() || delta == null) return;
        Map<BlockPos, Map<Integer, Set<BlockPos>>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Map<Integer, Set<BlockPos>>> controlEntry : links.entrySet()) {
            BlockPos control = remap(controlEntry.getKey(), moved, delta);
            Map<Integer, Set<BlockPos>> channels =
                    remapped.computeIfAbsent(control, ignored -> new HashMap<>());
            for (Map.Entry<Integer, Set<BlockPos>> channelEntry : controlEntry.getValue().entrySet()) {
                Set<BlockPos> weapons =
                        channels.computeIfAbsent(channelEntry.getKey(), ignored -> new HashSet<>());
                for (BlockPos weapon : channelEntry.getValue()) {
                    weapons.add(remap(weapon, moved, delta));
                }
            }
        }
        links.clear();
        links.putAll(remapped);
        remapComponentLinks(rotatorLinks, moved, delta);
        remapComponentLinks(seatLinks, moved, delta);
        setDirty();
    }

    private static void remapComponentLinks(Map<BlockPos, Set<BlockPos>> componentLinks,
                                            Set<BlockPos> moved, BlockPos delta) {
        Map<BlockPos, Set<BlockPos>> remapped = new HashMap<>();
        for (Map.Entry<BlockPos, Set<BlockPos>> entry : componentLinks.entrySet()) {
            BlockPos control = remap(entry.getKey(), moved, delta);
            Set<BlockPos> components = remapped.computeIfAbsent(control, ignored -> new HashSet<>());
            for (BlockPos component : entry.getValue()) {
                components.add(remap(component, moved, delta));
            }
        }
        componentLinks.clear();
        componentLinks.putAll(remapped);
    }

    private static BlockPos remap(BlockPos pos, Set<BlockPos> moved, BlockPos delta) {
        return moved.contains(pos) ? pos.offset(delta) : pos;
    }

    public static WeaponHudLinkSavedData load(CompoundTag tag) {
        WeaponHudLinkSavedData data = new WeaponHudLinkSavedData();
        if (tag.contains(TAG_ENTRIES, Tag.TAG_LIST)) {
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
        }

        loadComponentLinks(tag, TAG_ROTATOR_ENTRIES, data.rotatorLinks);
        loadComponentLinks(tag, TAG_SEAT_ENTRIES, data.seatLinks);

        return data;
    }

    private static void loadComponentLinks(CompoundTag root, String key,
                                           Map<BlockPos, Set<BlockPos>> componentLinks) {
        if (!root.contains(key, Tag.TAG_LIST)) return;
        ListTag entries = root.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            BlockPos control = BlockPos.of(entry.getLong(TAG_CONTROL));
            ListTag targetsTag = entry.getList(TAG_TARGETS, Tag.TAG_COMPOUND);
            Set<BlockPos> targets = componentLinks.computeIfAbsent(control, ignored -> new HashSet<>());
            for (int j = 0; j < targetsTag.size(); j++) {
                targets.add(BlockPos.of(targetsTag.getCompound(j).getLong("P")));
            }
            if (targets.isEmpty()) componentLinks.remove(control);
        }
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
        tag.put(TAG_ROTATOR_ENTRIES, saveComponentLinks(rotatorLinks));
        tag.put(TAG_SEAT_ENTRIES, saveComponentLinks(seatLinks));
        return tag;
    }

    private static ListTag saveComponentLinks(Map<BlockPos, Set<BlockPos>> componentLinks) {
        ListTag entries = new ListTag();
        for (Map.Entry<BlockPos, Set<BlockPos>> componentEntry : componentLinks.entrySet()) {
            if (componentEntry.getValue().isEmpty()) continue;
            CompoundTag entry = new CompoundTag();
            entry.putLong(TAG_CONTROL, componentEntry.getKey().asLong());
            ListTag targets = new ListTag();
            for (BlockPos target : componentEntry.getValue()) {
                CompoundTag targetTag = new CompoundTag();
                targetTag.putLong("P", target.asLong());
                targets.add(targetTag);
            }
            entry.put(TAG_TARGETS, targets);
            entries.add(entry);
        }
        return entries;
    }
}
