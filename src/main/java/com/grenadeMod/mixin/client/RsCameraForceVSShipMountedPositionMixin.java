package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.grenadeMod.compat.client.ValkyrienSkiesClientHelper;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HARD FIX for the "camera pins to seat" issue when the viewer is mounted on a VS ship.
 *
 * What's happening (VS 2.4.x):
 * - VS wraps GameRenderer and, when the LOCAL PLAYER is mounted, it calls
 *   IVSCamera#setupWithShipMounted(..., mountPosInShip=SEAT_POS).
 * - That method overwrites Camera.position to the SEAT mount position every frame.
 * - Even if we swap Minecraft#getCameraEntity() to our remote camera entity, the POV position
 *   still gets forced to the seat.
 *
 * Fix:
 * - Inject at the TAIL of IVSCamera#setupWithShipMounted (a method injected into Camera by VS).
 * - If remote viewing is active, overwrite Camera.position to the remote camera entity eye position.
 * - TV ordnance camera yaw/pitch are already world-space, so restore that rotation after VS applies
 *   the seated player's ship rotation. RS cameras keep VS's rotation behavior from the known-good build.
 *
 * Result:
 * - Position becomes the remote camera's world eye position, not the seat.
 * - TV ordnance uses the same world-space boresight whether the controller is seated or standing.
 */
@Mixin(value = Camera.class, priority = 50)
public abstract class RsCameraForceVSShipMountedPositionMixin {

    @Shadow private Vec3 position;

    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Unique
    private static int wariumtactics$reportedCameraId = Integer.MIN_VALUE;

    @Unique
    private static Entity rs$getRemoteCamEntity() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return null;
        if (TvMissileClientState.isViewing()) {
            return TvMissileClientState.getOrCreateCameraEntity(mc);
        }
        int id = RsCameraClientState.getCameraEntityId();
        if (id < 0) return null;
        return mc.level.getEntity(id);
    }

    @Inject(
        method = "setupWithShipMounted(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZFLorg/valkyrienskies/core/api/ships/ClientShip;Lorg/joml/Vector3dc;)V",
        at = @At("TAIL"),
        remap = false,
        require = 0
    )
    private void rs$forceMountedShipPosition(
        BlockGetter level,
        Entity cameraEntity,
        boolean detached,
        boolean thirdPersonReverse,
        float partialTick,
        @Coerce Object mountedShip,
        @Coerce Object mountPosInShip,
        CallbackInfo ci
    ) {
        boolean rsViewing = RsCameraClientState.isViewing();
        boolean tvViewing = TvMissileClientState.isViewing();
        if (!rsViewing && !tvViewing) {
            wariumtactics$reportedCameraId = Integer.MIN_VALUE;
            return;
        }

        Entity remote = rs$getRemoteCamEntity();
        if (remote == null) return;

        // This is the behavior used by the known-good 0.4.1 build. RS camera
        // entities can live in VS shipyard coordinates, so their eye position
        // must be converted with the interpolated render transform. For TV
        // camera proxies already in world space, the helper is a no-op.
        Minecraft mc = Minecraft.getInstance();
        Vec3 remoteEye = remote.getEyePosition(partialTick);
        Vec3 remoteEyeWorld = remoteEye;
        try {
            if (mc.level != null) {
                remoteEyeWorld = ValkyrienSkiesClientHelper.toWorldRenderCoordinates(mc.level, remoteEye);
            }
        } catch (Throwable ignored) {
            // Preserve the remote view even if VS cannot resolve a ship transform
            // during a chunk transition.
        }
        this.position = remoteEyeWorld;

        // setupWithShipMounted rotates the active camera by the LOCAL PLAYER'S
        // chair ship. That is correct for an ordinary seated view, but a TV
        // camera is already posed in world space from the ordnance boresight.
        // Undo only that extra rotation so seated VS launches render exactly
        // like ground launches. setRotation also rebuilds Camera's quaternion
        // and direction vectors, so controls and rendered view stay aligned.
        if (tvViewing) {
            this.setRotation(remote.getViewYRot(partialTick), remote.getViewXRot(partialTick));
        } else if (rsViewing) {
            // Normally RsCameraVSGameUtilsMountedShipDataMixin makes mountedShip the
            // camera's own ship. If another camera wrapper supplies the viewer's ship
            // anyway, rebuild the view direction from the camera ship as a final guard.
            // This fallback intentionally runs only on a mismatch so the normal VS path
            // retains the camera ship's full roll transform.
            BlockPos anchor = RsCameraClientState.getAnchorPos();
            ClientShip cameraShip = anchor == null || mc.level == null
                    ? null
                    : ValkyrienSkiesClientHelper.getLoadedShipManagingPos(mc.level, anchor);
            if (cameraShip != null && mountedShip instanceof ClientShip suppliedShip
                    && suppliedShip.getId() != cameraShip.getId()) {
                Vec3 localLook = Vec3.directionFromRotation(
                        remote.getViewXRot(partialTick), remote.getViewYRot(partialTick));
                Vec3 worldLook = ValkyrienSkiesClientHelper.toWorldRenderDirection(mc.level, anchor, localLook);
                if (worldLook != null && worldLook.lengthSqr() > 1.0E-8D) {
                    double horizontal = Math.sqrt(worldLook.x * worldLook.x + worldLook.z * worldLook.z);
                    float worldYaw = (float) Math.toDegrees(Math.atan2(-worldLook.x, worldLook.z));
                    float worldPitch = (float) Math.toDegrees(Math.atan2(-worldLook.y, horizontal));
                    this.setRotation(worldYaw, worldPitch);
                }
            }
        }

        if (wariumtactics$reportedCameraId != remote.getId()) {
            grenadeMod.LOGGER.info(
                    "VS seated {} camera position override active (camera entity {})",
                    tvViewing ? "TV ordnance" : "remote",
                    remote.getId());
            wariumtactics$reportedCameraId = remote.getId();
        }
    }
}
