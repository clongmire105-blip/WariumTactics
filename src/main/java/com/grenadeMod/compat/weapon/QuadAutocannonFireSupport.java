package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import com.grenadeMod.ModBlocks;
import net.mcreator.crustychunks.procedures.LACFireScriptProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the twin gun on Warium's stock LAC code path while expanding its one
 * stock shot into the currently connected top/bottom barrel lanes.
 */
public final class QuadAutocannonFireSupport {
    private static final int DRUM_CAPACITY = 200;
    private static final int MAX_BARREL_SECTIONS = 6;
    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_TYPE = "AmmoType";
    private static final ThreadLocal<VolleyContext> ACTIVE_VOLLEY = new ThreadLocal<>();
    private static final Direction[] WARIUM_FEEDER_ORDER = {
            Direction.UP, Direction.DOWN, Direction.SOUTH,
            Direction.NORTH, Direction.EAST, Direction.WEST
    };

    private QuadAutocannonFireSupport() {
    }

    public static void tick(ServerLevel level, BlockPos cannonPos, BlockState state) {
        AutocannonDrumAmmoPool.refillFeeder(
                level, cannonPos.getX(), cannonPos.getY(), cannonPos.getZ(), DRUM_CAPACITY);

        BlockPos feederPos = findFeeder(level, cannonPos);
        boolean powered = level.hasNeighborSignal(cannonPos);

        if (!powered) {
            LACFireScriptProcedure.execute(
                    level, cannonPos.getX(), cannonPos.getY(), cannonPos.getZ(), state);
            return;
        }

        Direction facing = state.getValue(DirectionalSlabBlock.FACING);
        List<BarrelLane> lanes = state.hasProperty(DirectionalVerticalSlabBlock.TYPE)
                ? findConnectedVerticalLanes(
                        level, cannonPos, facing, state.getValue(DirectionalVerticalSlabBlock.TYPE))
                : findConnectedHorizontalLanes(level, cannonPos, facing, state.getValue(SlabBlock.TYPE));
        if (lanes.isEmpty() || !canFireVolley(level, feederPos, lanes.size())) {
            return;
        }

        VolleyContext context = new VolleyContext(
                cannonPos,
                facing,
                feederPos,
                lanes,
                lanes.stream().mapToInt(BarrelLane::sections).max().orElse(1));
        ACTIVE_VOLLEY.set(context);
        try {
            LACFireScriptProcedure.execute(
                    level, cannonPos.getX(), cannonPos.getY(), cannonPos.getZ(), state);
        } finally {
            ACTIVE_VOLLEY.remove();
            if (context.projectileSpawned) {
                consumeAdditionalRounds(level, context.feederPos, context.lanes.size() - 1);
            }
        }
    }

    /**
     * Called by the LAC mixin at Warium's projectile insertion point.
     */
    public static boolean addFreshEntity(ServerLevel level, Entity entity) {
        VolleyContext context = ACTIVE_VOLLEY.get();
        if (context == null || !(entity instanceof Projectile projectile)) {
            return level.addFreshEntity(entity);
        }

        Vec3 nativeMovement = projectile.getDeltaMovement();
        BarrelLane firstLane = context.lanes.get(0);
        prepareProjectile(projectile, context, firstLane, nativeMovement);
        boolean added = level.addFreshEntity(projectile);
        if (!added) {
            return false;
        }

        context.projectileSpawned = true;
        for (int i = 1; i < context.lanes.size(); i++) {
            Projectile copy = copyProjectile(level, projectile);
            if (copy == null) {
                continue;
            }
            prepareProjectile(copy, context, context.lanes.get(i), nativeMovement);
            level.addFreshEntity(copy);
        }
        return true;
    }

    private static boolean canFireVolley(ServerLevel level, BlockPos feederPos, int rounds) {
        if (feederPos == null) {
            return false;
        }
        BlockEntity feeder = level.getBlockEntity(feederPos);
        if (feeder == null) {
            return false;
        }
        CompoundTag tag = feeder.getPersistentData();
        String ammoType = tag.getString(TAG_AMMO_TYPE);
        if (!"Small".equals(ammoType) && !"SmallHE".equals(ammoType)) {
            return false;
        }
        return Math.floor(tag.getDouble(TAG_AMMO)) >= rounds;
    }

