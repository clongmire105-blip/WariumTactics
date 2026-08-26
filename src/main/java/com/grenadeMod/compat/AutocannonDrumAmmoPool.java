package com.grenadeMod.compat;

import com.grenadeMod.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;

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

    public static final String TAG_AMMO = "Ammo";
    public static final String TAG_AMMO_TYPE = "AmmoType";

    // Light autocannon / rotary: 200. Heavy autocannon: 75.
    private static final int CAP_SMALL_AUTOCANNON = 200;
    private static final int CAP_HEAVY_AUTOCANNON = 75;
    private static final int CAP_SMALL_AUTOCANNON_SLAB = 100;
    private static final int CAP_HEAVY_AUTOCANNON_SLAB = 40;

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

    String ammoType = resolveAmmoType(world, feederPos, feederBe);
    if (ammoType.isEmpty()) return;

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

        String ammoType = resolveAmmoType(world, feederPos, feederBe);
        if (ammoType.isEmpty()) return;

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
            if (isAutocannonDrum(world.getBlockState(np))) return np;
        }
        return null;
    }

    public static boolean isAutocannonDrum(BlockState state) {
        return state.getBlock() == CrustyChunksModBlocks.AUTOCANNON_DRUM.get()
                || state.getBlock() == ModBlocks.AUTOCANNON_DRUM_SLAB.get();
    }

    /**
     * Warium's fire procedures compare the feeder block by identity. Mixins use
     * this view only during those scans so the slab remains a slab everywhere else.
     */
    public static BlockState asNativeDrumForWarium(BlockState state) {
        if (state.getBlock() == ModBlocks.AUTOCANNON_DRUM_SLAB.get()) {
            return CrustyChunksModBlocks.AUTOCANNON_DRUM.get().defaultBlockState();
        }
        return state;
    }

    public static int slabCapacityForAmmoType(String ammoType) {
        return ammoType != null && ammoType.startsWith("Small")
                ? CAP_SMALL_AUTOCANNON_SLAB
                : CAP_HEAVY_AUTOCANNON_SLAB;
    }

    public static int slabCapacityForAmmoType(String ammoType, BlockState state) {
        return state.hasProperty(SlabBlock.TYPE) && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                ? nativeCapacityForAmmoType(ammoType)
                : slabCapacityForAmmoType(ammoType);
    }

    /**
     * A paired slab drum is a complete Warium drum, so it uses Warium's exact
     * capacity rather than two rounded half-drum capacities.
     */
    private static int nativeCapacityForAmmoType(String ammoType) {
        return ammoType != null && ammoType.startsWith("Small")
                ? CAP_SMALL_AUTOCANNON
                : CAP_HEAVY_AUTOCANNON;
    }

    /**
     * Enforces the physical capacity of a slab drum after any external reload
     * path, including Warium procedures that write its persistent NBT directly.
     */
    public static void clampSlabDrum(LevelAccessor world, BlockPos pos) {
        if (world == null || world.isClientSide()
                || world.getBlockState(pos).getBlock() != ModBlocks.AUTOCANNON_DRUM_SLAB.get()) {
            return;
        }

        BlockEntity blockEntity = world.getBlockEntity(pos);
        if (blockEntity == null) return;

        String ammoType = blockEntity.getPersistentData().getString(TAG_AMMO_TYPE);
        int capacity = slabCapacityForAmmoType(ammoType, world.getBlockState(pos));
        double ammo = blockEntity.getPersistentData().getDouble(TAG_AMMO);
        if (ammo > capacity) {
            blockEntity.getPersistentData().putDouble(TAG_AMMO, capacity);
            blockEntity.setChanged();
        }
    }

    private static int capacityForDrum(
            LevelAccessor world, BlockPos drumPos, String ammoType, int nativeCapacity) {
        return world.getBlockState(drumPos).getBlock() == ModBlocks.AUTOCANNON_DRUM_SLAB.get()
                ? slabCapacityForAmmoType(ammoType, world.getBlockState(drumPos))
                : nativeCapacity;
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
     * A completely drained feeder can lose its AmmoType while a connected
     * reservoir still has ammunition. Adopt the nearest live reservoir type so
     * the network can recover instead of remaining permanently disconnected.
     */
    private static String resolveAmmoType(LevelAccessor world, BlockPos feederPos, BlockEntity feederBe) {
        String feederType = feederBe.getPersistentData().getString(TAG_AMMO_TYPE);
        if (feederType != null && !feederType.isEmpty()) {
            return feederType;
        }

        Set<BlockPos> visited = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        visited.add(feederPos);
        queue.add(feederPos);

        while (!queue.isEmpty() && visited.size() < MAX_DRUMS) {
            BlockPos current = queue.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos candidate = current.relative(direction);
                if (!visited.add(candidate)) continue;
                if (!isAutocannonDrum(world.getBlockState(candidate))) continue;

                BlockEntity candidateBe = world.getBlockEntity(candidate);
                if (candidateBe == null) continue;
                queue.addLast(candidate);

                String candidateType = candidateBe.getPersistentData().getString(TAG_AMMO_TYPE);
                double candidateAmmo = candidateBe.getPersistentData().getDouble(TAG_AMMO);
                if (candidateType != null && !candidateType.isEmpty() && candidateAmmo > 0.0D) {
                    feederBe.getPersistentData().putString(TAG_AMMO_TYPE, candidateType);
                    feederBe.setChanged();
                    return candidateType;
                }
            }
        }
        return "";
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

                if (!isAutocannonDrum(world.getBlockState(np))) continue;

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
            int space = capacityForDrum(world, toPos, ammoType, cap) - toAmmo;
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

        int feederCapacity = capacityForDrum(world, feederPos, ammoType, cap);

        // Clamp excess if any.
        if (feederAmmo > feederCapacity) {
            feederBe.getPersistentData().putDouble(TAG_AMMO, feederCapacity);
            feederBe.setChanged();
            feederAmmo = feederCapacity;
        }

        int need = feederCapacity - feederAmmo;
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

                if (!isAutocannonDrum(world.getBlockState(np))) continue;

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
