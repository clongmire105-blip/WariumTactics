package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-authoritative state for "player is currently viewing an RS camera".
 *
 * Key points (Tallyho-style):
 * - The camera entity is spawned at LINK time and persists server-side.
 * - When viewing starts, we ensure the client has the camera entity (and its seat) even if far away.
 * - When viewing stops, we remove the forced-spawned entities from that client's world (server entities remain).
 */
public final class RsCameraViewState {

    /** Legacy keys retained only so stale data from older builds can be cleared. */
    public static final String NBT_NO_DISMOUNT_TICKS = "wariumtactics_rs_cam_no_dismount";
    public static final String NBT_NO_DISMOUNT_VEHICLE_ID = "wariumtactics_rs_cam_no_dismount_vehicle";

    public record Entry(
            int vehicleId,
            ResourceKey<Level> cameraDim,
            BlockPos cameraPos,
            int cameraEntityId,
            int seatEntityId,
            boolean forcedSpawnedToClient,
            int initialCameraControlCardCount
    ) {}

    private static final Map<UUID, Entry> VIEWING = new ConcurrentHashMap<>();
    private record HudCfg(int argb, boolean enabled, boolean nightVision, boolean laserDesignator, int laserFrequency) {}

    private static BlockPos resolveLinkedControlPos(ServerLevel level, BlockPos cameraPos) {
        if (level == null || cameraPos == null) return null;

        try {
            RsCameraLinkSavedData links = RsCameraLinkSavedData.get(level);
            BlockPos fromSaved = links.getLinkedControlForCamera(cameraPos);
            if (fromSaved != null) return fromSaved;
        } catch (Throwable ignored) {}

        try {
            var be = level.getBlockEntity(cameraPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                BlockPos fromBe = rbe.getLinkedControlPos();
                if (fromBe != null) return fromBe;
            }
        } catch (Throwable ignored) {}

        return null;
    }

    private static HudCfg resolveHudConfig(ServerLevel level, BlockPos cameraPos, BlockPos linkedControlPos) {
        int argb = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
        boolean enabled = true;
        boolean nightVision = false;
        boolean laserDesignator = false;
        int laserFrequency = com.grenadeMod.compat.laserdesignator.LaserFrequency.DEFAULT_HZ;

        try {
            var be = level.getBlockEntity(cameraPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                laserDesignator = rbe.hasLaserDesignatorUpgrade();
                laserFrequency = rbe.getLaserFrequency();
            }
        } catch (Throwable ignored) {}

        // Prefer: control node linked directly to this RS camera block.
        try {
            BlockPos controlPos = linkedControlPos;
            if (controlPos != null) {
                var be = level.getBlockEntity(controlPos);
                if (be != null) {
                    var tag = be.getPersistentData();
                    if (tag.contains("CamHudColor")) argb = tag.getInt("CamHudColor");
                    if (tag.contains("CamHudEnabled")) enabled = tag.getBoolean("CamHudEnabled");
                    if (tag.contains("CamNightVision")) nightVision = tag.getBoolean("CamNightVision");
                    if (level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity rbe && !rbe.hasNightVisionUpgrade()) {
                        nightVision = false;
                    }
                    if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);
                    return new HudCfg(argb, enabled, nightVision, laserDesignator, laserFrequency);
                }
            }
        } catch (Throwable ignored) {}

        // Fallback: RS camera block entity values.
        try {
            var be = level.getBlockEntity(cameraPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                argb = rbe.getHudColor();
                enabled = rbe.isHudEnabled();
                nightVision = rbe.hasNightVisionUpgrade() && rbe.isNightVisionEnabled();
                laserDesignator = rbe.hasLaserDesignatorUpgrade();
                laserFrequency = rbe.getLaserFrequency();
            }
        } catch (Throwable ignored) {}

