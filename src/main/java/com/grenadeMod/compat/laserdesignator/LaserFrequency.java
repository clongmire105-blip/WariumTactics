package com.grenadeMod.compat.laserdesignator;

import net.minecraft.world.item.ItemStack;

/** Shared validation and storage for laser-designation FM channels. */
public final class LaserFrequency {
    public static final String NBT_KEY = "WT_LaserFrequencyHz";
    public static final int DEFAULT_HZ = 100;
    public static final int MAX_HZ = 999_999_999;

    private LaserFrequency() {
    }

    public static int sanitize(int frequency) {
        return Math.max(1, Math.min(MAX_HZ, frequency));
    }

    public static int get(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag() || !stack.getTag().contains(NBT_KEY)) {
            return DEFAULT_HZ;
        }
        return sanitize(stack.getTag().getInt(NBT_KEY));
    }

    public static void set(ItemStack stack, int frequency) {
        if (stack == null || stack.isEmpty()) return;
        stack.getOrCreateTag().putInt(NBT_KEY, sanitize(frequency));
    }
}
