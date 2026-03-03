package com.grenadeMod.client;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.camera.CameraEntity;
import com.grenadeMod.compat.camera.RemoteSightClientState;
import com.grenadeMod.compat.camera.RemoteSightSeatUtil;
import com.grenadeMod.compat.camera.CameraLookC2SPacket;
import com.grenadeMod.compat.camera.StopViewingC2SPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Client-side possession/camera controls.
 *
 * Key change vs earlier versions:
 *  - We drive the *render camera angles* every frame via ViewportEvent.ComputeCameraAngles,
 *    using time-constant exponential smoothing (dt-aware).
 *  - We only send server look packets at tick rate (throttled).
 *
 * This removes the classic "20 TPS stair-step" jitter you get if you only update camera yaw/pitch on ClientTick.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class ClientPossessionHandler {

    // --- network throttling ---
    private static float lastSentYaw;
    private static float lastSentPitch;

    // --- camera smoothing state (client-only, frame-rate independent) ---
    private static boolean smoothInit;
    private static float smoothYaw;
    private static float smoothPitch;

    // A/D adds an extra yaw offset for CCTV pan.
    private static float keyYawOffset;

    // Backspace edge-detect so we don't spam exit packets.
    private static boolean backspaceWasDown;

    // Timekeeping for dt-aware smoothing.
    private static long lastNanoTime;

    private static float lerpAngleDeg(float current, float target, float alpha) {
        float delta = Mth.wrapDegrees(target - current);
        return current + delta * alpha;
    }

    private static float computeAlpha(float dtSeconds, float timeConstantSeconds) {
        // alpha = 1 - exp(-dt/tau)
        if (dtSeconds <= 0) return 0.0f;
        float x = -dtSeconds / Math.max(1.0e-4f, timeConstantSeconds);
        // Clamp exponent range to avoid NaNs for weird dt spikes
        x = Mth.clamp(x, -50.0f, 0.0f);
        return 1.0f - (float) Math.exp(x);
    }

    private static float computeDtSeconds() {
        long now = System.nanoTime();
        if (lastNanoTime == 0L) {
            lastNanoTime = now;
            return 1.0f / 60.0f;
        }
        long delta = now - lastNanoTime;
        lastNanoTime = now;
        // clamp dt to avoid huge jumps after pause/loading
        float dt = delta / 1_000_000_000.0f;
        return Mth.clamp(dt, 0.0f, 0.05f);
    }

    private static void resetCameraSmoothing() {
        smoothInit = false;
        keyYawOffset = 0.0f;
        lastNanoTime = 0L;
        backspaceWasDown = false;
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        if (!(mc.getCameraEntity() instanceof CameraEntity)) {
            // Leaving camera POV: reset smoothing so the next entry starts clean.
            if (smoothInit) resetCameraSmoothing();
            return;
        }

        // --- target angles ---
        float targetYaw = mc.player.getYRot();
        float targetPitch = mc.player.getXRot();

        // A/D pan assist - accumulate smoothly per-frame
        float dt = computeDtSeconds();
        float panSpeedDegPerSec = 120.0f; // feel free to tweak
        if (mc.options.keyLeft.isDown()) keyYawOffset += panSpeedDegPerSec * dt;
        if (mc.options.keyRight.isDown()) keyYawOffset -= panSpeedDegPerSec * dt;
        keyYawOffset = Mth.clamp(keyYawOffset, -180.0f, 180.0f);

        targetYaw = targetYaw + keyYawOffset;

        // --- smoothing ---
        // Tune tau for "buttery but responsive". Lower = snappier, higher = smoother.
        float tau = 0.075f;
        float alpha = computeAlpha(dt, tau);

        if (!smoothInit) {
            smoothInit = true;
            smoothYaw = targetYaw;
            smoothPitch = targetPitch;
        } else {
            smoothYaw = lerpAngleDeg(smoothYaw, targetYaw, alpha);
            smoothPitch = smoothPitch + (targetPitch - smoothPitch) * alpha;
        }

        // Camera pitch clamp (keep CCTV feel)
        smoothPitch = Mth.clamp(smoothPitch, -60.0f, 60.0f);
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        if (mc.getCameraEntity() instanceof CameraEntity cam) {
            // Two modes:
            //  1) Free-look CCTV: render from our smoothed angles (kills residual jitter)
            //  2) Locked remote-sight: always render the fixed yaw/pitch
            if (cam.isLocked()) {
                e.setYaw(cam.getLockedYaw());
                e.setPitch(cam.getLockedPitch());
            } else {
                e.setYaw(smoothYaw);
                e.setPitch(smoothPitch);
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        var camEnt = mc.getCameraEntity();

        if (camEnt instanceof CameraEntity cam) {
            // Exit with BACKSPACE (always), without needing to close the overlay first.
            long window = mc.getWindow().getWindow();
            boolean backspaceDown = window != 0L && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_BACKSPACE) == GLFW.GLFW_PRESS;
            if (backspaceDown && !backspaceWasDown) {
                ModNetworking.INSTANCE.sendToServer(new StopViewingC2SPacket());
                resetCameraSmoothing();
                backspaceWasDown = true;
                return;
            }
            backspaceWasDown = backspaceDown;

            // exit with sneak
            if (mc.options.keyShift.isDown()) {
                // Prevent vanilla dismount semantics from firing locally; we exit via our own packet.
                mc.player.input.shiftKeyDown = false;
                ModNetworking.INSTANCE.sendToServer(new StopViewingC2SPacket());
                resetCameraSmoothing();
                return;
            }

            // Locked remote-sight mode: open an overlay screen to capture mouse
            // and do NOT drive yaw/pitch from the player's look.
            if (cam.isLocked()) {
                if (!RemoteSightClientState.active) {
                    RemoteSightClientState.active = true;
                    mc.setScreen(new com.grenadeMod.compat.camera.RemoteSightScreen());
                }

                // Apply aim offsets (from RemoteSightScreen cursor) on top of the base locked yaw/pitch.
                float targetYaw = cam.getLockedYaw() + RemoteSightClientState.aimYaw;
                float targetPitch = cam.getLockedPitch() + RemoteSightClientState.aimPitch;
                cam.applyLook(targetYaw, targetPitch);

                // Throttle packets in locked mode as well (so server + other clients see aiming).
                float dy = Math.abs(Mth.wrapDegrees(targetYaw - lastSentYaw));
                float dp = Math.abs(targetPitch - lastSentPitch);
                if (dy > 0.02f || dp > 0.02f) {
                    lastSentYaw = targetYaw;
                    lastSentPitch = targetPitch;
                    ModNetworking.INSTANCE.sendToServer(new CameraLookC2SPacket(cam.getId(), targetYaw, targetPitch));
                }
            } else {
                // Ensure smoothing has been initialized even if the first render tick hasn't fired yet.
                if (!smoothInit) {
                    smoothInit = true;
                    smoothYaw = mc.player.getYRot();
                    smoothPitch = Mth.clamp(mc.player.getXRot(), -60.0f, 60.0f);
                }

                // Apply the look locally so third-person view or debug views don't lag behind.
                cam.applyLook(smoothYaw, smoothPitch);

                // Throttle network packets: only send if meaningfully changed
                float dy = Math.abs(Mth.wrapDegrees(smoothYaw - lastSentYaw));
                float dp = Math.abs(smoothPitch - lastSentPitch);
                if (dy > 0.02f || dp > 0.02f) {
                    lastSentYaw = smoothYaw;
                    lastSentPitch = smoothPitch;
                    ModNetworking.INSTANCE.sendToServer(new CameraLookC2SPacket(cam.getId(), smoothYaw, smoothPitch));
                }
            }

            // If the player is NOT mounted on Valkyrien Warium's control seat, block movement inputs
            // so they don't walk around while using the camera.
            //
            // If they ARE in the control seat, we must NOT kill inputs: that would break ship/weapon controls.
            boolean inControlSeat = RemoteSightSeatUtil.isControlSeat(mc.player.getVehicle());
            if (!inControlSeat) {
                mc.player.input.leftImpulse = 0;
                mc.player.input.forwardImpulse = 0;
                mc.player.input.jumping = false;
                mc.player.input.shiftKeyDown = false;

                mc.options.keyUp.setDown(false);
                mc.options.keyDown.setDown(false);
                mc.options.keyLeft.setDown(false);
                mc.options.keyRight.setDown(false);
                mc.options.keyJump.setDown(false);
                mc.options.keySprint.setDown(false);

                // Optional: block mouse buttons client-side too (server already cancels interaction).
                mc.options.keyAttack.setDown(false);
                mc.options.keyUse.setDown(false);
            }
            return;
        }

        // Reset smoothing if we've left camera POV.
        if (smoothInit) resetCameraSmoothing();

        // If we left the remote-sight view, close the overlay.
        if (RemoteSightClientState.active) {
            RemoteSightClientState.active = false;
            if (mc.screen instanceof com.grenadeMod.compat.camera.RemoteSightScreen) {
                mc.setScreen(null);
            }
        }


    }
}
