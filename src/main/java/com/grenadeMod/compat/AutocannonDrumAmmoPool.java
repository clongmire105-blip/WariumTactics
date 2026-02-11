package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.mcreator.crustychunks.init.CrustyChunksModBlocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Implements "linked" autocannon drums by consolidating the ammo for any connected set of
 * crusty_chunks:autocannon_drum blocks that share the same AmmoType string.
 *
 * Design goal (minimal-invasion): keep Warium's existing fire scripts untouched; we simply ensure
 * that the single drum that the cannon reads from contains the *sum* of ammo in the connected chain.
 *
 * How it works:
 * - Find the drum that the fire script would use (Warium checks y+1 then y-1).
 * - BFS through 6-direction adjacency, collecting other drums with the same AmmoType.
 * - Sum their "Ammo" values.
 * - Put the full sum into the feeder drum, and set all other drums' Ammo to 0.
 */
public final class AutocannonDrumAmmoPool {

    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_TYPE = "AmmoType";

    private AutocannonDrumAmmoPool() {}

    public static void consolidateForCannon(LevelAccessor world, double x, double y, double z) {
        if (!(world instanceof Level level)) return;

        BlockPos basePos = BlockPos.containing(x, y, z);
        BlockPos feeder = findFeederDrum(level, basePos);
        if (feeder == null) return;

        BlockEntity feederBe = level.getBlockEntity(feeder);
        if (feederBe == null) return;

        String ammoType = feederBe.getPersistentData().getString(TAG_AMMO_TYPE);
        if (ammoType == null || ammoType.isEmpty()) return;

        // BFS over connected drums with the same AmmoType
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        List<BlockPos> members = new ArrayList<>();

        visited.add(feeder);
        q.add(feeder);

        double totalAmmo = 0.0;

        while (!q.isEmpty()) {
            BlockPos p = q.removeFirst();

            BlockEntity be = level.getBlockEntity(p);
            if (be == null) continue;

            String t = be.getPersistentData().getString(TAG_AMMO_TYPE);
            if (!ammoType.equals(t)) continue;

            members.add(p);
            totalAmmo += be.getPersistentData().getDouble(TAG_AMMO);

            for (Direction d : Direction.values()) {
                BlockPos np = p.relative(d);
                if (visited.contains(np)) continue;

                BlockState ns = level.getBlockState(np);
                if (ns.getBlock() != CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) continue;

                visited.add(np);
                q.addLast(np);
            }
        }

        if (members.size() <= 1) return; // nothing to pool

        // Write the pooled ammo into the feeder; clear everyone else.
        boolean anyChanged = false;
        for (BlockPos p : members) {
            BlockEntity be = level.getBlockEntity(p);
            if (be == null) continue;

            double newAmmo = p.equals(feeder) ? totalAmmo : 0.0;
            double oldAmmo = be.getPersistentData().getDouble(TAG_AMMO);
            if (Double.compare(oldAmmo, newAmmo) != 0) {
                be.getPersistentData().putDouble(TAG_AMMO, newAmmo);
                be.setChanged();
                anyChanged = true;
                level.sendBlockUpdated(p, level.getBlockState(p), level.getBlockState(p), 3);
            }
        }

        if (anyChanged) {
            // Best-effort: also ping the feeder position so clients update any HUD/UI that reads it.
            level.sendBlockUpdated(feeder, level.getBlockState(feeder), level.getBlockState(feeder), 3);
        }
    }

    private static BlockPos findFeederDrum(Level level, BlockPos cannonPos) {
        BlockPos up = cannonPos.above();
        if (level.getBlockState(up).getBlock() == CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) return up;

        BlockPos down = cannonPos.below();
        if (level.getBlockState(down).getBlock() == CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) return down;

        return null;
    }
}
