package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.mcreator.crustychunks.init.CrustyChunksModBlocks;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Reservoir-fed autocannon drums that never exceed per-cannon feeder capacity.
 *
 * Key point for VS ships:
 *  - The fire script procedures (AC/LAC/RAC) search for the drum in ALL 6 directions, not just up/down.
 *  - On ships, many builds mount the drum sideways, so we must pick the same adjacent drum Warium picks.
 *
 * This class mirrors that adjacency search order (UP, DOWN, SOUTH, NORTH, EAST, WEST),
 * then refills/clamps ONLY that feeder drum by pulling from/pushing to connected drums of the same AmmoType.
 *
 * Designed to be low-lag:
 *  - Server-side only
 *  - Early-exit BFS as soon as the required transfer is satisfied
 *  - Only touches the feeder and the specific donor/receiver drums used
 *  - No block update spam (setChanged() only)
 */
public final class AutocannonDrumAmmoPool {

    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_TYPE = "AmmoType";

    private AutocannonDrumAmmoPool() {}

    /** Backwards-compatible entry point (defaults to 200). Prefer refillFeeder(..., cap). */
    public static void consolidateForCannon(LevelAccessor world, double x, double y, double z) {
        refillFeeder(world, x, y, z, 200);
    }

    /**
     * Keep the feeder drum (the one the fire script reads) within {@code cap}, pulling from connected drums.
     *
     * @param cap 200 for LAC/RAC (light/rotary), 75 for AC (heavy)
     */
    public static void refillFeeder(LevelAccessor world, double x, double y, double z, int cap) {
        if (world == null || world.isClientSide()) return;
        if (cap <= 0) return;

        BlockPos cannonPos = BlockPos.containing(x, y, z);

        BlockPos feederPos = findFeederDrumLikeWarium(world, cannonPos);
        if (feederPos == null) return;

        BlockEntity feederBe = world.getBlockEntity(feederPos);
        if (feederBe == null) return;

        String ammoType = feederBe.getPersistentData().getString(TAG_AMMO_TYPE);
        if (ammoType == null || ammoType.isEmpty()) return;

        int feederAmmo = (int) Math.floor(feederBe.getPersistentData().getDouble(TAG_AMMO));

        // 1) If feeder is over cap, clamp and push extra into reservoir (best effort).
        if (feederAmmo > cap) {
            int extra = feederAmmo - cap;
            feederAmmo = cap;

            // try to push extra into the first connected compatible drum we find
            if (extra > 0) {
                int moved = pushIntoReservoir(world, feederPos, ammoType, extra);
                // If we couldn't move it anywhere, it's still clamped (extra effectively discarded).
                // This is acceptable and prevents broken "overfilled" feeder behavior.
            }

            feederBe.getPersistentData().putDouble(TAG_AMMO, feederAmmo);
            feederBe.setChanged();
            return;
        }

        // 2) If feeder is below cap, pull from connected drums.
        if (feederAmmo < cap) {
            int need = cap - feederAmmo;
            int pulled = pullFromReservoir(world, feederPos, ammoType, need);
            if (pulled > 0) {
                feederAmmo = Math.min(cap, feederAmmo + pulled);
                feederBe.getPersistentData().putDouble(TAG_AMMO, feederAmmo);
                feederBe.setChanged();
            }
        }
    }

    private static int pullFromReservoir(LevelAccessor world, BlockPos feederPos, String ammoType, int need) {
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();

        visited.add(feederPos);
        q.add(feederPos);

        int pulled = 0;

        while (!q.isEmpty() && need > 0) {
            BlockPos p = q.removeFirst();

            for (Direction d : Direction.values()) {
                BlockPos np = p.relative(d);
                if (!visited.add(np)) continue;

                BlockState ns = world.getBlockState(np);
                if (ns.getBlock() != CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) continue;

                q.addLast(np);

                if (np.equals(feederPos)) continue;

                BlockEntity be = world.getBlockEntity(np);
                if (be == null) continue;

                if (!ammoType.equals(be.getPersistentData().getString(TAG_AMMO_TYPE))) continue;

                int have = (int) Math.floor(be.getPersistentData().getDouble(TAG_AMMO));
                if (have <= 0) continue;

                int take = Math.min(have, need);
                if (take <= 0) continue;

                be.getPersistentData().putDouble(TAG_AMMO, have - take);
                be.setChanged();

                pulled += take;
                need -= take;

                if (need <= 0) break;
            }
        }

        return pulled;
    }

    private static int pushIntoReservoir(LevelAccessor world, BlockPos feederPos, String ammoType, int extra) {
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();

        visited.add(feederPos);
        q.add(feederPos);

        int moved = 0;

        while (!q.isEmpty() && extra > 0) {
            BlockPos p = q.removeFirst();

            for (Direction d : Direction.values()) {
                BlockPos np = p.relative(d);
                if (!visited.add(np)) continue;

                BlockState ns = world.getBlockState(np);
                if (ns.getBlock() != CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) continue;

                q.addLast(np);

                if (np.equals(feederPos)) continue;

                BlockEntity be = world.getBlockEntity(np);
                if (be == null) continue;

                if (!ammoType.equals(be.getPersistentData().getString(TAG_AMMO_TYPE))) continue;

                int have = (int) Math.floor(be.getPersistentData().getDouble(TAG_AMMO));

                be.getPersistentData().putDouble(TAG_AMMO, have + extra);
                be.setChanged();

                moved += extra;
                extra = 0;
                break;
            }
        }

        return moved;
    }

    /**
     * Mirrors the drum-adjacency search order used in Warium fire scripts:
     * UP, DOWN, SOUTH (+Z), NORTH (-Z), EAST (+X), WEST (-X)
     *
     * This is important for VS ships, where the drum is often mounted sideways.
     */
    private static BlockPos findFeederDrumLikeWarium(LevelAccessor world, BlockPos cannonPos) {
        Direction[] order = new Direction[] {
                Direction.UP,
                Direction.DOWN,
                Direction.SOUTH,
                Direction.NORTH,
                Direction.EAST,
                Direction.WEST
        };

        for (Direction d : order) {
            BlockPos p = cannonPos.relative(d);
            if (world.getBlockState(p).getBlock() == CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) {
                return p;
            }
        }
        return null;
    }
}
