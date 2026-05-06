package com.grenadeMod.compat;

import com.grenadeMod.config.WariumTacticsServerConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared hooks used by the heli rotor performance mixins.
 *
 * The goal is to keep rotor flight behavior intact while cutting the most wasteful
 * per-tick work:
 * - short-lived HeliEffectEntity churn
 * - repeated obstruction particles
 * - the large obstruction sweep every single tick
 */
public final class RotorPerformanceHooks {

    private static final Map<RotorCacheKey, ObstructionCacheEntry> OBSTRUCTION_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> LAST_SCAN_WAS_FRESH = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private RotorPerformanceHooks() {}

    public static boolean disableHeliEffectEntity() {
        try {
            return WariumTacticsServerConfig.DISABLE_HELI_ROTOR_EFFECT_ENTITY.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean disableHeliObstructionParticles() {
        try {
            return WariumTacticsServerConfig.DISABLE_HELI_ROTOR_OBSTRUCTION_PARTICLES.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static int heliObstructionScanIntervalTicks() {
        try {
            return Math.max(1, WariumTacticsServerConfig.HELI_ROTOR_OBSTRUCTION_SCAN_INTERVAL_TICKS.get());
        } catch (Throwable t) {
            return 1;
        }
    }

    public static BlockState smallRotorScanState(LevelAccessor level, double x, double y, double z, BlockPos queryPos) {
        return cachedRotorScanState(level, BlockPos.containing(x, y, z), queryPos, false);
    }

    public static BlockState largeRotorScanState(LevelAccessor level, double x, double y, double z, BlockPos queryPos) {
        return cachedRotorScanState(level, BlockPos.containing(x, y, z), queryPos, true);
    }

    public static boolean shouldEmitObstructionParticle() {
        if (disableHeliObstructionParticles()) {
            return false;
        }
        return LAST_SCAN_WAS_FRESH.get();
    }

    private static BlockState cachedRotorScanState(LevelAccessor level, BlockPos rotorPos, BlockPos queryPos, boolean large) {
        if (!(level instanceof Level actualLevel)) {
            LAST_SCAN_WAS_FRESH.set(Boolean.TRUE);
            return level.getBlockState(queryPos);
        }

        int interval = heliObstructionScanIntervalTicks();
        if (interval <= 1) {
            LAST_SCAN_WAS_FRESH.set(Boolean.TRUE);
            return level.getBlockState(queryPos);
        }

        long now = actualLevel.getGameTime();
        RotorCacheKey key = new RotorCacheKey(actualLevel.dimension().location().toString(), rotorPos.immutable(), large);
        ObstructionCacheEntry entry = OBSTRUCTION_CACHE.get(key);
        boolean fresh = false;

        if (entry == null || now >= entry.nextRefreshTick) {
            boolean obstructed = computeObstructed(actualLevel, rotorPos, large);
            entry = new ObstructionCacheEntry(obstructed, now + interval);
            OBSTRUCTION_CACHE.put(key, entry);
            fresh = true;
        }

        LAST_SCAN_WAS_FRESH.set(fresh);
        return entry.obstructed ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
    }

    private static boolean computeObstructed(Level level, BlockPos rotorPos, boolean large) {
        int radius = large ? 9 : 8;
        int yOffset = 2;

        for (int dx = -radius; dx < radius; dx++) {
            for (int dz = -radius; dz < radius; dz++) {
                if (dx == 0 || dz == 0) {
                    continue;
                }
                BlockPos scanPos = rotorPos.offset(dx, yOffset, dz);
                if (!level.getBlockState(scanPos).isAir()) {
                    return true;
                }
            }
        }
        return false;
    }

    private record RotorCacheKey(String dimensionId, BlockPos rotorPos, boolean large) {}

    private record ObstructionCacheEntry(boolean obstructed, long nextRefreshTick) {}
}