    private static void consumeAdditionalRounds(ServerLevel level, BlockPos feederPos, int amount) {
        if (feederPos == null || amount <= 0) {
            return;
        }
        BlockEntity feeder = level.getBlockEntity(feederPos);
        if (feeder == null) {
            return;
        }
        CompoundTag tag = feeder.getPersistentData();
        tag.putDouble(TAG_AMMO, Math.max(0.0D, tag.getDouble(TAG_AMMO) - amount));
        feeder.setChanged();
    }

    private static BlockPos findFeeder(ServerLevel level, BlockPos cannonPos) {
        for (Direction direction : WARIUM_FEEDER_ORDER) {
            BlockPos candidate = cannonPos.relative(direction);
            if (AutocannonDrumAmmoPool.isAutocannonDrum(level.getBlockState(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    private static List<BarrelLane> findConnectedHorizontalLanes(
            ServerLevel level, BlockPos cannonPos, Direction facing, SlabType cannonType) {
        List<BarrelLane> lanes = new ArrayList<>(4);
        Direction right = facing.getClockWise();
        Vec3 lateral = new Vec3(right.getStepX(), 0.0D, right.getStepZ()).scale(0.25D);

        if (cannonType != SlabType.TOP) {
            int sections = countConnectedSections(level, cannonPos, facing, SlabType.BOTTOM);
            if (sections > 0) {
                lanes.add(new BarrelLane(lateral.scale(-1.0D).add(0.0D, -0.25D, 0.0D), sections));
                lanes.add(new BarrelLane(lateral.add(0.0D, -0.25D, 0.0D), sections));
            }
        }

        if (cannonType != SlabType.BOTTOM) {
            int sections = countConnectedSections(level, cannonPos, facing, SlabType.TOP);
            if (sections > 0) {
                lanes.add(new BarrelLane(lateral.scale(-1.0D).add(0.0D, 0.25D, 0.0D), sections));
                lanes.add(new BarrelLane(lateral.add(0.0D, 0.25D, 0.0D), sections));
            }
        }

        return lanes;
    }

    private static List<BarrelLane> findConnectedVerticalLanes(
            ServerLevel level, BlockPos cannonPos, Direction facing, VerticalSlabType cannonType) {
        List<BarrelLane> lanes = new ArrayList<>(4);
        Direction right = facing.getClockWise();
        Vec3 lateral = new Vec3(right.getStepX(), 0.0D, right.getStepZ()).scale(0.25D);

        if (cannonType != VerticalSlabType.RIGHT) {
            int sections = countConnectedVerticalSections(level, cannonPos, facing, VerticalSlabType.LEFT);
            if (sections > 0) {
                lanes.add(new BarrelLane(lateral.scale(-1.0D).add(0.0D, -0.25D, 0.0D), sections));
                lanes.add(new BarrelLane(lateral.scale(-1.0D).add(0.0D, 0.25D, 0.0D), sections));
            }
        }

        if (cannonType != VerticalSlabType.LEFT) {
            int sections = countConnectedVerticalSections(level, cannonPos, facing, VerticalSlabType.RIGHT);
            if (sections > 0) {
                lanes.add(new BarrelLane(lateral.add(0.0D, -0.25D, 0.0D), sections));
                lanes.add(new BarrelLane(lateral.add(0.0D, 0.25D, 0.0D), sections));
            }
        }

        return lanes;
    }

    private static int countConnectedSections(
            ServerLevel level, BlockPos cannonPos, Direction facing, SlabType requiredHalf) {
        int sections = 0;
        for (int distance = 1; distance <= MAX_BARREL_SECTIONS; distance++) {
            BlockState barrel = level.getBlockState(cannonPos.relative(facing, distance));
            if ((barrel.getBlock() != ModBlocks.DOUBLE_AUTOCANNON_BARREL_SLAB.get()
                    && barrel.getBlock() != ModBlocks.ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB.get())
                    || !barrel.hasProperty(DirectionalSlabBlock.FACING)
                    || barrel.getValue(DirectionalSlabBlock.FACING) != facing
                    || !barrel.hasProperty(SlabBlock.TYPE)) {
                break;
            }

            SlabType barrelType = barrel.getValue(SlabBlock.TYPE);
            if (barrelType != SlabType.DOUBLE && barrelType != requiredHalf) {
                break;
            }
            sections++;
        }
        return sections;
    }

    private static int countConnectedVerticalSections(
            ServerLevel level, BlockPos cannonPos, Direction facing, VerticalSlabType requiredHalf) {
        int sections = 0;
        for (int distance = 1; distance <= MAX_BARREL_SECTIONS; distance++) {
            BlockState barrel = level.getBlockState(cannonPos.relative(facing, distance));
            if ((barrel.getBlock() != ModBlocks.VERTICAL_DOUBLE_AUTOCANNON_BARREL_SLAB.get()
                    && barrel.getBlock() != ModBlocks.VERTICAL_ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB.get())
                    || !barrel.hasProperty(DirectionalVerticalSlabBlock.FACING)
                    || barrel.getValue(DirectionalVerticalSlabBlock.FACING) != facing
                    || !barrel.hasProperty(DirectionalVerticalSlabBlock.TYPE)) {
                break;
            }

            VerticalSlabType barrelType = barrel.getValue(DirectionalVerticalSlabBlock.TYPE);
            if (barrelType != VerticalSlabType.DOUBLE && barrelType != requiredHalf) {
                break;
            }
            sections++;
        }
        return sections;
    }

    private static Projectile copyProjectile(ServerLevel level, Projectile source) {
        EntityType<?> type = source.getType();
        Entity created = type.create(level);
        if (!(created instanceof Projectile copy)) {
            return null;
        }

        copy.setOwner(source.getOwner());
        copy.setDeltaMovement(source.getDeltaMovement());
        copy.setYRot(source.getYRot());
        copy.setXRot(source.getXRot());
        copy.yRotO = source.yRotO;
        copy.xRotO = source.xRotO;

        if (source instanceof AbstractArrow sourceArrow && copy instanceof AbstractArrow copyArrow) {
            copyArrow.setBaseDamage(sourceArrow.getBaseDamage());
            copyArrow.setKnockback(sourceArrow.getKnockback());
            copyArrow.setCritArrow(sourceArrow.isCritArrow());
            copyArrow.setPierceLevel(sourceArrow.getPierceLevel());
            if (sourceArrow.isOnFire()) {
                copyArrow.setSecondsOnFire(1);
            }
        }
        return copy;
    }

    private static void prepareProjectile(
            Projectile projectile, VolleyContext context, BarrelLane lane, Vec3 nativeMovement) {
        Vec3 center = Vec3.atCenterOf(context.cannonPos);
        Vec3 muzzle = center.add(
                context.facing.getStepX() * (1.5D + lane.sections),
                0.0D,
                context.facing.getStepZ() * (1.5D + lane.sections));
        muzzle = muzzle.add(lane.offset);
        projectile.setPos(muzzle.x, muzzle.y, muzzle.z);

        double sourceSpeed = nativeMovement.length();
        if (sourceSpeed > 1.0E-7D) {
            double nativeVelocityFactor = 5.0D + context.nativeSections / 1.5D;
            double laneVelocityFactor = 5.0D + lane.sections / 1.5D;
            projectile.setDeltaMovement(nativeMovement.scale(laneVelocityFactor / nativeVelocityFactor));
        }
    }

    private record BarrelLane(Vec3 offset, int sections) {
    }

    private static final class VolleyContext {
        private final BlockPos cannonPos;
        private final Direction facing;
        private final BlockPos feederPos;
        private final List<BarrelLane> lanes;
        private final int nativeSections;
        private boolean projectileSpawned;

        private VolleyContext(
                BlockPos cannonPos,
                Direction facing,
                BlockPos feederPos,
                List<BarrelLane> lanes,
                int nativeSections) {
            this.cannonPos = cannonPos;
            this.facing = facing;
            this.feederPos = feederPos;
            this.lanes = lanes;
            this.nativeSections = nativeSections;
        }
    }
}
