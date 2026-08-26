package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

public final class TvMissileClientState {
    private static boolean viewing;
    private static int missileEntityId = -1;
    private static int cameraEntityId = -1;
    private static float yaw;
    private static float pitch;
    private static Entity prevCameraEntity;
    private static int spawnGraceTicks;
    private static boolean postEffectNeedsApply;
    private static int postEffectRetryCooldown;
    /**
     * True when the server knows this TV view was started from a VS/vehicle seat.
     * In that case the client should not trust the real tracked camera entity for
     * rendering, because VS transforms can leave it pinned to the launching ship/seat.
     */
    private static boolean forceServerPoseCamera;

    // Server-sent camera pose fallback. Vanilla entity tracking can stop sending
    // the invisible camera entity once the missile is outside the player body
    // tracking radius, even though RPL is keeping the chunks ticking. These fields
    // let the client keep a local camera proxy at the server-authoritative pose.
    private static double serverCameraX;
    private static double serverCameraY;
    private static double serverCameraZ;
    private static float serverCameraYaw;
    private static float serverCameraPitch;
    private static int serverPoseFreshTicks;
    private static int fuelPercent;
    private static boolean showsFuel;
    private static int steeringInputGraceTicks;
    private static TvMissileCameraEntity localCameraProxy;
    private static Level localCameraProxyLevel;
    private static boolean localCameraProxyInitialized;

    /**
     * Pose packets arrive at normal server tick rate. They are only a fallback for
     * when vanilla stops tracking the real invisible camera entity. Smooth the
     * fallback proxy locally so remote TV view does not look like a 20 Hz slideshow.
     */
    public static final float TV_CAMERA_PROXY_POSITION_LERP = 0.55F;
    public static final float TV_CAMERA_PROXY_ROTATION_LERP = 0.50F;

    /** Number of client ticks to draw the lightweight static texture after ordnance impact. */
    public static final int TV_STATIC_DISCONNECT_TICKS = 35;
    private static int disconnectStaticTicks;

    /**
     * Client-only visual camera smoothing. The missile itself remains server-authoritative;
     * this only damps tiny tick-to-tick heading corrections so the boresighted TV view
     * does not jitter when the missile is turning.
     *
     * Higher values follow the missile nose more tightly. Lower values are smoother but
     * add more visible lag to the camera. 0.35F is a good starting point.
     */
    public static final float TV_CAMERA_VISUAL_ROTATION_LERP = 0.35F;

    private static float visualYaw;
    private static float visualPitch;

    /**
     * TV missile steering is now a momentary command relative to the missile boresight,
     * not an absolute free-look target. This prevents the missile from continuing to
     * chase an old mouse angle after the visible camera has been locked forward.
     *
     * Tuning knobs:
     * - INPUT_SCALE: lower = softer mouse steering, higher = stronger mouse steering.
     * - MAX_*_OFFSET: maximum command angle away from the missile's current nose.
     * - RECENTER_*: higher = input releases faster after you stop moving the mouse.
     */
    public static final float TV_STEERING_INPUT_SCALE = 0.55F;
    public static final float TV_STEERING_MAX_YAW_OFFSET_DEGREES = 18.0F;
    public static final float TV_STEERING_MAX_PITCH_OFFSET_DEGREES = 14.0F;
    public static final float TV_STEERING_RECENTER_YAW_DEGREES_PER_TICK = 5.0F;
    public static final float TV_STEERING_RECENTER_PITCH_DEGREES_PER_TICK = 4.0F;

    /** Positive yaw offset commands right. Positive pitch offset commands nose-up. */
    private static float yawCommandOffset;
    private static float pitchCommandOffset;

    /** Optimized single-process TV pass followed by Minecraft's required framebuffer blit. */
    private static final ResourceLocation TV_MISSILE_SHADER = new ResourceLocation("wariumtactics", "shaders/post/tv_missile_bits_pincushion.json");
    private static final ResourceLocation TV_STATIC_SHADER = new ResourceLocation("wariumtactics", "shaders/post/tv_static_pincushion.json");
    private static boolean staticPostEffectNeedsApply;
    private static boolean staticPostEffectActive;
    private static int staticPostEffectRetryCooldown;

