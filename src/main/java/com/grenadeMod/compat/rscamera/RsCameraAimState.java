package com.grenadeMod.compat.rscamera;

import net.minecraft.util.Mth;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side (authoritative) current yaw/pitch offsets for players viewing an RS camera.
 * These are in the "avionics" convention:
 *  - yaw: left negative, right positive
 *  - pitch: up positive, down negative
 */
public final class RsCameraAimState {

    private record Off(float yaw, float pitch) {}

    private static final Map<UUID, Off> OFFSETS = new ConcurrentHashMap<>();

    private RsCameraAimState() {}

    public static void setOffsets(UUID playerId, float yawOffset, float pitchOffset) {
        if (playerId == null) return;
        // Keep within the camera view bounds.
        float y = Mth.clamp(yawOffset, -90.0f, 90.0f);
        float p = Mth.clamp(pitchOffset, -90.0f, 90.0f);
        OFFSETS.put(playerId, new Off(y, p));
    }

    public static float getYaw(UUID playerId) {
        Off o = playerId == null ? null : OFFSETS.get(playerId);
        return o == null ? 0.0f : o.yaw;
    }

    public static float getPitch(UUID playerId) {
        Off o = playerId == null ? null : OFFSETS.get(playerId);
        return o == null ? 0.0f : o.pitch;
    }

    public static void clear(UUID playerId) {
        if (playerId == null) return;
        OFFSETS.remove(playerId);
    }
}
