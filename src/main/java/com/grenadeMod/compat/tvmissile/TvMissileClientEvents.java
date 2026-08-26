package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class TvMissileClientEvents {
    private TvMissileClientEvents() {}
    private static boolean shiftWasDown;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        TvMissileClientState.tickDisconnectStatic();
        if (mc != null && TvMissileClientState.isDisconnectStaticActive()) {
            TvMissileClientState.applyStaticPostEffectIfNeeded();
        }
        if (mc.player == null || mc.level == null) return;

        if (!TvMissileClientState.isViewing()) {
            if (!mc.options.keyShift.isDown()) {
                shiftWasDown = false;
            }
            return;
        }
        TvMissileClientState.tickServerPoseFreshness();

        boolean shiftDown = mc.options.keyShift.isDown();
        if (shiftDown && !shiftWasDown) {
            shiftWasDown = true;
            mc.options.keyShift.setDown(false);
            ModNetworking.INSTANCE.sendToServer(new TvMissileStopC2SPacket(true));
            TvMissileClientState.stopViewing();
            TvMissileClientState.playDisconnectStatic();
            return;
        }
        shiftWasDown = shiftDown;
        mc.options.keyShift.setDown(false);

        if (mc.player.isDeadOrDying() || mc.player.isRemoved()) {
            TvMissileClientState.stopViewing();
            return;
        }

        Entity camera = getCameraEntity(mc);
        Entity missile = getMissileEntity(mc);
        boolean hasServerPose = TvMissileClientState.hasRecentServerPose();
        if (camera == null || !camera.isAlive() || (missile == null && !hasServerPose)) {
            if (TvMissileClientState.consumeSpawnGrace()) {
                return;
            }
            TvMissileClientState.stopViewing();
            return;
        }

        if (mc.options.keyUse.consumeClick()) {
            ModNetworking.INSTANCE.sendToServer(new TvMissileStopC2SPacket());
            TvMissileClientState.stopViewing();
            return;
        }

        // V6 intentionally restores the V3 follow behavior: the camera position is
        // advanced once per client tick, while render ticks only keep the view rotation
        // current. Moving the camera every render frame several blocks ahead of the
        // missile amplified normal entity interpolation corrections and made the view
        // feel jarring.
        syncCameraPose(mc, true);

        // Use the server-authoritative TV camera pose when available. For glide bombs,
        // that pose represents the bomb nose attitude, while entity velocity can lag
        // behind the nose like an elytra.
        float baseYaw = hasServerPose ? TvMissileClientState.getServerCameraYaw() : (missile != null ? ordnanceBoresightYaw(missile) : TvMissileClientState.getServerCameraYaw());
        float basePitch = hasServerPose ? TvMissileClientState.getServerCameraPitch() : (missile != null ? ordnanceBoresightPitch(missile) : TvMissileClientState.getServerCameraPitch());
        ModNetworking.INSTANCE.sendToServer(new TvMissileLookC2SPacket(
                TvMissileClientState.getCommandYaw(baseYaw),
                TvMissileClientState.getCommandPitch(basePitch)
        ));
        TvMissileClientState.decaySteeringCommand();
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!TvMissileClientState.isViewing()) return;
        syncCameraPose(mc, false);
    }

    private static Entity getCameraEntity(Minecraft mc) {
        return TvMissileClientState.getOrCreateCameraEntity(mc);
    }

    private static Entity getMissileEntity(Minecraft mc) {
        int id = TvMissileClientState.getMissileEntityId();
        return id >= 0 && mc.level != null ? mc.level.getEntity(id) : null;
    }

    private static void syncCameraPose(Minecraft mc, boolean followMissile) {
        Entity camera = getCameraEntity(mc);
        if (camera == null) return;

        Entity missile = getMissileEntity(mc);
        // Hard-lock the visible camera to the missile boresight, but smooth that
        // visual boresight on the client. Raw missile velocity can wobble slightly
        // from one network/client tick to the next, especially with a forward camera
        // offset. Smoothing only the camera pose removes that jitter without changing
        // the actual server-authoritative missile steering.
        boolean hasServerPose = TvMissileClientState.hasRecentServerPose();
        boolean hasTrackedOrdnance = missile != null && missile.isAlive();
        float targetYaw = hasServerPose ? TvMissileClientState.getServerCameraYaw() : (hasTrackedOrdnance ? ordnanceBoresightYaw(missile) : camera.getYRot());
        float targetPitch = hasServerPose ? TvMissileClientState.getServerCameraPitch() : (hasTrackedOrdnance ? ordnanceBoresightPitch(missile) : camera.getXRot());
        // Bombs and missiles share one locked-forward presentation path. The bomb's
        // tighter handling lives on the server; the camera never becomes a separate
        // free-look or absolute-attitude controller.
        TvMissileClientState.updateVisualBoresight(targetYaw, targetPitch);
        float lockedYaw = TvMissileClientState.getVisualYaw();
        float lockedPitch = TvMissileClientState.getVisualPitch();

        if (followMissile) {
            if (hasTrackedOrdnance) {
                // The TV view is the ordnance head: both missiles and bombs mount the
                // displayed camera at the tracked entity nose. This is the only client
                // position writer; TvMissileCameraEntity no longer snaps itself to a
                // second raw heading on client ticks.
                placeCameraAtMissileNose(camera, missile, lockedYaw, lockedPitch);
            } else if (hasServerPose) {
                // At extreme range the local pose proxy is already interpolated toward
                // the server-authoritative camera position by getOrCreateCameraEntity.
            }
        }

        if (mc.getCameraEntity() != camera) {
            mc.setCameraEntity(camera);
            TvMissileClientState.markPostEffectDirty();
        }

        TvMissileClientState.applyPendingPostEffectIfNeeded();

        camera.setYRot(lockedYaw);
        camera.setXRot(lockedPitch);
        camera.yRotO = lockedYaw;
        camera.xRotO = lockedPitch;
    }

    private static void placeCameraAtMissileNose(Entity camera, Entity missile, float lockedYaw, float lockedPitch) {
        if (camera == null || missile == null) return;
        Vec3 look = Vec3.directionFromRotation(lockedPitch, lockedYaw);
        if (look.lengthSqr() > 1.0E-6D) {
            look = look.normalize();
            TvMissileClientState.setCameraPose(
                    camera,
                    missile.getX() + look.x * TvMissileCameraEntity.NOSE_CAMERA_OFFSET,
                    missile.getY() + TvMissileCameraEntity.NOSE_CAMERA_Y_OFFSET + look.y * TvMissileCameraEntity.NOSE_CAMERA_OFFSET,
                    missile.getZ() + look.z * TvMissileCameraEntity.NOSE_CAMERA_OFFSET,
                    lockedYaw,
                    lockedPitch,
                    false
            );
        } else {
            TvMissileClientState.setCameraPose(
                    camera,
                    missile.getX(),
                    missile.getY() + TvMissileCameraEntity.NOSE_CAMERA_Y_OFFSET,
                    missile.getZ(),
                    lockedYaw,
                    lockedPitch,
                    false
            );
        }
    }

    private static float missileForwardYaw(Entity missile) {
        Vec3 motion = missile.getDeltaMovement();
        if (motion.lengthSqr() > 1.0E-6D) {
            return yawFromVector(motion);
        }
        return missile.getYRot();
    }

    private static float ordnanceBoresightYaw(Entity ordnance) {
        // Bombs steer by attitude rather than instantaneous velocity, so their nose is
        // the only heading that correctly represents the constrained control state.
        return ordnance instanceof TvOrdinanceBombEntity ? ordnance.getYRot() : missileForwardYaw(ordnance);
    }

    private static float missileForwardPitch(Entity missile) {
        Vec3 motion = missile.getDeltaMovement();
        if (motion.lengthSqr() > 1.0E-6D) {
            return pitchFromVector(motion);
        }
        return missile.getXRot();
    }

    private static float ordnanceBoresightPitch(Entity ordnance) {
        return ordnance instanceof TvOrdinanceBombEntity ? ordnance.getXRot() : missileForwardPitch(ordnance);
    }

    private static float yawFromVector(Vec3 v) {
        return (float) (Mth.atan2(-v.x, v.z) * (180.0D / Math.PI));
    }

    private static float pitchFromVector(Vec3 v) {
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        return (float) (Mth.atan2(-v.y, horiz) * (180.0D / Math.PI));
    }
}
