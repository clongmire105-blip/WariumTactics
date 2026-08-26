package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Carries the exact hardpoint position through Warium's synchronous projectile spawn.
 * This avoids trying to rediscover a world-space projectile around a ship-local position.
 */
public final class StrikeSpearLaunchContext {
    private static final ThreadLocal<Deque<Context>> ACTIVE =
            ThreadLocal.withInitial(ArrayDeque::new);

    private StrikeSpearLaunchContext() {
    }

    public static void begin(ServerLevel level, BlockPos launcherPos) {
        if (level == null || launcherPos == null) return;
        ACTIVE.get().push(new Context(level, launcherPos.immutable()));
    }

    public static void end() {
        Deque<Context> contexts = ACTIVE.get();
        if (!contexts.isEmpty()) contexts.pop();
        if (contexts.isEmpty()) ACTIVE.remove();
    }

    public static BlockPos currentLauncher(ServerLevel level) {
        if (level == null) return null;
        Deque<Context> contexts = ACTIVE.get();
        if (contexts.isEmpty()) return null;
        Context context = contexts.peek();
        return context != null && context.level() == level ? context.launcherPos() : null;
    }

    private record Context(ServerLevel level, BlockPos launcherPos) {
    }
}