    private TvMissileClientState() {}

    public static boolean isViewing() {
        return viewing;
    }

    public static int getMissileEntityId() {
        return missileEntityId;
    }

    public static int getCameraEntityId() {
        return cameraEntityId;
    }

    public static boolean isViewingOrdnance(int entityId) {
        return viewing && missileEntityId == entityId;
    }

    public static void applyServerPose(int missileId, int cameraId, double x, double y, double z, float yaw, float pitch, int updatedFuelPercent) {
        if (!viewing) return;
        if (missileEntityId != missileId || cameraEntityId != cameraId) return;
        serverCameraX = x;
        serverCameraY = y;
        serverCameraZ = z;
        serverCameraYaw = Mth.wrapDegrees(yaw);
        serverCameraPitch = Mth.clamp(pitch, -89.0F, 89.0F);
        serverPoseFreshTicks = 10;
        fuelPercent = Mth.clamp(updatedFuelPercent, 0, 100);

        // Do not snap the local camera proxy directly on every network packet.
        // The proxy exists specifically because we lost vanilla tracking, so its
        // pose has to be smoothed client-side between 20 TPS server updates.
        if (localCameraProxy != null && !localCameraProxyInitialized) {
            applyServerPoseTo(localCameraProxy);
            localCameraProxyInitialized = true;
        }
    }

    public static boolean hasRecentServerPose() {
        return viewing && serverPoseFreshTicks > 0;
    }

    public static int getFuelPercent() {
        return Mth.clamp(fuelPercent, 0, 100);
    }

    public static boolean showsFuel() {
        return viewing && showsFuel;
    }

    public static void tickServerPoseFreshness() {
        if (serverPoseFreshTicks > 0) serverPoseFreshTicks--;
    }

    public static double getServerCameraX() {
        return serverCameraX;
    }

    public static double getServerCameraY() {
        return serverCameraY;
    }

    public static double getServerCameraZ() {
        return serverCameraZ;
    }

    public static float getServerCameraYaw() {
        return serverCameraYaw;
    }

    public static float getServerCameraPitch() {
        return serverCameraPitch;
    }

    public static Entity getOrCreateCameraEntity(Minecraft mc) {
        if (!viewing || mc == null || mc.level == null) return null;

        // A camera started while the controller is mounted to a VS ship must never use
        // the tracked camera entity. VS can associate that entity with the launch/seat
        // ship and reinterpret its already-world-space yaw and pitch in the ship frame.
        // The local proxy is deliberately absent from the client level entity list, so
        // it can only be driven by the tracked ordnance nose or the canonical server pose.
        if (forceServerPoseCamera) {
            return getOrCreateLocalPoseProxy(mc, true);
        }

        Entity trackedCamera = mc.level.getEntity(cameraEntityId);
        if (trackedCamera != null && trackedCamera.isAlive()) {
            localCameraProxy = null;
            localCameraProxyLevel = null;
            localCameraProxyInitialized = false;

            // Normal/close-range path: if the missile entity is also tracked client-side,
            // the real invisible camera can tick and follow it smoothly like it did before
            // the long-range pose proxy work.
            if (isLinkedMissileTrackedClientSide(mc.level, trackedCamera) || !hasRecentServerPose()) {
                return trackedCamera;
            }

            // VS seat / ship-grid edge case: the controller can keep receiving the camera
            // entity while the missile entity itself is not present in the client entity
            // list. In that state TvMissileCameraEntity#tick cannot resolve its linked
            // missile, so the tracked camera sits at its old spawn pose and appears detached.
            // Drive that tracked camera directly from the server-authoritative pose packet
            // instead of falling back to the stale client-side camera tick.
            smoothOrSnapServerPoseTo(trackedCamera);
            return trackedCamera;
        }

        // Only fall back to the local pose-driven proxy after vanilla tracking has
        // actually lost the real invisible camera entity. This keeps close/normal
        // range TV view smooth while still preserving long-range camera view.
        if (hasRecentServerPose()) {
            return getOrCreateLocalPoseProxy(mc, true);
        }

        return null;
    }