        if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);
        return new HudCfg(argb, enabled, nightVision, laserDesignator, laserFrequency);
    }

    /** Push the CURRENT resolved HUD config (including night vision) to any players currently viewing the given camera. */
    public static void pushResolvedHudConfigUpdate(ServerLevel level, BlockPos cameraPos) {
        if (level == null || cameraPos == null) return;

        BlockPos linkedControlPos = resolveLinkedControlPos(level, cameraPos);

        HudCfg cfg = resolveHudConfig(level, cameraPos, linkedControlPos);
        int argb = cfg.argb;
        boolean enabled = cfg.enabled;
        boolean nv = cfg.nightVision;

        for (Map.Entry<UUID, Entry> me : VIEWING.entrySet()) {
            Entry e = me.getValue();
            if (e == null) continue;
            if (!e.cameraDim().equals(level.dimension())) continue;
            if (!e.cameraPos().equals(cameraPos)) continue;

            ServerPlayer player = level.getServer().getPlayerList().getPlayer(me.getKey());
            if (player != null) {
                ModNetworking.sendToPlayer(player, new RsCameraHudUpdateS2CPacket(argb, enabled, nv, cfg.laserDesignator, cfg.laserFrequency));
            }
        }
    }


    /** Counts any Camera Control Card item in the player's vanilla inventory/offhand, linked or unlinked. */
    public static int countCameraControlCards(ServerPlayer player) {
        if (player == null) return 0;
        int count = 0;
        try {
            for (ItemStack stack : player.getInventory().items) {
                if (stack != null && stack.getItem() instanceof CameraControlCardItem) {
                    count += Math.max(1, stack.getCount());
                }
            }
            for (ItemStack stack : player.getInventory().offhand) {
                if (stack != null && stack.getItem() instanceof CameraControlCardItem) {
                    count += Math.max(1, stack.getCount());
                }
            }
        } catch (Throwable ignored) {}
        return count;
    }

    public static void clearNoDismountGrace(ServerPlayer player) {
        if (player == null) return;
        try {
            player.getPersistentData().remove(NBT_NO_DISMOUNT_TICKS);
            player.getPersistentData().remove(NBT_NO_DISMOUNT_VEHICLE_ID);
        } catch (Throwable ignored) {}
    }


    private RsCameraViewState() {}

    /** Iterate current viewing map entries (server thread only). */
    public static Iterable<Map.Entry<UUID, Entry>> getViewingEntries() {
        return VIEWING.entrySet();
    }

    public static boolean isViewing(ServerPlayer player) {
        return player != null && VIEWING.containsKey(player.getUUID());
    }

    public static Entry get(ServerPlayer player) {
        return player == null ? null : VIEWING.get(player.getUUID());
    }

    public static void startViewing(ServerPlayer player, Entity vehicle, ResourceKey<Level> camDim, BlockPos camPos, RsRemoteCameraEntity camEnt) {
        if (player == null || vehicle == null || camDim == null || camPos == null || camEnt == null) return;

        // Disallow cross-dimension viewing (client can't render another dimension without full world swap).
        if (!player.level().dimension().equals(camDim)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Camera is in a different dimension."), true);
            return;
        }

        ServerLevel level = player.server.getLevel(camDim);
        if (level == null) return;

        // Ensure the camera entity actually lives in the same level.
        if (camEnt.level() != level) {
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("Camera entity is not in the expected world."), true);
            return;
        }

        // Figure out its seat (vehicle) if present.
        Entity seat = camEnt.getVehicle();
        int seatId = (seat != null) ? seat.getId() : -1;

        // Decide whether we need to force-spawn entities to the client.
        // If the player is close enough to be within normal tracking range, skip manual spawn to avoid duplicates.
        boolean forced = false;
        try {
            double distSqr = player.distanceToSqr(camEnt);
            forced = distSqr > (256.0D * 256.0D);
        } catch (Throwable ignored) {}

        if (forced) {
            // Force-send entity spawn packets so the client can set camera entity even if far away.
            try {
                if (seat != null) {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(seat));
                }
                player.connection.send(new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(camEnt));
                if (seat != null) {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetPassengersPacket(seat));
                }
            } catch (Throwable ignored) {}
        }

        int initialCardCount = Math.max(1, countCameraControlCards(player));
        clearNoDismountGrace(player);
        VIEWING.put(player.getUUID(), new Entry(vehicle.getId(), camDim, camPos.immutable(), camEnt.getId(), seatId, forced, initialCardCount));

        BlockPos linkedControlPos = resolveLinkedControlPos(level, camPos);

        HudCfg cfg = resolveHudConfig(level, camPos, linkedControlPos);
        ModNetworking.sendToPlayer(player, new RsCameraStartS2CPacket(camEnt.getId(), camPos, linkedControlPos,
                cfg.argb, cfg.enabled, cfg.nightVision, cfg.laserDesignator, cfg.laserFrequency));
    }

    public static void stopViewing(ServerPlayer player) {
        stopViewing(player, false);
    }

    public static void stopViewing(ServerPlayer player, boolean disconnected) {
        if (player == null) return;
        Entry e = VIEWING.remove(player.getUUID());

        clearNoDismountGrace(player);

        // First: tell the client to exit camera view (switch POV back).
        ModNetworking.sendToPlayer(player, new RsCameraStopS2CPacket(disconnected));

        // Then: if we manually spawned these entities to this client, remove them client-side now.
        if (e != null && e.forcedSpawnedToClient()) {
            try {
                if (e.seatEntityId() > 0) {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(e.cameraEntityId(), e.seatEntityId()));
                } else {
                    player.connection.send(new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(e.cameraEntityId()));
                }
            } catch (Throwable ignored) {}
        }
    }

    public static void stopViewingSilently(ServerPlayer player) {
        if (player == null) return;
        Entry e = VIEWING.remove(player.getUUID());
        if (e != null) {
            // No client packets here (used for logout/death).
        }
        clearNoDismountGrace(player);
    }
}
