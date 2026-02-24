package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.mcreator.crustychunks.init.CrustyChunksModBlocks;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reservoir-fed autocannon drums (pipeline / cascading) with hard caps:
 *
 * Requirements:
 *  - The FEEDER drum that Warium reads for firing must never exceed its normal capacity
 *    (light autocannon: 200, heavy autocannon: 75).
 *  - Additional drums should "pipeline" ammo toward the feeder: drum3 -> drum2 -> feeder,
 *    not just teleport ammo directly into the feeder.
 *  - Must work on Valkyrien Skies ships (logic is pure BlockPos adjacency; the caller must
 *    pass the correct (x,y,z) for the cannon block, which our mixins already enforce).
 *
 * Performance:
 *  - Only runs when the autocannon fire script runs.
 *  - BFS is capped (MAX_DRUMS) and early-exits where possible.
 *  - Only touches block entities that actually participate in a transfer.
 */
public final class AutocannonDrumAmmoPool {

    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_TYPE = "AmmoType";

    // Light autocannon / rotary: 200. Heavy autocannon: 75.
    private static final int CAP_SMALL_AUTOCANNON = 200;
    private static final int CAP_HEAVY_AUTOCANNON = 75;

    // Safety cap to avoid pathological networks causing lag.
    private static final int MAX_DRUMS = 64;

    private AutocannonDrumAmmoPool() {}


/**
 * Backwards-compatible entry point for existing mixins.
 * Uses the provided cap (heavy=75, light/rotary=200).
 */
public static void refillFeeder(LevelAccessor world, double x, double y, double z, int cap) {
    if (world == null || world.isClientSide()) return;

    BlockPos cannonPos = BlockPos.containing(x, y, z);

    BlockPos feederPos = findFeederDrum(world, cannonPos);
    if (feederPos == null) return;

    BlockEntity feederBe = world.getBlockEntity(feederPos);
    if (feederBe == null) return;

    String ammoType = feederBe.getPersistentData().getString(TAG_AMMO_TYPE);
    if (ammoType == null || ammoType.isEmpty()) return;

    pipelineTowardFeeder(world, feederPos, ammoType, cap);
    clampAndTopOffFeeder(world, feederPos, ammoType, cap);
}

    /**
     * Called from mixins at the top of Warium fire scripts.
     * The fire scripts use different cannon blocks; we infer heavy vs light by block id.
     */
    public static void consolidateForCannon(LevelAccessor world, double x, double y, double z) {
        if (world == null || world.isClientSide()) return;

        BlockPos cannonPos = BlockPos.containing(x, y, z);
        BlockState cannonState = world.getBlockState(cannonPos);

        // If this isn't actually a cannon block (some scripts may pass barrel/part coords),
        // just bail. The mixins should target the correct procedure x/y/z already.
        ResourceLocation cannonId = ForgeRegistries.BLOCKS.getKey(cannonState.getBlock());
        if (cannonId == null) return;

        // Find the feeder drum using the SAME direction order as Warium (UP, DOWN, SOUTH, NORTH, EAST, WEST).
        BlockPos feederPos = findFeederDrum(world, cannonPos);
        if (feederPos == null) return;

        BlockEntity feederBe = world.getBlockEntity(feederPos);
        if (feederBe == null) return;

        String ammoType = feederBe.getPersistentData().getString(TAG_AMMO_TYPE);
        if (ammoType == null || ammoType.isEmpty()) return;

        int cap = capacityForCannon(cannonId);

        // Pipeline ammo toward feeder: farthest drums push forward into nearer drums (up to their cap),
        // then feeder pulls from its nearest neighbor(s).
        pipelineTowardFeeder(world, feederPos, ammoType, cap);

        // Finally, clamp feeder to cap (in case legacy data overfilled it) and top off if possible.
        clampAndTopOffFeeder(world, feederPos, ammoType, cap);
    }

    /** Warium's feeder scan order: UP, DOWN, SOUTH, NORTH, EAST, WEST. */
    private static final Direction[] WARIUM_FEEDER_DIRS = new Direction[]{
            Direction.UP, Direction.DOWN, Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST
    };

    private static BlockPos findFeederDrum(LevelAccessor world, BlockPos cannonPos) {
        for (Direction d : WARIUM_FEEDER_DIRS) {
            BlockPos np = cannonPos.relative(d);
            if (world.getBlockState(np).getBlock() == CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) return np;
        }
        return null;
    }

    private static int capacityForCannon(ResourceLocation cannonId) {
        // Per your requirement:
        // - crusty_chunks:autocannon (heavy) => 75
        // - other autocannons (light/rotary) => 200
        if ("crusty_chunks".equals(cannonId.getNamespace()) && "autocannon".equals(cannonId.getPath())) {
            return CAP_HEAVY_AUTOCANNON;
        }
        return CAP_SMALL_AUTOCANNON;
    }

