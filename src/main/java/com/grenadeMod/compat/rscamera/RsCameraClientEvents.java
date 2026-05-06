package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.mcreator.valkyrienwarium.entity.SeatEntityEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side camera possession:
 * - Switch Minecraft camera entity to the RS remote camera entity supplied by the server.
 * - Apply yaw/pitch to that entity each tick.
 * - Send look + aim offsets every viewing tick so camera-linked weapons stay perfectly fed on
 *   both ground builds and VS ships.
 *
 * Performance-sensitive work kept:
 * - Weapon HUD request remains throttled to 1/sec.
 * - Render forcing is still limited to one render-tick safeguard.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraClientEvents {

    private static boolean lastViewing;
    private static long lastWeaponReqGameTime = -9999;

    // Track whether we applied NV so we don't remove a legitimate potion effect.
    private static boolean appliedNv;
    private static boolean playerHadNvBefore;

    private static boolean isHoldingCard(Minecraft mc) {
        if (mc.player == null) return false;
        return mc.player.getMainHandItem().getItem() instanceof CameraControlCardItem
                || mc.player.getOffhandItem().getItem() instanceof CameraControlCardItem;
    }

    private static Entity getCameraEntity(Minecraft mc) {
        int camId = RsCameraClientState.getCameraEntityId();
        return camId >= 0 && mc.level != null ? mc.level.getEntity(camId) : null;
    }

    private static void forceLocalStop() {
        com.grenadeMod.compat.weapon.WeaponClientState.clear();
        RsCameraClientState.stopViewing();
    }

    // WariumVS is a hard dependency in this project, so we can read the seat channel directly.
    private static final EntityDataAccessor<Integer> SEAT_CHANNEL_ACC = SeatEntityEntity.DATA_Channel;

    private static int readSeatChannelIfPossible(Player player) {
        try {
            if (player == null) return 0;
            Entity v = player.getVehicle();
            if (!(v instanceof SeatEntityEntity)) return 0;

            Integer ch = v.getEntityData().get(SEAT_CHANNEL_ACC);
            if (ch == null) return 0;
            int c = ch;
            if (c < 0) c = 0;
            if (c > 9) c = 9;
            return c;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void syncClientCameraPose(Minecraft mc, boolean refreshBaseYaw) {
        if (mc == null || mc.player == null || mc.level == null) return;
        if (!RsCameraClientState.isViewing()) return;

        if (refreshBaseYaw) {
            // Keep the base orientation aligned with the camera block / VS render transform.
            // Doing this during render makes ship motion feel smooth instead of updating only on 20 Hz ticks.
            RsCameraClientState.refreshBaseYaw(mc.level);
        }

        Entity camEnt = getCameraEntity(mc);
        if (camEnt == null) return;

        if (mc.getCameraEntity() != camEnt) {
            mc.setCameraEntity(camEnt);
        }

        float camYaw = RsCameraClientState.getCamYaw();
        float camPitch = RsCameraClientState.getCamPitch();

        // Apply view angles directly to the possessed camera entity.
        // This must happen on render frames too, not just client ticks, otherwise the POV feels low-refresh
        // even when FPS is high because several rendered frames use stale angles between ticks.
        if (camEnt instanceof RsRemoteCameraEntity rce) {
            rce.applyViewAngles(camYaw, camPitch);
        } else {
            camEnt.setYRot(camYaw);
            camEnt.setXRot(camPitch);
            camEnt.yRotO = camEnt.getYRot();
            camEnt.xRotO = camEnt.getXRot();
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        boolean viewing = RsCameraClientState.isViewing();

        if (viewing && !lastViewing) {
            lastWeaponReqGameTime = -9999;
        }
        lastViewing = viewing;

        // While actively viewing, suppress shift so the player cannot dismount and strand the POV.
        // Do not keep suppressing shift after exit; the server-side post-exit no-dismount grace window
        // was removed so the player can leave their seat immediately after camera mode ends.
        if (viewing) {
            mc.options.keyShift.setDown(false);
        }

        // Robust exit: if use-click happens while viewing and holding the card, request stop.
        if (viewing && mc.options.keyUse.consumeClick() && isHoldingCard(mc)) {
            ModNetworking.INSTANCE.sendToServer(new RsCameraStopC2SPacket());
            return;
        }

        // Night vision effect (no particles) while in camera NV mode.
        // IMPORTANT: run even when not viewing so the effect is removed immediately on exit.
        applyNightVisionEffect(mc);

        if (!viewing) return;

        // Client-side failsafes: if death/removal or missing camera state sneaks past the server for a tick,
        // immediately drop the local camera to avoid any soft-lock.
        if (mc.player.isDeadOrDying() || mc.player.isRemoved()) {
            forceLocalStop();
            return;
        }

        BlockPos anchorPos = RsCameraClientState.getAnchorPos();
        Entity camEnt = getCameraEntity(mc);
        if (anchorPos == null
                || !(mc.level.getBlockState(anchorPos).getBlock() instanceof RsCameraBlock)
                || camEnt == null
                || !camEnt.isAlive()) {
            forceLocalStop();
            return;
        }

        // Weapon HUD snapshot (server-side), throttled to 1/sec, using the control node linked to this RS camera.
        try {
            long gt = mc.level.getGameTime();
            if (gt - lastWeaponReqGameTime >= 20) {
                BlockPos controlPos = RsCameraClientState.getControlPos();
                if (controlPos != null) {
                    int ch = readSeatChannelIfPossible(mc.player);
                    ModNetworking.INSTANCE.sendToServer(new RequestWeaponHudC2SPacket(controlPos, ch));
                    lastWeaponReqGameTime = gt;
                }
            }
        } catch (Throwable ignored) {}

        // Refresh once on the game tick for server sync / fallback correctness, but the actual render smoothness
        // now comes from the render-tick path below.
        syncClientCameraPose(mc, true);

        float camYaw = RsCameraClientState.getCamYaw();
        float camPitch = RsCameraClientState.getCamPitch();

        // KEEP THESE EVERY TICK:
        // The linked-weapon path is timing-sensitive. Throttling these reintroduced stale aim windows.
        ModNetworking.INSTANCE.sendToServer(new RsCameraLookC2SPacket(camYaw, camPitch));
        ModNetworking.INSTANCE.sendToServer(new RsCameraAimOffsetsC2SPacket(
                RsCameraClientState.getYawOffset(),
                RsCameraClientState.getPitchOffset()
        ));
    }

    private static void applyNightVisionEffect(Minecraft mc) {
        if (mc == null || mc.player == null) return;

        boolean want = RsCameraClientState.isNightVisionEnabled();

        if (want) {
            if (!appliedNv) {
                playerHadNvBefore = mc.player.hasEffect(MobEffects.NIGHT_VISION);
                appliedNv = true;
            }
            // Refresh frequently so it never flickers.
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 220, 0, true, false, false));
        } else {
            if (appliedNv) {
                if (!playerHadNvBefore) {
                    mc.player.removeEffect(MobEffects.NIGHT_VISION);
                }
                appliedNv = false;
                playerHadNvBefore = false;
            }
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!RsCameraClientState.isViewing()) return;

        // Render-time pose sync is the key smoothness fix. It updates the possessed camera every rendered frame
        // instead of letting the view angles change only on 20 Hz client ticks.
        syncClientCameraPose(mc, true);
    }
}
