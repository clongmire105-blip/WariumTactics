package com.grenadeMod.compat.turret;

import net.mcreator.valkyrienwarium.ships.GravityInducedShips;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Shared server-side helper for WariumVS turret gravity/zero-gravity support. */
public final class TurretGravityRuntime {
    public static final String GRAVITY_KEY = "WariumTacticsTurretGravity";

    private TurretGravityRuntime() {}

    public static double sanitize(double gravity) {
        if (Double.isNaN(gravity) || Double.isInfinite(gravity)) return 1.0D;
        return Math.max(0.0D, Math.min(2.0D, gravity));
    }

    public static double getStoredOrLiveGravity(Level level, BlockPos shaftPos) {
        BlockEntity be = level.getBlockEntity(shaftPos);
        if (be != null && be.getPersistentData().contains(GRAVITY_KEY)) {
            return sanitize(be.getPersistentData().getDouble(GRAVITY_KEY));
        }
        return getLiveGravity(level, shaftPos);
    }

    public static double getLiveGravity(Level level, BlockPos pos) {
        try {
            GravityInducedShips inst = GravityInducedShips.get(level, pos);
            if (inst == null) return 1.0D;
            Number g = inst.getGravity();
            return g != null ? sanitize(g.doubleValue()) : 1.0D;
        } catch (Throwable ignored) {
            return 1.0D;
        }
    }

    public static void setStoredGravityAndApply(Level level, BlockPos shaftPos, double gravity) {
        double g = sanitize(gravity);
        BlockEntity be = level.getBlockEntity(shaftPos);
        if (be != null) {
            be.getPersistentData().putDouble(GRAVITY_KEY, g);
            be.setChanged();
            level.sendBlockUpdated(shaftPos, level.getBlockState(shaftPos), level.getBlockState(shaftPos), 3);
        }
        applyGravityFromShaft(level, shaftPos, g);
    }

    public static void applyStoredGravityFromShaft(LevelAccessor world, double x, double y, double z) {
        if (!(world instanceof Level level) || level.isClientSide()) return;
        BlockPos shaftPos = BlockPos.containing(x, y, z);
        BlockEntity be = level.getBlockEntity(shaftPos);
        if (be == null) return;
        CompoundTag tag = be.getPersistentData();
        if (!tag.contains(GRAVITY_KEY)) return;
        applyGravityFromShaft(level, shaftPos, sanitize(tag.getDouble(GRAVITY_KEY)));
    }

    public static void applyGravityFromShaft(Level level, BlockPos shaftPos, double gravity) {
        if (!(level instanceof ServerLevel)) return;
        double g = sanitize(gravity);

        applyGravityAt(level, shaftPos, g);

        BlockEntity be = level.getBlockEntity(shaftPos);
        if (be == null) return;
        CompoundTag tag = be.getPersistentData();

        applyTaggedPosition(level, tag, "ControlX", "ControlY", "ControlZ", g);
        applyTaggedPosition(level, tag, "BearingX", "BearingY", "BearingZ", g);
    }

    private static void applyTaggedPosition(Level level, CompoundTag tag, String xKey, String yKey, String zKey, double gravity) {
        if (!tag.contains(xKey) || !tag.contains(yKey) || !tag.contains(zKey)) return;
        double x = tag.getDouble(xKey);
        double y = tag.getDouble(yKey);
        double z = tag.getDouble(zKey);
        if (x == 0.0D && y == 0.0D && z == 0.0D) return;
        applyGravityAt(level, BlockPos.containing(x, y, z), gravity);
    }

    private static void applyGravityAt(Level level, BlockPos pos, double gravity) {
        try {
            GravityInducedShips inst = GravityInducedShips.get(level, pos);
            if (inst != null) {
                inst.setGravity(Double.valueOf(sanitize(gravity)));
            }
        } catch (Throwable ignored) {
        }
    }
}
