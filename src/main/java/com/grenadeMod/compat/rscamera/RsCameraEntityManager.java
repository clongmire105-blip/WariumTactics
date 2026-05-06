package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Server-side utility responsible for owning the persistent RS remote camera entities.
 *
 * Refactor goal: one (seat + camera) pair per RS camera block (BlockEntity), not per control card.
 */
public final class RsCameraEntityManager {

    private RsCameraEntityManager() {}

    // --- Camera mount offsets (tweak these to taste) ---
    // All offsets are relative to Vec3.atCenterOf(camPos).
    public static final double EYE_TOP_Y = 0.90D;
    public static final double EYE_BOTTOM_Y = -0.90D;
    public static final double EYE_FRONT_OUT = 0.90D;
    public static final double EYE_FRONT_Y = 0.00D;

    /** Ensure the RS camera block has a valid seat+camera entity pair. Returns the camera entity (server-side). */
    public static RsRemoteCameraEntity ensure(ServerLevel level, BlockPos camPos, ServerPlayer lastInteractingPlayer) {
        if (level == null || camPos == null) return null;

        var be = level.getBlockEntity(camPos);
        if (!(be instanceof RsCameraBlockEntity rbe)) return null;

        // If entities exist, return them.
        RsRemoteCameraEntity existing = rbe.getCameraEntity(level);
        if (existing != null) {
            // Keep anchor and last owner updated (optional)
            try {
                existing.setAnchor(camPos);
                if (lastInteractingPlayer != null) existing.setOwner(lastInteractingPlayer.getUUID());
            } catch (Throwable ignored) {}
            // Re-apply placement (mount mode changes should take effect)
            reposition(level, camPos, existing);
            return existing;
        }

        // Spawn new pair and store UUIDs in the BlockEntity.
        Vec3 eye = computeEye(level, camPos);

        RsCameraAnchorSeatEntity seat = new RsCameraAnchorSeatEntity(ModEntities.RS_CAMERA_SEAT_ENTITY.get(), level);
        seat.setPos(eye.x, eye.y, eye.z);
        level.addFreshEntity(seat);

        RsRemoteCameraEntity camEnt = new RsRemoteCameraEntity(ModEntities.RS_REMOTE_CAMERA_ENTITY.get(), level);
        camEnt.setAnchor(camPos);
        if (lastInteractingPlayer != null) camEnt.setOwner(lastInteractingPlayer.getUUID());
        camEnt.setPos(eye.x, eye.y, eye.z);
        level.addFreshEntity(camEnt);

        try {
            camEnt.startRiding(seat, true);
        } catch (Throwable ignored) {}

        rbe.setEntityUuids(camEnt.getUUID(), seat.getUUID());
        rbe.setChangedAndSync();

        return camEnt;
    }

    /** Reposition an existing camera+seat to match the current mount mode + facing. */
    public static void reposition(ServerLevel level, BlockPos camPos, RsRemoteCameraEntity camEnt) {
        if (level == null || camPos == null || camEnt == null) return;
        Vec3 eye = computeEye(level, camPos);

        // Ensure mounted to our seat; if missing, respawn a seat and mount.
        Entity vehicle = camEnt.getVehicle();
        if (!(vehicle instanceof RsCameraAnchorSeatEntity seat)) {
            RsCameraAnchorSeatEntity newSeat = new RsCameraAnchorSeatEntity(ModEntities.RS_CAMERA_SEAT_ENTITY.get(), level);
            newSeat.setPos(eye.x, eye.y, eye.z);
            level.addFreshEntity(newSeat);
            try { camEnt.startRiding(newSeat, true); } catch (Throwable ignored) {}
            camEnt.setPos(eye.x, eye.y, eye.z);

            // Persist seat UUID onto BE if possible
            var be = level.getBlockEntity(camPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                rbe.setEntityUuids(camEnt.getUUID(), newSeat.getUUID());
                rbe.setChangedAndSync();
            }
        } else {
            try { seat.setPos(eye.x, eye.y, eye.z); } catch (Throwable ignored) {}
            camEnt.setPos(eye.x, eye.y, eye.z);
        }
    }

    /** Compute desired camera eye location based on the camera block's settings. */
    public static Vec3 computeEye(ServerLevel level, BlockPos camPos) {
        Vec3 center = Vec3.atCenterOf(camPos);

        RsCameraBlockEntity.CameraMountMode mode = RsCameraBlockEntity.CameraMountMode.TOP;
        try {
            var be = level.getBlockEntity(camPos);
            if (be instanceof RsCameraBlockEntity rbe) mode = rbe.getMountMode();
        } catch (Throwable ignored) {}

        Direction facing = Direction.NORTH;
        try {
            BlockState st = level.getBlockState(camPos);
            if (st != null && st.hasProperty(RsCameraBlock.FACING)) facing = st.getValue(RsCameraBlock.FACING);
        } catch (Throwable ignored) {}

        return switch (mode) {
            case TOP -> center.add(0.0D, EYE_TOP_Y, 0.0D);
            case BOTTOM -> center.add(0.0D, EYE_BOTTOM_Y, 0.0D);
            case FRONT -> center.add(facing.getStepX() * EYE_FRONT_OUT, EYE_FRONT_Y, facing.getStepZ() * EYE_FRONT_OUT);
        };
    }
}
