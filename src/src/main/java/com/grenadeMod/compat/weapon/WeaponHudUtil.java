package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Utility helpers for keeping our HUD channel in sync with WariumVS native weapon trigger channels.
 *
 * Contract (per user requirements):
 *  - WariumVS linking system remains untouched.
 *  - We only mirror the weapon's configured trigger channel ("Channel") into our HUD channel tag
 *    ("WeaponHudChannel").
 */
public final class WeaponHudUtil {

    private WeaponHudUtil() {}

    public static final String TAG_TRIGGER_CHANNEL = "Channel";
    public static final String TAG_HUD_CHANNEL = "WeaponHudChannel";

    /** Clamp and sanitize the channel to the 0..9 range used by the HUD. */
    public static int clampChannel(int ch) {
        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    /**
     * Read the native trigger channel set on the weapon block.
     *
     * Primary source of truth is "Channel". If missing (older blocks), fall back to prior tags.
     */
    public static int readTriggerChannel(CompoundTag tag) {
        int ch;
        if (tag.contains(TAG_TRIGGER_CHANNEL)) {
            ch = safeInt(tag, TAG_TRIGGER_CHANNEL);
        } else if (tag.contains(TAG_HUD_CHANNEL)) {
            ch = safeInt(tag, TAG_HUD_CHANNEL);
        } else if (tag.contains("WeaponChannel")) {
            ch = safeInt(tag, "WeaponChannel");
        } else {
            ch = 0;
        }
        return clampChannel(ch);
    }

    /**
     * Ensure the HUD channel tag mirrors the native trigger channel.
     * Returns true if a write occurred.
     */
    public static boolean syncHudChannelToTrigger(BlockEntity be) {
        if (be == null) return false;
        CompoundTag tag = be.getPersistentData();
        int trigger = readTriggerChannel(tag);
        int hud = tag.contains(TAG_HUD_CHANNEL) ? safeInt(tag, TAG_HUD_CHANNEL) : Integer.MIN_VALUE;
        if (hud != trigger) {
            tag.putInt(TAG_HUD_CHANNEL, trigger);
            be.setChanged();
            return true;
        }
        return false;
    }

    /**
     * WariumVS native linking persists control position on weapon block entities via several common keys.
     */
    public static boolean matchesControl(CompoundTag tag, BlockPos control) {
        if (tag.contains("WeaponControlPos")) return BlockPos.of(tag.getLong("WeaponControlPos")).equals(control);
        if (tag.contains("ControlPos")) return BlockPos.of(tag.getLong("ControlPos")).equals(control);
        if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
            int cx = (int) Math.floor(tag.getDouble("ControlX"));
            int cy = (int) Math.floor(tag.getDouble("ControlY"));
            int cz = (int) Math.floor(tag.getDouble("ControlZ"));
            return cx == control.getX() && cy == control.getY() && cz == control.getZ();
        }
        return false;
    }

    private static int safeInt(CompoundTag tag, String key) {
        try {
            // Many MCreator/Warium fields are stored as doubles.
            if (tag.contains(key)) return (int) Math.floor(tag.getDouble(key));
        } catch (Throwable ignored) {}
        try {
            if (tag.contains(key)) return tag.getInt(key);
        } catch (Throwable ignored) {}
        return 0;
    }
}
