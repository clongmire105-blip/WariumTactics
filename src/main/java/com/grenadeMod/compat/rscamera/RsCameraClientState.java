package com.grenadeMod.compat.rscamera;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/** Client-only view state for the new RS camera system. */
public final class RsCameraClientState {
    private static boolean viewing;
    private static long anchorPosLong;

    // Base orientation = camera block facing (yaw). Pitch base is 0 (horizontal).
    private static float baseYaw;
    private static float yawOffset;   // clamped to [-90, +90]
    private static float pitchOffset; // clamped to [-90, +90]

    private static boolean zoomed;

    private RsCameraClientState() {}

    public static boolean isViewing() {
        return viewing;
    }

    public static BlockPos getAnchorPos() {
        return viewing ? BlockPos.of(anchorPosLong) : null;
    }

    /** Absolute camera yaw (degrees). */
    public static float getCamYaw() {
        return Mth.wrapDegrees(baseYaw + yawOffset);
    }

public static boolean isZoomed() {
    return viewing && zoomed;
}

public static void toggleZoom() {
    if (!viewing) return;
    zoomed = !zoomed;
}


    /** Absolute camera pitch (degrees). */
    public static float getCamPitch() {
        return Mth.clamp(pitchOffset, -89.0f, 89.0f);
    }

    /**
     * Apply mouse-driven deltas (in degrees) to the camera view.
     * Requirements:
     * - Yaw: 180° total left/right relative to camera forward (±90).
     * - Pitch: 180° total up/down (±90).
     */
    public static void applyMouseDelta(float yawDeltaDeg, float pitchDeltaDeg) {
        if (!viewing) return;

        yawOffset = Mth.clamp(yawOffset + yawDeltaDeg, -90.0f, 90.0f);
        pitchOffset = Mth.clamp(pitchOffset + pitchDeltaDeg, -90.0f, 90.0f);
    }

    

/**
 * Recompute base yaw while viewing.
 *
 * On VS ships:
 *  - If the viewer is NOT on a ship, base yaw should be in world-space (ship rotation applied).
 *  - If the viewer IS on a ship, base yaw should remain in shipyard-space (no extra transform),
 *    because the viewer's render space is already ship-relative.
 */
public static void refreshBaseYaw(net.minecraft.world.level.Level level, boolean viewerOnShip) {
    if (!viewing) return;
    if (level == null) return;
    BlockPos anchorPos = BlockPos.of(anchorPosLong);
    if (anchorPos == null) return;

    BlockState state = level.getBlockState(anchorPos);
    if (state == null || !state.hasProperty(RsCameraBlock.FACING)) return;
    Direction d = state.getValue(RsCameraBlock.FACING);

    // Default (non-VS or viewer on ship): static shipyard/world yaw from block facing.
    float newBaseYaw = d.toYRot();

    // If VS is present AND viewer is not on ship, apply ship rotation by transforming a forward vector to world.
    try {
        // Use direct VS helper via our compat wrapper (VS is a compile-time dependency in your workspace).
        if (!viewerOnShip && net.minecraftforge.fml.ModList.get().isLoaded("valkyrienskies")) {
            net.minecraft.world.phys.Vec3 centerSY = net.minecraft.world.phys.Vec3.atCenterOf(anchorPos);
            net.minecraft.world.phys.Vec3 fwdSY = centerSY.add(d.getStepX(), d.getStepY(), d.getStepZ());

            net.minecraft.world.phys.Vec3 centerW = com.grenadeMod.compat.ValkyrienSkiesHelper.toWorldCoordinates(level, centerSY);
            net.minecraft.world.phys.Vec3 fwdW = com.grenadeMod.compat.ValkyrienSkiesHelper.toWorldCoordinates(level, fwdSY);

            net.minecraft.world.phys.Vec3 v = fwdW.subtract(centerW);
            // Minecraft yaw: 0 = south (+Z). Use atan2(-x, z).
            newBaseYaw = (float) (Math.atan2(-v.x, v.z) * (180.0 / Math.PI));
        }
    } catch (Throwable ignored) {
        // If anything goes sideways, fall back to static facing yaw.
    }

    baseYaw = net.minecraft.util.Mth.wrapDegrees(newBaseYaw);
}
public static void startViewing(BlockPos anchorPos) {
        viewing = true;
        anchorPosLong = anchorPos == null ? 0L : anchorPos.asLong();

        baseYaw = 0f;
        yawOffset = 0f;
        pitchOffset = 0f;
        zoomed = false;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && anchorPos != null) {
            BlockState state = mc.level.getBlockState(anchorPos);
            if (state != null && state.hasProperty(RsCameraBlock.FACING)) {
                Direction d = state.getValue(RsCameraBlock.FACING);
                baseYaw = d.toYRot();
            } else if (mc.player != null) {
                // Fallback: current player view yaw if the blockstate is unavailable.
                baseYaw = mc.player.getYRot();
            }
        } else if (mc.player != null) {
            baseYaw = mc.player.getYRot();
        }
    }

    public static void stopViewing() {
        viewing = false;
        anchorPosLong = 0L;
        baseYaw = 0f;
        yawOffset = 0f;
        pitchOffset = 0f;
        zoomed = false;
    }
}
