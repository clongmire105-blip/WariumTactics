package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;

public final class MineClusterLaunchContextHolder {
    private static final ThreadLocal<BlockPos> CORE_POS = new ThreadLocal<>();

    private MineClusterLaunchContextHolder() {}

    public static void clear() {
        CORE_POS.remove();
    }

    public static void activate(BlockPos corePos) {
        if (corePos == null) {
            CORE_POS.remove();
        } else {
            CORE_POS.set(corePos.immutable());
        }
    }

    public static boolean isActive() {
        return CORE_POS.get() != null;
    }

    public static BlockPos getCorePos() {
        return CORE_POS.get();
    }
}
