package com.grenadeMod.compat.weapon;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * IMPORTANT: This mod should NOT modify weapon firing behavior.
 *
 * The only job of this class is to keep our SavedData mapping in sync with the
 * weapon's configured channel if the player changes it later via native GUIs.
 *
 * We DO NOT write to any weapon keys that Warium/CrustyChunks fire scripts read
 * (notably the persistent boolean "fired"). Those scripts gate firing on that
 * boolean (it must be false to fire), so driving it here can completely block
 * redstone-triggered weapons once they are linked into the HUD.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class WeaponTriggerBridge {

    private static final String KEY_CHANNEL = "Channel";
    private static final String KEY_WEAPON_CHANNEL = "WeaponChannel";
    private static final int RECONCILE_SHARDS = 10;

    private static int clampChannel(int ch) {
        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    private static int readConfiguredChannel(CompoundTag weaponTag, int fallback) {
        try {
            if (weaponTag.contains(KEY_CHANNEL)) {
                return clampChannel((int) Math.floor(weaponTag.getDouble(KEY_CHANNEL)));
            }
        } catch (Throwable ignored) { }
        try {
            if (weaponTag.contains(KEY_WEAPON_CHANNEL)) {
                return clampChannel((int) Math.floor(weaponTag.getDouble(KEY_WEAPON_CHANNEL)));
            }
        } catch (Throwable ignored) { }
        return clampChannel(fallback);
    }

    private record Relink(BlockPos controlPos, int newChannel, BlockPos weaponPos) {}

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;

        WeaponHudLinkSavedData data = WeaponHudLinkSavedData.get(level);
        Map<BlockPos, Map<Integer, Set<BlockPos>>> links = data.getLinksView();
        if (links.isEmpty()) return;

        int shard = Math.floorMod((int) level.getGameTime(), RECONCILE_SHARDS);
        List<Relink> pendingRelinks = new ArrayList<>();
        List<BlockPos[]> pendingUnlinks = new ArrayList<>();

        for (Map.Entry<BlockPos, Map<Integer, Set<BlockPos>>> controlEntry : links.entrySet()) {
            BlockPos controlPos = controlEntry.getKey();
            if (Math.floorMod(controlPos.hashCode(), RECONCILE_SHARDS) != shard) continue;
            if (!level.isLoaded(controlPos)) continue;
            if (level.getBlockEntity(controlPos) == null) {
                for (Set<BlockPos> weapons : controlEntry.getValue().values()) {
                    for (BlockPos weaponPos : weapons) {
                        pendingUnlinks.add(new BlockPos[]{controlPos, weaponPos});
                    }
                }
                continue;
            }

            for (Map.Entry<Integer, Set<BlockPos>> channelEntry : controlEntry.getValue().entrySet()) {
                int mappedChannel = clampChannel(channelEntry.getKey());

                for (BlockPos weaponPos : channelEntry.getValue()) {
                    if (!level.isLoaded(weaponPos)) continue;

                    BlockEntity weaponBe = level.getBlockEntity(weaponPos);
                    if (weaponBe == null) {
                        pendingUnlinks.add(new BlockPos[]{controlPos, weaponPos});
                        continue;
                    }

                    CompoundTag weaponTag = weaponBe.getPersistentData();
                    int configured = readConfiguredChannel(weaponTag, mappedChannel);

                    if (configured != mappedChannel) {
                        pendingRelinks.add(new Relink(controlPos, configured, weaponPos));
                    }
                }
            }
        }

        if (!pendingUnlinks.isEmpty()) {
            for (BlockPos[] unlink : pendingUnlinks) {
                data.unlinkWeapon(unlink[0], unlink[1]);
            }
        }
        if (!pendingRelinks.isEmpty()) {
            for (Relink r : pendingRelinks) {
                data.linkWeapon(r.controlPos, r.newChannel, r.weaponPos);
            }
        }
    }
}
