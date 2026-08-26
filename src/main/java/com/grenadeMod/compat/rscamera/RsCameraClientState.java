package com.grenadeMod.compat.rscamera;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Client-only view state for the new RS camera system. */
public final class RsCameraClientState {
    private static boolean viewing;
    private static long anchorPosLong;
    private static long controlPosLong;
    private static int cameraEntityId = -1;

    // HUD config is delivered by the server in the start packet (ship-safe), and may be updated live.
    private static int hudColorArgb = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
    private static boolean hudEnabled = true;

    // Stacked "night vision" mode (green TV shader + optional NV potion effect).
    private static boolean nightVisionEnabled;
    private static boolean laserDesignatorCapability;
    private static int laserFrequencyHz = com.grenadeMod.compat.laserdesignator.LaserFrequency.DEFAULT_HZ;
    private static boolean cameraDesignationMode;
    private static String cameraDesignationPointMode = "ANCHOR";
    private static boolean cameraDesignationPointActive;
    private static Vec3 cameraDesignationPoint = Vec3.ZERO;

    // Base orientation = camera block facing.
    //
    // IMPORTANT (Valkyrien Skies):
    // When the LOCAL VIEWER is mounted on a VS ship, VS uses Camera#setupWithShipMounted and applies
    // the ship->world rotation AFTER reading yaw/pitch. In that scenario, baseYaw/basePitch MUST stay
    // in SHIP-LOCAL coordinates (derived directly from the block state). If we convert to world angles
    // there, the ship rotation gets applied twice and the view drifts/flips on rolled ships.
    private static float baseYaw;
    private static float basePitch;

    private static float yawOffset;   // clamped to [-90, +90]
    private static float pitchOffset; // clamped to [-90, +90]

    private static boolean zoomed;

    // Previous camera entity to restore on exit.
    private static Entity prevCameraEntity;
    private static CameraType prevCameraType;

    private RsCameraClientState() {}

    public static boolean isViewing() {
        return viewing;
    }

    public static int getCameraEntityId() {
        return cameraEntityId;
    }

    public static BlockPos getAnchorPos() {
        return viewing ? BlockPos.of(anchorPosLong) : null;
    }


    /** Vehicle control node linked directly to this RS camera block (server-provided; ship-safe). */
    public static BlockPos getControlPos() {
        if (!viewing) return null;
        if (controlPosLong != 0L) return BlockPos.of(controlPosLong);

        // Fallback: if the start packet did not carry a linked control position,
        // read the synchronized value directly from the camera block entity.
        RsCameraBlockEntity rbe = getCameraBlockEntity();
        if (rbe != null) {
            BlockPos linked = rbe.getLinkedControlPos();
            if (linked != null) {
                controlPosLong = linked.asLong();
                return linked;
            }
        }
        return null;
    }

    public static boolean isZoomed() {
        return viewing && zoomed && canUseZoom();
    }

    private static RsCameraBlockEntity getCameraBlockEntity() {
        Minecraft mc = Minecraft.getInstance();
        BlockPos anchor = getAnchorPos();
        if (mc == null || mc.level == null || anchor == null) return null;
        return mc.level.getBlockEntity(anchor) instanceof RsCameraBlockEntity rbe ? rbe : null;
    }

    public static boolean canUseZoom() {
        RsCameraBlockEntity rbe = getCameraBlockEntity();
        return viewing && rbe != null && rbe.hasZoomUpgrade();
    }

    public static boolean canUseNightVision() {
        RsCameraBlockEntity rbe = getCameraBlockEntity();
        return viewing && ((rbe != null && rbe.hasNightVisionUpgrade()) || nightVisionEnabled);
    }

    public static boolean canUseLaserDesignator() {
        RsCameraBlockEntity rbe = getCameraBlockEntity();
        return viewing && ((rbe != null && rbe.hasLaserDesignatorUpgrade()) || laserDesignatorCapability);
    }

    /** Back-compat alias for older callers. */
    public static boolean hasZoomCapability() {
        return canUseZoom();
    }

    /** Back-compat alias for older callers. */
    public static boolean hasNightVisionCapability() {
        return canUseNightVision();
    }

    public static boolean hasLaserDesignatorCapability() {
        return canUseLaserDesignator();
    }

    public static boolean isCameraDesignationModeEnabled() {
        return viewing && cameraDesignationMode && canUseLaserDesignator();
    }

    public static void setCameraDesignationMode(boolean enabled) {
        cameraDesignationMode = enabled && viewing && canUseLaserDesignator();
        if (!cameraDesignationMode) {
            cameraDesignationPointActive = false;
        }
    }

