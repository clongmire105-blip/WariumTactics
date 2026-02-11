package com.grenadeMod.compat.camera;

import net.minecraft.client.Minecraft;

/**
 * Client-only state for the RemoteSight camera mode.
 *
 * We keep this separate from CameraEntity so we can iterate on cursor / HUD behavior
 * without touching network sync.
 */
public final class RemoteSightClientState {
    private RemoteSightClientState() {}

    public static boolean active = false;

    // Cursor position in screen pixel coordinates (clamped)
    public static double cursorX = 0.0;
    public static double cursorY = 0.0;

    // "Aiming" angles (for now derived from cursor position; later mapped to weapon yaw/pitch)
    public static float aimYaw = 0.0f;
    public static float aimPitch = 0.0f;

    public static void resetToCenter() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getWindow() == null) return;
        cursorX = mc.getWindow().getGuiScaledWidth() * 0.5;
        cursorY = mc.getWindow().getGuiScaledHeight() * 0.5;
        aimYaw = 0.0f;
        aimPitch = 0.0f;
    }
}
