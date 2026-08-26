package com.grenadeMod.compat.laserdesignator;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Client-only, player-private display state for SOFLAM and friendly camera markers. */
public final class FriendlyPaintClientState {
    private static Vec3 ownPaint;
    private static LostMarker ownLost;
    private static Map<UUID, Vec3> remotePaints = Map.of();
    private static final Map<UUID, LostMarker> remoteLost = new HashMap<>();
    private static UUID lockedDesignator;
    private static UUID launchBlinkDesignator;
    private static long launchBlinkUntil;

    private FriendlyPaintClientState() {
    }

    public static void updateOwn(int state, Vec3 point) {
        long now = now();
        if (state == SoflamPaintMarkerS2CPacket.PAINTED) {
            ownPaint = point;
            ownLost = null;
        } else if (state == SoflamPaintMarkerS2CPacket.LOST) {
            Vec3 lostAt = point == null || point.equals(Vec3.ZERO) ? ownPaint : point;
            if (lostAt != null) ownLost = new LostMarker(lostAt, now);
            ownPaint = null;
        } else {
            ownPaint = null;
        }
    }

    public static void updateRemote(List<FriendlyPaintSnapshotS2CPacket.Paint> paints, UUID locked) {
        long now = now();
        Map<UUID, Vec3> next = new LinkedHashMap<>();
        if (paints != null) {
            for (FriendlyPaintSnapshotS2CPacket.Paint paint : paints) {
                if (paint != null && paint.designator() != null && paint.point() != null) {
                    next.put(paint.designator(), paint.point());
                }
            }
        }
        for (Map.Entry<UUID, Vec3> previous : remotePaints.entrySet()) {
            if (!next.containsKey(previous.getKey())) {
                remoteLost.put(previous.getKey(), new LostMarker(previous.getValue(), now));
            }
        }
        for (UUID active : next.keySet()) remoteLost.remove(active);
        remotePaints = Map.copyOf(next);
        lockedDesignator = locked;
    }

    public static void triggerLaunchBlink(UUID designator) {
        launchBlinkDesignator = designator;
        launchBlinkUntil = now() + 40L;
    }

    public static Vec3 ownPaint() {
        return ownPaint;
    }

    public static LostMarker ownLost() {
        return ownLost;
    }

    public static Map<UUID, Vec3> remotePaints() {
        return remotePaints;
    }

    public static Map<UUID, LostMarker> remoteLost() {
        remoteLost.entrySet().removeIf(entry -> now() - entry.getValue().startedTick() >= 40L);
        return remoteLost;
    }

    public static UUID lockedDesignator() {
        return lockedDesignator;
    }

    public static boolean shouldRenderLocked(UUID designator) {
        if (designator == null || !designator.equals(lockedDesignator)) return false;
        long now = now();
        if (designator.equals(launchBlinkDesignator) && now < launchBlinkUntil) {
            return ((now / 2L) & 1L) == 0L;
        }
        return true;
    }

    public static void clearRemote() {
        remotePaints = Map.of();
        remoteLost.clear();
        lockedDesignator = null;
        launchBlinkDesignator = null;
        launchBlinkUntil = 0L;
    }

    public static void clearAll() {
        ownPaint = null;
        ownLost = null;
        clearRemote();
    }

    private static long now() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0L : minecraft.level.getGameTime();
    }

    public record LostMarker(Vec3 point, long startedTick) {
    }
}