    public static String getCameraDesignationPointMode() {
        return cameraDesignationPointMode;
    }

    public static boolean isCameraDesignationPointActive() {
        return viewing && cameraDesignationPointActive;
    }

    public static Vec3 getCameraDesignationPoint() {
        return cameraDesignationPoint;
    }

    public static void setCameraDesignationPointState(String mode, boolean active, Vec3 point) {
        if (mode != null && !mode.isBlank()) {
            cameraDesignationPointMode = mode;
        }
        cameraDesignationPointActive = active && point != null;
        cameraDesignationPoint = point == null ? Vec3.ZERO : point;
    }

    public static int getHudColorArgb() {
        return hudColorArgb;
    }

    public static boolean isHudEnabled() {
        return hudEnabled;
    }

    public static boolean isNightVisionEnabled() {
        return viewing && nightVisionEnabled && canUseNightVision();
    }

    /** Server-authoritative setting (sent in start packet and live update packet). */
    public static void setNightVisionEnabled(boolean enabled) {
        nightVisionEnabled = enabled && canUseNightVision();
        // If currently viewing, apply the desired post effect immediately (next render tick also enforces it).
        if (viewing) {
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc != null && mc.gameRenderer != null) {
                    // The mixin will keep this effect active every frame; this is just to avoid "needs re-enter".
                    net.minecraft.resources.ResourceLocation rl = enabled
                            ? new net.minecraft.resources.ResourceLocation("wariumtactics", "shaders/post/rs_green_tv.json")
                            : new net.minecraft.resources.ResourceLocation("minecraft", "shaders/post/scan_pincushion.json");
                    mc.gameRenderer.loadEffect(rl);
                }
            } catch (Throwable ignored) {}
        }
    }

    public static void setHudConfig(int argb, boolean enabled) {
        // Force alpha visible if user provided 0 alpha.
        if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);
        hudColorArgb = argb;
        hudEnabled = enabled;
    }

    public static void setUpgradeCapabilities(boolean laserDesignator) {
        laserDesignatorCapability = laserDesignator;
        if (!laserDesignatorCapability) {
            cameraDesignationMode = false;
            cameraDesignationPointActive = false;
        }
    }

    public static int getLaserFrequencyHz() {
        return laserFrequencyHz;
    }

    public static void setLaserFrequencyHz(int frequency) {
        laserFrequencyHz = com.grenadeMod.compat.laserdesignator.LaserFrequency.sanitize(frequency);
    }

    public static void toggleZoom() {
        if (!viewing || !canUseZoom()) {
            zoomed = false;
            return;
        }
        zoomed = !zoomed;
    }

    /** Absolute camera yaw (degrees). */
    public static float getCamYaw() {
        return Mth.wrapDegrees(baseYaw + yawOffset);
    }

    /** Absolute camera pitch (degrees). */
    public static float getCamPitch() {
        // Keep away from +/-90 to avoid singularities / roll flips in downstream camera math.
        // NOTE: pitchOffset is defined in the "avionics" convention:
        //  - mouse UP => +pitchOffset
        //  - mouse DOWN => -pitchOffset
        // Minecraft's pitch is inverted (up is negative), so we subtract the offset here.
        return Mth.clamp(basePitch - pitchOffset, -89.0f, 89.0f);
    }


    /** Current yaw offset from base (degrees, clamped to [-90, +90]). */
    public static float getYawOffset() {
        return yawOffset;
    }

    /** Current pitch offset from base (degrees, clamped to [-90, +90]). */
    public static float getPitchOffset() {
        return pitchOffset;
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

    public static void trackAnchorPointFromWorldEye(Level level, Vec3 eye) {
        if (!isCameraDesignationModeEnabled() || !isCameraDesignationPointActive()) return;
        if (!"ANCHOR".equalsIgnoreCase(cameraDesignationPointMode)) return;
        if (level == null || eye == null || cameraDesignationPoint == null) return;
        if (!viewing) return;

        BlockPos anchorPos = BlockPos.of(anchorPosLong);
        BlockState state = level.getBlockState(anchorPos);
        if (state == null || !state.hasProperty(RsCameraBlock.FACING)) return;
        Direction facing = state.getValue(RsCameraBlock.FACING);

        Vec3 toPoint = cameraDesignationPoint.subtract(eye);
        if (toPoint.lengthSqr() < 1.0E-6D) return;
        Vec3 target = toPoint.normalize();

        Vec3 forward = normalizeOr(renderDirection(level, anchorPos,
                new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ())),
                new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ()));
        Vec3 up = normalizeOr(renderDirection(level, anchorPos, new Vec3(0.0D, 1.0D, 0.0D)), new Vec3(0.0D, 1.0D, 0.0D));
        Vec3 right = normalizeOr(forward.cross(up), fallbackRight(facing));
        up = normalizeOr(right.cross(forward), up);

        double f = target.dot(forward);
        double r = target.dot(right);
        double u = target.dot(up);
        double horizontal = Math.sqrt(f * f + r * r);

        float targetYawOffset = (float) Math.toDegrees(Math.atan2(r, f));
        float targetPitchOffset = (float) Math.toDegrees(Math.atan2(u, horizontal));
        yawOffset = Mth.clamp(Mth.wrapDegrees(targetYawOffset), -90.0F, 90.0F);
        pitchOffset = Mth.clamp(targetPitchOffset, -90.0F, 90.0F);
    }

    /**
     * Recompute base yaw/pitch while viewing.
     *
     * Important VS rule:
     * - The clamp origin is always the RS camera block's own FACING.
     * - If VS is going to render the camera through IVSCamera#setupWithShipMounted, the entity yaw/pitch
     *   must stay in the CAMERA SHIP'S local coordinate frame because VS applies that ship's render
     *   transform afterwards. Converting to world yaw in that path applies the camera ship rotation twice.
     * - If VS is not using the mounted-camera path, the entity yaw/pitch must be world/render-space yaw
     *   because vanilla Camera#setup will consume it directly.
     *
     * The player/seat ship is never used as the clamp basis; it is only used to determine which render
     * coordinate frame Minecraft/VS will consume this frame.
     */
    public static void refreshBaseYaw(net.minecraft.world.level.Level level) {
        if (!viewing || level == null) return;
        BlockPos anchorPos = BlockPos.of(anchorPosLong);

        BlockState state = level.getBlockState(anchorPos);
        if (state == null || !state.hasProperty(RsCameraBlock.FACING)) return;
        Direction d = state.getValue(RsCameraBlock.FACING);

        float localBaseYaw = d.toYRot();
        float localBasePitch = 0.0f;

        if (shouldUseCameraShipLocalAngles(level, anchorPos)) {
            baseYaw = Mth.wrapDegrees(localBaseYaw);
            basePitch = localBasePitch;
            return;
        }

        float newBaseYaw = localBaseYaw;
        float newBasePitch = localBasePitch;

        try {
            // Vanilla/non-mounted render path: resolve the CAMERA block's facing into world-render space.
            // This keeps a camera mounted on a moving VS ship correct when the local viewer is not going
            // through VS's mounted-camera wrapper.
            net.minecraft.world.phys.Vec3 v = renderDirection(level, anchorPos,
                    new net.minecraft.world.phys.Vec3(d.getStepX(), d.getStepY(), d.getStepZ()));
            double len2 = v.lengthSqr();
            if (Double.isFinite(len2) && len2 > 1.0e-8D) {
                double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
                newBaseYaw = (float) (Math.atan2(-v.x, v.z) * (180.0 / Math.PI));
                newBasePitch = (float) (Math.atan2(-v.y, horiz) * (180.0 / Math.PI));
            }
        } catch (Throwable ignored) {}

        baseYaw = Mth.wrapDegrees(newBaseYaw);
        basePitch = Mth.clamp(newBasePitch, -89.0f, 89.0f);
    }

    private static Vec3 renderDirection(net.minecraft.world.level.Level level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;
        try {
            if (net.minecraftforge.fml.ModList.get().isLoaded("valkyrienskies")) {
                Vec3 transformed = com.grenadeMod.compat.client.ValkyrienSkiesClientHelper.toWorldRenderDirection(level, anchorPos, localDirection);
                if (transformed != null && transformed.lengthSqr() > 1.0E-8D) return transformed;
            }
        } catch (Throwable ignored) {
        }
        return localDirection;
    }

    private static Vec3 normalizeOr(Vec3 value, Vec3 fallback) {
        if (value == null || value.lengthSqr() < 1.0E-8D) return fallback;
        return value.normalize();
    }

    private static Vec3 fallbackRight(Direction facing) {
        return switch (facing) {
            case NORTH -> new Vec3(1.0D, 0.0D, 0.0D);
            case SOUTH -> new Vec3(-1.0D, 0.0D, 0.0D);
            case EAST -> new Vec3(0.0D, 0.0D, 1.0D);
            case WEST -> new Vec3(0.0D, 0.0D, -1.0D);
            default -> new Vec3(1.0D, 0.0D, 0.0D);
        };
    }

    private static boolean shouldUseCameraShipLocalAngles(net.minecraft.world.level.Level level, BlockPos anchorPos) {
        try {
            if (!net.minecraftforge.fml.ModList.get().isLoaded("valkyrienskies")) return false;

            // A camera block on a loaded ship always has a ship-local yaw basis. Do not
            // decide this from a transient remote-camera mount query: that query can
            // alternate around VS setup frames, causing the view to flip between local
            // and world yaw every rendered frame.
            return com.grenadeMod.compat.client.ValkyrienSkiesClientHelper
                    .getLoadedShipManagingPos(level, anchorPos) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Called client-side when the server authoritatively starts viewing. */
    public static void startViewing(BlockPos anchorPos, int camEntityId, BlockPos controlPos, int hudArgb, boolean hudEnabled, boolean nightVision,
                                    boolean laserDesignator, int laserFrequency) {
        Minecraft mc = Minecraft.getInstance();

        // Save the real pre-RS camera BEFORE enabling viewing.
        // v2 enables a Minecraft#getCameraEntity() mixin that returns the RS camera while viewing;
        // if we flip viewing first, this snapshot can accidentally save the remote camera entity.
        // Then stopViewing() restores the wrong entity and the player camera remains broken after exit.
        if (!viewing) {
            prevCameraEntity = mc == null ? null : mc.getCameraEntity();
            prevCameraType = mc == null ? null : mc.options.getCameraType();
        }
        if (mc != null) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }

        viewing = true;
        anchorPosLong = anchorPos == null ? 0L : anchorPos.asLong();
        cameraEntityId = camEntityId;

        controlPosLong = controlPos == null ? 0L : controlPos.asLong();

        setHudConfig(hudArgb, hudEnabled);
        setUpgradeCapabilities(laserDesignator);
        setLaserFrequencyHz(laserFrequency);
        setNightVisionEnabled(nightVision);

        yawOffset = 0f;
        pitchOffset = 0f;
        zoomed = false;
        cameraDesignationMode = false;
        cameraDesignationPointMode = "ANCHOR";
        cameraDesignationPointActive = false;
        cameraDesignationPoint = Vec3.ZERO;

        baseYaw = 0f;
        basePitch = 0f;
        if (mc != null && mc.level != null && anchorPos != null) {
            refreshBaseYaw(mc.level);
        }
    }

    /** Called client-side when the server authoritatively stops viewing. */
    public static void stopViewing() {
        Minecraft mc = Minecraft.getInstance();

        // Disable all RS overrides BEFORE calling Minecraft#setCameraEntity(...).
        // RsCameraPreventCameraResetMixin blocks non-RS camera changes while viewing is true.
        clearLocalStateOnly();

        // Normal RS camera exit should always return control to the local player. This is also safer
        // across disconnect/rejoin because prevCameraEntity may point at an entity from an old ClientLevel.
        if (mc != null && mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        if (mc != null && prevCameraType != null) {
            mc.options.setCameraType(prevCameraType);
        }
        prevCameraEntity = null;
        prevCameraType = null;
    }

    /**
     * Hard client-only cleanup used during disconnect, world unload, or login recovery.
     * It intentionally does not rely on any old-world entity reference.
     */
    public static void forceResetForDisconnectOrWorldChange() {
        Minecraft mc = Minecraft.getInstance();
        clearLocalStateOnly();
        prevCameraEntity = null;
        if (mc != null && prevCameraType != null) {
            try {
                mc.options.setCameraType(prevCameraType);
            } catch (Throwable ignored) {}
        }
        prevCameraType = null;
        if (mc != null && mc.player != null) {
            try {
                mc.setCameraEntity(mc.player);
            } catch (Throwable ignored) {}
        }
    }

    private static void clearLocalStateOnly() {
        com.grenadeMod.compat.laserdesignator.FriendlyPaintClientState.clearRemote();
        viewing = false;
        anchorPosLong = 0L;
        cameraEntityId = -1;
        controlPosLong = 0L;
        yawOffset = 0f;
        pitchOffset = 0f;
        zoomed = false;
        baseYaw = 0f;
        basePitch = 0f;

        // Reset HUD to defaults.
        hudColorArgb = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
        hudEnabled = true;
        nightVisionEnabled = false;
        laserDesignatorCapability = false;
        laserFrequencyHz = com.grenadeMod.compat.laserdesignator.LaserFrequency.DEFAULT_HZ;
        cameraDesignationMode = false;
        cameraDesignationPointMode = "ANCHOR";
        cameraDesignationPointActive = false;
        cameraDesignationPoint = Vec3.ZERO;
    }
}