    /**
     * Build a connected component of autocannon drums starting at feeder, compute distances,
     * then push ammo forward along distance gradient so that drum3 can refill drum2 which refills feeder.
     */
    private static void pipelineTowardFeeder(LevelAccessor world, BlockPos feeder, String ammoType, int cap) {
        // BFS to discover connected drums and distance-to-feeder.
        Map<BlockPos, Integer> dist = new HashMap<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        dist.put(feeder, 0);
        q.add(feeder);

        while (!q.isEmpty() && dist.size() < MAX_DRUMS) {
            BlockPos p = q.removeFirst();
            int d = dist.get(p);

            for (Direction dir : Direction.values()) {
                BlockPos np = p.relative(dir);
                if (dist.containsKey(np)) continue;

                if (world.getBlockState(np).getBlock() != CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) continue;

                BlockEntity be = world.getBlockEntity(np);
                if (be == null) continue;

                // Allow traversal through empty-type drums so the chain works even if middle drums were empty/uninitialized.
                String t = be.getPersistentData().getString(TAG_AMMO_TYPE);
                if (!t.isEmpty() && !ammoType.equals(t)) continue;

                dist.put(np, d + 1);
                q.addLast(np);
            }
        }

        if (dist.size() <= 2) {
            // Two drums (feeder + one reservoir) doesn't need pipeline; clamp/topoff handles it efficiently.
            return;
        }

        // Sort drums by distance descending (farthest first), excluding feeder at distance 0.
        List<BlockPos> nodes = new ArrayList<>(dist.keySet());
        nodes.sort(Comparator.comparingInt(dist::get).reversed());

        for (BlockPos fromPos : nodes) {
            int d = dist.get(fromPos);
            if (d <= 0) continue; // skip feeder

            BlockEntity fromBe = world.getBlockEntity(fromPos);
            if (fromBe == null) continue;

            String fromType = fromBe.getPersistentData().getString(TAG_AMMO_TYPE);
            if (!fromType.isEmpty() && !ammoType.equals(fromType)) continue;

            int fromAmmo = (int) Math.floor(fromBe.getPersistentData().getDouble(TAG_AMMO));
            if (fromAmmo <= 0) continue;

            // Find any neighbor that is one step closer to feeder (distance d-1).
            BlockPos toPos = null;
            for (Direction dir : Direction.values()) {
                BlockPos np = fromPos.relative(dir);
                Integer nd = dist.get(np);
                if (nd != null && nd == d - 1) {
                    toPos = np;
                    break;
                }
            }
            if (toPos == null) continue;

            BlockEntity toBe = world.getBlockEntity(toPos);
            if (toBe == null) continue;

            String toType = toBe.getPersistentData().getString(TAG_AMMO_TYPE);
            if (!toType.isEmpty() && !ammoType.equals(toType)) continue;

            int toAmmo = (int) Math.floor(toBe.getPersistentData().getDouble(TAG_AMMO));
            int space = cap - toAmmo;
            if (space <= 0) continue;

            int move = Math.min(space, fromAmmo);
            if (move <= 0) continue;

            // If the recipient drum is "empty type", set it once it receives ammo.
            if (toType == null || toType.isEmpty()) {
                toBe.getPersistentData().putString(TAG_AMMO_TYPE, ammoType);
            }

            fromBe.getPersistentData().putDouble(TAG_AMMO, fromAmmo - move);
            fromBe.setChanged();

            toBe.getPersistentData().putDouble(TAG_AMMO, toAmmo + move);
            toBe.setChanged();
        }
    }

    /** Ensure feeder is <= cap and refill it from adjacent/connected drums (preferring nearest drums). */
    private static void clampAndTopOffFeeder(LevelAccessor world, BlockPos feederPos, String ammoType, int cap) {
        BlockEntity feederBe = world.getBlockEntity(feederPos);
        if (feederBe == null) return;

        int feederAmmo = (int) Math.floor(feederBe.getPersistentData().getDouble(TAG_AMMO));

        // Clamp excess if any.
        if (feederAmmo > cap) {
            feederBe.getPersistentData().putDouble(TAG_AMMO, cap);
            feederBe.setChanged();
            feederAmmo = cap;
        }

        int need = cap - feederAmmo;
        if (need <= 0) return;

        // Pull from nearest drums only (BFS), early-exit when filled.
        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        visited.add(feederPos);
        q.add(feederPos);

        while (!q.isEmpty() && need > 0 && visited.size() < MAX_DRUMS) {
            BlockPos p = q.removeFirst();

            for (Direction dir : Direction.values()) {
                BlockPos np = p.relative(dir);
                if (!visited.add(np)) continue;

                if (world.getBlockState(np).getBlock() != CrustyChunksModBlocks.AUTOCANNON_DRUM.get()) continue;

                BlockEntity be = world.getBlockEntity(np);
                if (be == null) continue;

                String t = be.getPersistentData().getString(TAG_AMMO_TYPE);
                if (!t.isEmpty() && !ammoType.equals(t)) continue;

                q.addLast(np);

                if (np.equals(feederPos)) continue;

                int donorAmmo = (int) Math.floor(be.getPersistentData().getDouble(TAG_AMMO));
                if (donorAmmo <= 0) continue;

                int take = Math.min(donorAmmo, need);
                if (take <= 0) continue;

                be.getPersistentData().putDouble(TAG_AMMO, donorAmmo - take);
                be.setChanged();

                feederAmmo += take;
                need -= take;

                if (need <= 0) break;
            }
        }

        if (feederAmmo != (int) Math.floor(feederBe.getPersistentData().getDouble(TAG_AMMO))) {
            feederBe.getPersistentData().putDouble(TAG_AMMO, feederAmmo);
            feederBe.setChanged();
        }
    }
}