    private static Entity getOrCreateLocalPoseProxy(Minecraft mc, boolean allowWithoutServerPose) {
        if (mc == null || mc.level == null) return null;
        if (!allowWithoutServerPose && !hasRecentServerPose()) return null;
        if (localCameraProxy == null || localCameraProxyLevel != mc.level || localCameraProxy.isRemoved()) {
            localCameraProxy = new TvMissileCameraEntity(ModEntities.TV_MISSILE_CAMERA.get(), mc.level);
            localCameraProxy.setId(cameraEntityId);
            localCameraProxy.setLinkedMissileId(missileEntityId);
            localCameraProxy.noPhysics = true;
            localCameraProxy.noCulling = true;
            localCameraProxyLevel = mc.level;
            localCameraProxyInitialized = false;
            if (hasRecentServerPose()) {
                applyServerPoseTo(localCameraProxy);
                localCameraProxyInitialized = true;
            } else if (mc.player != null) {
                // Temporary safe spawn pose. TvMissileClientEvents moves this proxy
                // to the tracked missile nose during the same client tick.
                setCameraPose(localCameraProxy, mc.player.getX(), mc.player.getEyeY(), mc.player.getZ(), yaw, pitch, true);
                localCameraProxyInitialized = true;
            }
        } else if (hasRecentServerPose() && !isMissileTrackedClientSide(mc.level)) {
            smoothOrSnapServerPoseTo(localCameraProxy);
        }
        return localCameraProxy;
    }

    private static boolean isMissileTrackedClientSide(Level level) {
        if (level == null || missileEntityId < 0) return false;
        Entity missile = level.getEntity(missileEntityId);
        return missile != null && missile.isAlive();
    }

    private static boolean isLinkedMissileTrackedClientSide(Level level, Entity camera) {
        if (level == null || camera == null) return false;
        int linkedId = missileEntityId;
        if (camera instanceof TvMissileCameraEntity tvCamera) {
            linkedId = tvCamera.getLinkedMissileId();
        }
        Entity missile = linkedId >= 0 ? level.getEntity(linkedId) : null;
        return missile != null && missile.isAlive();
    }

    public static boolean isLocalCameraProxy(Entity entity) {
        return entity != null && entity == localCameraProxy;
    }

    private static void applyServerPoseTo(Entity camera) {
        setCameraPose(camera, serverCameraX, serverCameraY, serverCameraZ, serverCameraYaw, serverCameraPitch, true);
    }

    public static boolean isForceServerPoseCamera() {
        return viewing && forceServerPoseCamera;
    }

    public static boolean isUsingLocalCameraProxy(Entity entity) {
        return entity != null && entity == localCameraProxy;
    }

    public static void setCameraPose(Entity camera, double x, double y, double z, float yaw, float pitch, boolean snapOldPose) {
        if (camera == null) return;
        if (!snapOldPose) {
            camera.xo = camera.getX();
            camera.yo = camera.getY();
            camera.zo = camera.getZ();
            camera.yRotO = camera.getYRot();
            camera.xRotO = camera.getXRot();
        }
        camera.setPos(x, y, z);
        camera.setYRot(Mth.wrapDegrees(yaw));
        camera.setXRot(Mth.clamp(pitch, -89.0F, 89.0F));
        if (snapOldPose) {
            camera.xo = x;
            camera.yo = y;
            camera.zo = z;
            camera.yRotO = camera.getYRot();
            camera.xRotO = camera.getXRot();
        }
    }

