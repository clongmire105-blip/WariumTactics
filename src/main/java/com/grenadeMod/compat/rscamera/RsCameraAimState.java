package com.grenadeMod.compat.rscamera;

import net.minecraft.util.Mth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side current camera aim for players viewing an RS camera.
 * These are in the "avionics" convention:
 *  - yaw: left negative, right positive
 *  - pitch: up positive, down negative
 *
 * cameraYaw/cameraPitch are the actual Minecraft camera entity angles. When the
 * camera is mounted to a VS ship they are ship-local, which lets the server
 * transform the exact rendered look direction through the camera's own ship.
 */
public final class RsCameraAimState {

    private record Aim(float yaw, float pitch, float cameraYaw, float cameraPitch, boolean hasCameraPose) {}

    private static final Map<UUID, Aim> AIMS = new ConcurrentHashMap<>();

    private RsCameraAimState() {}

    public static void setOffsets(UUID playerId, float yawOffset, float pitchOffset) {
        if (playerId == null) return;
        float y = Mth.clamp(yawOffset, -90.0f, 90.0f);
        float p = Mth.clamp(pitchOffset, -90.0f, 90.0f);
        AIMS.put(playerId, new Aim(y, p, 0.0f, 0.0f, false));
    }

    public static void setCameraPose(UUID playerId, float yawOffset, float pitchOffset,
                                     float cameraYaw, float cameraPitch) {
        if (playerId == null) return;
        if (!Float.isFinite(yawOffset) || !Float.isFinite(pitchOffset)
                || !Float.isFinite(cameraYaw) || !Float.isFinite(cameraPitch)) return;

        float y = Mth.clamp(yawOffset, -90.0f, 90.0f);
        float p = Mth.clamp(pitchOffset, -90.0f, 90.0f);
        float cy = Mth.wrapDegrees(cameraYaw);
        float cp = Mth.clamp(cameraPitch, -90.0f, 90.0f);
        AIMS.put(playerId, new Aim(y, p, cy, cp, true));
    }

    public static float getYaw(UUID playerId) {
        Aim o = playerId == null ? null : AIMS.get(playerId);
        return o == null ? 0.0f : o.yaw;
    }

    public static float getPitch(UUID playerId) {
        Aim o = playerId == null ? null : AIMS.get(playerId);
        return o == null ? 0.0f : o.pitch;
    }

    public static boolean hasCameraPose(UUID playerId) {
        Aim aim = playerId == null ? null : AIMS.get(playerId);
        return aim != null && aim.hasCameraPose;
    }

    public static float getCameraYaw(UUID playerId) {
        Aim aim = playerId == null ? null : AIMS.get(playerId);
        return aim == null ? 0.0f : aim.cameraYaw;
    }

    public static float getCameraPitch(UUID playerId) {
        Aim aim = playerId == null ? null : AIMS.get(playerId);
        return aim == null ? 0.0f : aim.cameraPitch;
    }

    public static void clear(UUID playerId) {
        if (playerId == null) return;
        AIMS.remove(playerId);
    }
}
