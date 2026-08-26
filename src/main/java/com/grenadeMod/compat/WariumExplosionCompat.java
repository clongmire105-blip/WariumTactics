package com.grenadeMod.compat;

import net.mcreator.crustychunks.procedures.ExplosionExampleProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.TagKey;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.LevelAccessor;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Warium 1.3.0 replaced the fixed explosion procedures with a scalable power API.
 */
public final class WariumExplosionCompat {
    private static final double MICRO_POWER = 2.0D;
    private static final double MEDIUM_POWER = 6.0D;
    private static final double LARGE_POWER = 10.0D;
    private static final double GIANT_POWER = 20.0D;
    private static final TagKey<Block> WARIUM_STEEL_ARMOR_BLOCKS = TagKey.create(
            Registries.BLOCK, new ResourceLocation("crusty_chunks", "steel_armor_blocks"));
    private static final AtomicLong C4_BLAST_SEQUENCE = new AtomicLong();
    private static final ThreadLocal<C4SteelBlastContext> C4_STEEL_BLAST = new ThreadLocal<>();

    private WariumExplosionCompat() {
    }

    public static void micro(LevelAccessor level, double x, double y, double z) {
        explode(level, x, y, z, MICRO_POWER);
    }

    public static void medium(LevelAccessor level, double x, double y, double z) {
        explode(level, x, y, z, MEDIUM_POWER);
    }

    /**
     * Uses the normal medium Warium blast while allowing the server explosion pass
     * to preserve half of the affected steel blocks. The client blast packet and
     * blast power stay unchanged, so C4 keeps its existing explosion size.
     */
    public static void c4(LevelAccessor level, double x, double y, double z) {
        C4SteelBlastContext previous = C4_STEEL_BLAST.get();
        C4_STEEL_BLAST.set(new C4SteelBlastContext(C4_BLAST_SEQUENCE.incrementAndGet()));
        try {
            explode(level, x, y, z, MEDIUM_POWER);
        } finally {
            if (previous == null) {
                C4_STEEL_BLAST.remove();
            } else {
                C4_STEEL_BLAST.set(previous);
            }
        }
    }

    public static void large(LevelAccessor level, double x, double y, double z) {
        explode(level, x, y, z, LARGE_POWER);
    }

    public static void giant(LevelAccessor level, double x, double y, double z) {
        explode(level, x, y, z, GIANT_POWER);
    }

    public static void explode(LevelAccessor level, double x, double y, double z, double power) {
        ExplosionExampleProcedure.execute(level, x, y, z, power);
    }

    /** Called for every block examined by Warium's custom server explosion pass. */
    public static BlockState trackAndFilterSteelBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel && pos != null && isWariumSteel(state)) {
            SteelDamageSavedData.observe(serverLevel, pos);
        }

        C4SteelBlastContext context = C4_STEEL_BLAST.get();
        if (context == null || pos == null || !isWariumSteel(state)) {
            return state;
        }
        return context.protects(pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    public static boolean isWariumSteel(BlockState state) {
        if (state == null || state.isAir()) {
            return false;
        }

        // Warium's paint tool replaces steel with separately registered color
        // variants. The shared armor tag is the stable identity across every color.
        if (state.is(WARIUM_STEEL_ARMOR_BLOCKS)) {
            return true;
        }

        // Retain the registry-name fallback for older Warium builds and third-party
        // steel variants that predate the shared armor tag.
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return id != null
                && "crusty_chunks".equals(id.getNamespace())
                && id.getPath().contains("steel");
    }

    private static final class C4SteelBlastContext {
        private final long salt;

        private C4SteelBlastContext(long salt) {
            this.salt = salt;
        }

        private boolean protects(BlockPos pos) {
            long hash = pos.asLong() ^ (salt * 0x9E3779B97F4A7C15L);
            hash ^= hash >>> 33;
            hash *= 0xFF51AFD7ED558CCDL;
            hash ^= hash >>> 33;
            return (hash & 3L) != 0L;
        }

    }
}