    private static void smoothOrSnapServerPoseTo(Entity camera) {
        if (camera == null) return;

        double dx = serverCameraX - camera.getX();
        double dy = serverCameraY - camera.getY();
        double dz = serverCameraZ - camera.getZ();
        double distanceSqr = dx * dx + dy * dy + dz * dz;

        // If the camera has been left behind by a ship-grid / client-tracking mismatch,
        // do one hard catch-up. After that, blend normally to avoid a 20 TPS packet-step view.
        if (!Double.isFinite(distanceSqr) || distanceSqr > 256.0D) {
            applyServerPoseTo(camera);
            return;
        }

        double x = Mth.lerp(TV_CAMERA_PROXY_POSITION_LERP, camera.getX(), serverCameraX);
        double y = Mth.lerp(TV_CAMERA_PROXY_POSITION_LERP, camera.getY(), serverCameraY);
        double z = Mth.lerp(TV_CAMERA_PROXY_POSITION_LERP, camera.getZ(), serverCameraZ);

        float yawDelta = Mth.wrapDegrees(serverCameraYaw - camera.getYRot());
        float smoothedYaw = Mth.wrapDegrees(camera.getYRot() + yawDelta * TV_CAMERA_PROXY_ROTATION_LERP);
        float smoothedPitch = Mth.clamp(
                camera.getXRot() + (serverCameraPitch - camera.getXRot()) * TV_CAMERA_PROXY_ROTATION_LERP,
                -89.0F,
                89.0F
        );

        setCameraPose(camera, x, y, z, smoothedYaw, smoothedPitch, false);
    }

    public static float getYaw() {
        return yaw;
    }

    public static float getPitch() {
        return pitch;
    }

    public static void startViewing(int missileId, int cameraId, float startYaw, float startPitch) {
        startViewing(missileId, cameraId, startYaw, startPitch, false, true);
    }

    public static void startViewing(int missileId, int cameraId, float startYaw, float startPitch, boolean forcePoseCamera) {
        startViewing(missileId, cameraId, startYaw, startPitch, forcePoseCamera, true);
    }

    public static void startViewing(int missileId, int cameraId, float startYaw, float startPitch,
                                    boolean forcePoseCamera, boolean fuelReadoutEnabled) {
        if (RsCameraClientState.isViewing()) {
            RsCameraClientState.stopViewing();
        }
        Minecraft mc = Minecraft.getInstance();
        if (!viewing) {
            prevCameraEntity = mc == null ? null : mc.getCameraEntity();
        }
        if (disconnectStaticTicks > 0 || staticPostEffectActive) {
            disconnectStaticTicks = 0;
            clearStaticPostEffectNow();
        }
        viewing = true;
        missileEntityId = missileId;
        cameraEntityId = cameraId;
        yaw = Mth.wrapDegrees(startYaw);
        pitch = Mth.clamp(startPitch, -89.0F, 89.0F);
        visualYaw = yaw;
        visualPitch = pitch;
        yawCommandOffset = 0.0F;
        pitchCommandOffset = 0.0F;
        fuelPercent = 100;
        showsFuel = fuelReadoutEnabled;
        steeringInputGraceTicks = fuelReadoutEnabled ? TvOrdinanceMissileEntity.LAUNCH_STRAIGHT_HOLD_TICKS + 2 : 0;
        // Keep a client-side seat check as a fallback. Server controller discovery can
        // briefly fail while a VS ship crosses coordinate/chunk boundaries, but the
        // local player still knows that it is riding a WariumVS seat.
        forceServerPoseCamera = forcePoseCamera || isLocalPlayerOnVsSeat(mc);
        spawnGraceTicks = 40;
        postEffectNeedsApply = true;
        postEffectRetryCooldown = 0;
        disconnectStaticTicks = 0;
        staticPostEffectNeedsApply = false;
        staticPostEffectRetryCooldown = 0;
    }

    private static boolean isLocalPlayerOnVsSeat(Minecraft mc) {
        if (mc == null || mc.player == null) return false;
        Entity vehicle = mc.player.getVehicle();
        if (vehicle == null || vehicle.getType() == null) return false;

        ResourceLocation vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        return (vehicleId != null && "valkyrien_warium".equals(vehicleId.getNamespace()))
                || vehicle.getClass().getName().contains("SeatEntity");
    }

