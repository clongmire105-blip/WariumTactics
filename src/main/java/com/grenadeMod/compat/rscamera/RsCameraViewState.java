package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative state for "player is currently viewing an RS camera".
 */
public final class RsCameraViewState {

    /**
     * Server-side grace window after exiting camera view, used to prevent the
     * common "still holding shift" immediate dismount when the player re-seats.
     */
    public static final String NBT_NO_DISMOUNT_TICKS = "wariumtactics_rs_cam_no_dismount";

    public record Entry(int vehicleId, ResourceKey<Level> cameraDim, BlockPos cameraPos) {}

    private static final Map<UUID, Entry> VIEWING = new ConcurrentHashMap<>();

    private RsCameraViewState() {}

    public static boolean isViewing(ServerPlayer player) {
        return player != null && VIEWING.containsKey(player.getUUID());
    }

    public static Entry get(ServerPlayer player) {
        return player == null ? null : VIEWING.get(player.getUUID());
    }

    public static void startViewing(ServerPlayer player, Entity vehicle, ResourceKey<Level> camDim, BlockPos camPos) {
        if (player == null || vehicle == null || camDim == null || camPos == null) return;

        VIEWING.put(player.getUUID(), new Entry(vehicle.getId(), camDim, camPos.immutable()));
        ModNetworking.sendToPlayer(player, new RsCameraStartS2CPacket(camPos));
    }

    public static void stopViewing(ServerPlayer player) {
        if (player == null) return;
        VIEWING.remove(player.getUUID());
        // Grace window to prevent instant dismount when re-seating.
        player.getPersistentData().putInt(NBT_NO_DISMOUNT_TICKS, 40);
        ModNetworking.sendToPlayer(player, new RsCameraStopS2CPacket());
    }

    public static void stopViewingSilently(ServerPlayer player) {
        if (player == null) return;
        VIEWING.remove(player.getUUID());
        player.getPersistentData().putInt(NBT_NO_DISMOUNT_TICKS, 40);
    }
}