    public static void stopViewing() {
        Minecraft mc = Minecraft.getInstance();
        Entity restoreTarget = prevCameraEntity;
        int oldCameraId = cameraEntityId;

        if (restoreTarget != null && oldCameraId >= 0 && restoreTarget.getId() == oldCameraId) {
            restoreTarget = null;
        }
        if (restoreTarget != null && restoreTarget.isRemoved()) {
            restoreTarget = null;
        }
        if (mc != null && restoreTarget != null && restoreTarget.level() != mc.level) {
            restoreTarget = null;
        }
        if (restoreTarget instanceof TvMissileCameraEntity) {
            restoreTarget = null;
        }

        viewing = false;
        missileEntityId = -1;
        cameraEntityId = -1;
        yaw = 0.0F;
        pitch = 0.0F;
        visualYaw = 0.0F;
        visualPitch = 0.0F;
        yawCommandOffset = 0.0F;
        pitchCommandOffset = 0.0F;
        forceServerPoseCamera = false;
        spawnGraceTicks = 0;
        postEffectNeedsApply = false;
        postEffectRetryCooldown = 0;
        serverCameraX = 0.0D;
        serverCameraY = 0.0D;
        serverCameraZ = 0.0D;
        serverCameraYaw = 0.0F;
        serverCameraPitch = 0.0F;
        serverPoseFreshTicks = 0;
        fuelPercent = 0;
        showsFuel = false;
        steeringInputGraceTicks = 0;
        localCameraProxy = null;
        localCameraProxyLevel = null;
        localCameraProxyInitialized = false;

        if (mc != null) {
            // Always return control to the local player entity. This is safer on VS ships
            // because the previous camera entity can be stale, ship-transformed, or the
            // now-removed TV camera after a seat/vehicle launch. Setting the player as the
            // camera entity restores normal first-person/vehicle view cleanly.
            restoreTarget = mc.player;
            if (restoreTarget != null) mc.setCameraEntity(restoreTarget);
        }
        prevCameraEntity = null;
    }

    public static void markPostEffectDirty() {
        if (!viewing) return;
        postEffectNeedsApply = true;
        postEffectRetryCooldown = 0;
    }

    /**
     * Force the TV missile post chain after the invisible missile camera is the
     * active camera entity. Loading it before setCameraEntity(...) can be cleared
     * by Minecraft's normal post-effect refresh path, which made the effect appear
     * only after swapping perspective with F5 on some clients.
     */
    public static void applyPendingPostEffectIfNeeded() {
        if (!viewing || !postEffectNeedsApply) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) return;
        Entity activeCamera = mc.getCameraEntity();
        if (activeCamera == null || activeCamera.getId() != cameraEntityId) return;

        if (postEffectRetryCooldown > 0) {
            postEffectRetryCooldown--;
            return;
        }

        try {
            mc.gameRenderer.loadEffect(TV_MISSILE_SHADER);
            postEffectNeedsApply = false;
        } catch (Throwable ignored) {
            // Retry shortly. This can happen if the missile camera entity has just
            // spawned and Minecraft is still refreshing its post-effect chain.
            postEffectRetryCooldown = 10;
        }
    }

    public static void applyStaticPostEffectIfNeeded() {
        if (viewing || disconnectStaticTicks <= 0) return;
        if (!staticPostEffectNeedsApply && staticPostEffectActive) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) return;

        if (staticPostEffectRetryCooldown > 0) {
            staticPostEffectRetryCooldown--;
            return;
        }

        try {
            mc.gameRenderer.loadEffect(TV_STATIC_SHADER);
            staticPostEffectNeedsApply = false;
            staticPostEffectActive = true;
        } catch (Throwable ignored) {
            staticPostEffectRetryCooldown = 10;
        }
    }

    private static void clearStaticPostEffectNow() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gameRenderer != null && staticPostEffectActive) {
            try {
                mc.gameRenderer.shutdownEffect();
            } catch (Throwable ignored) {
            }
        }
        staticPostEffectActive = false;
        staticPostEffectNeedsApply = false;
        staticPostEffectRetryCooldown = 0;
    }

    private static void clearStaticPostEffectIfSafe() {
        if (!staticPostEffectActive) return;
        if (viewing || RsCameraClientState.isViewing()) return;
        clearStaticPostEffectNow();
    }

    public static boolean consumeSpawnGrace() {
        if (!viewing || spawnGraceTicks <= 0) return false;
        spawnGraceTicks--;
        return true;
    }

    public static float getCommandYaw(float missileForwardYaw) {
        if (!viewing) return missileForwardYaw;
        yaw = Mth.wrapDegrees(missileForwardYaw + yawCommandOffset);
        return yaw;
    }

    public static float getCommandPitch(float missileForwardPitch) {
        if (!viewing) return missileForwardPitch;
        // Mouse-up is positive pitchCommandOffset, but Minecraft xRot uses negative for up.
        pitch = Mth.clamp(missileForwardPitch - pitchCommandOffset, -89.0F, 89.0F);
        return pitch;
    }

    public static void decaySteeringCommand() {
        if (!viewing) return;
        if (steeringInputGraceTicks > 0) {
            steeringInputGraceTicks--;
            yawCommandOffset = 0.0F;
            pitchCommandOffset = 0.0F;
            return;
        }
        yawCommandOffset = approachZero(yawCommandOffset, TV_STEERING_RECENTER_YAW_DEGREES_PER_TICK);
        pitchCommandOffset = approachZero(pitchCommandOffset, TV_STEERING_RECENTER_PITCH_DEGREES_PER_TICK);
    }


    public static float getVisualYaw() {
        return visualYaw;
    }

    public static float getVisualPitch() {
        return visualPitch;
    }

    public static void snapVisualBoresight(float targetYaw, float targetPitch) {
        visualYaw = Mth.wrapDegrees(targetYaw);
        visualPitch = Mth.clamp(targetPitch, -89.0F, 89.0F);
    }

    public static void updateVisualBoresight(float targetYaw, float targetPitch) {
        if (!viewing) {
            snapVisualBoresight(targetYaw, targetPitch);
            return;
        }
        float yawDelta = Mth.wrapDegrees(targetYaw - visualYaw);
        visualYaw = Mth.wrapDegrees(visualYaw + yawDelta * TV_CAMERA_VISUAL_ROTATION_LERP);

        float clampedTargetPitch = Mth.clamp(targetPitch, -89.0F, 89.0F);
        visualPitch = Mth.clamp(visualPitch + (clampedTargetPitch - visualPitch) * TV_CAMERA_VISUAL_ROTATION_LERP, -89.0F, 89.0F);
    }

    public static float getYawCommandOffset() {
        return yawCommandOffset;
    }

    public static float getPitchCommandOffset() {
        return pitchCommandOffset;
    }

    public static void playDisconnectStatic() {
        disconnectStaticTicks = Math.max(disconnectStaticTicks, TV_STATIC_DISCONNECT_TICKS);
        staticPostEffectNeedsApply = true;
        staticPostEffectRetryCooldown = 0;
        applyStaticPostEffectIfNeeded();
    }

    public static void tickDisconnectStatic() {
        if (disconnectStaticTicks <= 0) return;

        disconnectStaticTicks--;
        if (disconnectStaticTicks <= 0) {
            disconnectStaticTicks = 0;
            staticPostEffectNeedsApply = false;
            staticPostEffectRetryCooldown = 0;
            clearStaticPostEffectIfSafe();
        }
    }

    public static boolean isDisconnectStaticActive() {
        return disconnectStaticTicks > 0;
    }

    public static int getDisconnectStaticTicks() {
        return disconnectStaticTicks;
    }

    public static void applyMouseDelta(float yawDeltaDeg, float pitchDeltaDeg) {
        if (!viewing || steeringInputGraceTicks > 0) return;
        yawCommandOffset = Mth.clamp(
                yawCommandOffset + yawDeltaDeg * TV_STEERING_INPUT_SCALE,
                -TV_STEERING_MAX_YAW_OFFSET_DEGREES,
                TV_STEERING_MAX_YAW_OFFSET_DEGREES
        );
        pitchCommandOffset = Mth.clamp(
                pitchCommandOffset + pitchDeltaDeg * TV_STEERING_INPUT_SCALE,
                -TV_STEERING_MAX_PITCH_OFFSET_DEGREES,
                TV_STEERING_MAX_PITCH_OFFSET_DEGREES
        );
    }

    private static float approachZero(float value, float maxStep) {
        if (value > maxStep) return value - maxStep;
        if (value < -maxStep) return value + maxStep;
        return 0.0F;
    }
}
