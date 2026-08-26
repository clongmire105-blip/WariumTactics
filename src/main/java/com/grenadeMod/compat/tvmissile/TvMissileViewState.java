package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

import java.util.Map;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TvMissileViewState {
    private static final Map<UUID, Entry> VIEWING = new ConcurrentHashMap<>();

    /**
     * RPL force-loads/ticks the ordnance server-side, but that does not by itself
     * stream far-away terrain chunks to the controlling client. While a TV view is
     * active, send a small client chunk bubble around the TV camera pose so terrain
     * around the bomb/missile is actually available to the renderer.
     */
    public static final int CLIENT_CHUNK_STREAM_RADIUS_CHUNKS = 2;
    private static final int LOCAL_CHUNK_RESTORE_PACKETS_PER_TICK = 24;
    private static final int LOCAL_CHUNK_RESTORE_INITIAL_PACKETS = 25;
    private static final Map<UUID, Long> CLIENT_CHUNK_STREAM_CENTER = new ConcurrentHashMap<>();
    private static final Map<UUID, LocalChunkRestore> LOCAL_CHUNK_RESTORES = new ConcurrentHashMap<>();

    private TvMissileViewState() {}

    public record Entry(ResourceKey<Level> dimension, int missileEntityId, int cameraEntityId) {}

    private record LocalChunkRestore(ResourceKey<Level> dimension, int centerX, int centerZ,
                                     Deque<Long> pendingChunks) {}

    public static Entry get(ServerPlayer player) {
        return player == null ? null : VIEWING.get(player.getUUID());
    }

    public static void start(ServerPlayer player, Entity missile, TvMissileCameraEntity camera, float yaw, float pitch) {
        start(player, missile, camera, yaw, pitch, false);
    }

    public static void start(ServerPlayer player, Entity missile, TvMissileCameraEntity camera, float yaw, float pitch, boolean forceServerPoseCamera) {
        if (player == null || missile == null || camera == null) return;
        if (com.grenadeMod.compat.rscamera.RsCameraViewState.isViewing(player)) {
            com.grenadeMod.compat.rscamera.RsCameraViewState.stopViewing(player, false);
        }
        stop(player, true, false);
        LOCAL_CHUNK_RESTORES.remove(player.getUUID());
        VIEWING.put(player.getUUID(), new Entry(missile.level().dimension(), missile.getId(), camera.getId()));
        boolean showsFuel = missile instanceof TvOrdinanceMissileEntity;
        ModNetworking.sendToPlayer(player, new TvMissileStartS2CPacket(
                missile.getId(), camera.getId(), yaw, pitch, forceServerPoseCamera, showsFuel));
        // Seed the local proxy immediately. Waiting for the ordnance's first tick left
        // one render frame where a seated/remote viewer could retain the VS seat camera.
        ModNetworking.sendToPlayer(player, new TvMissilePoseS2CPacket(
                missile.getId(), camera.getId(), camera.getX(), camera.getY(), camera.getZ(), yaw, pitch, 100));
        if (missile.level() instanceof ServerLevel serverLevel) {
            streamCameraChunksToClient(serverLevel, player, camera.position());
        }
    }

    public static void stop(ServerPlayer player, boolean removeCamera, boolean disconnected) {
        if (player == null) return;
        Entry entry = VIEWING.remove(player.getUUID());
        if (entry == null) return;
        RsCameraViewState.clearNoDismountGrace(player);

        if (player.server != null) {
            ServerLevel level = player.server.getLevel(entry.dimension());
            if (level != null) {
                Entity missile = level.getEntity(entry.missileEntityId());
                if (missile instanceof TvGuidedOrdnanceEntity tvOrdnance) {
                    tvOrdnance.clearController();
                }
                if (removeCamera) {
                    Entity camera = level.getEntity(entry.cameraEntityId());
                    if (camera != null) camera.discard();
                }
            }
        }

        ModNetworking.sendToPlayer(player, new TvMissileStopS2CPacket(disconnected));

        // The boolean above is used for the client-side TV-static effect on impact,
        // not for a real network disconnect. An impact still has to restore the
        // player's original chunk cache immediately or the local terrain remains
        // blank until a relog forces vanilla to rebuild it.
        Long remoteCenter = CLIENT_CHUNK_STREAM_CENTER.remove(player.getUUID());
        beginLocalChunkRestore(player, remoteCenter);

    }

    public static void abort(ServerPlayer player) {
        if (player == null) return;
        Entry entry = get(player);
        if (entry == null) return;
        ServerLevel level = player.server == null ? null : player.server.getLevel(entry.dimension());
        if (level == null) {
            stop(player, true, true);
            return;
        }
        Entity missile = level.getEntity(entry.missileEntityId());
        if (missile instanceof TvGuidedOrdnanceEntity tvOrdnance) {
            tvOrdnance.selfDestruct();
        } else {
            stop(player, true, true);
        }
    }

    public static void sendPoseToController(ServerLevel level, Entity missile, int cameraEntityId, Vec3 cameraPos, float yaw, float pitch, int fuelPercent) {
        if (level == null || missile == null || cameraPos == null) return;
        if (!(missile instanceof TvGuidedOrdnanceEntity tvOrdnance)) return;
        UUID controller = tvOrdnance.getControllerUuid().orElse(null);
        if (controller == null) return;
        Entry entry = VIEWING.get(controller);
        if (entry == null || !entry.dimension().equals(level.dimension()) || entry.missileEntityId() != missile.getId()) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(controller);
        if (player == null) return;
        ModNetworking.sendToPlayer(player, new TvMissilePoseS2CPacket(missile.getId(), cameraEntityId, cameraPos.x, cameraPos.y, cameraPos.z, yaw, pitch, fuelPercent));
        streamCameraChunksToClient(level, player, cameraPos);
    }

    public static void stopForMissile(ServerLevel level, Entity missile, boolean removeCamera, boolean disconnected) {
        if (level == null || missile == null) return;
        UUID controller = missile instanceof TvGuidedOrdnanceEntity tvOrdnance ? tvOrdnance.getControllerUuid().orElse(null) : null;
        if (controller == null) {
            for (Map.Entry<UUID, Entry> entry : VIEWING.entrySet()) {
                if (entry.getValue().dimension().equals(level.dimension()) && entry.getValue().missileEntityId() == missile.getId()) {
                    controller = entry.getKey();
                    break;
                }
            }
        }
        if (controller == null) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(controller);
        if (player != null) {
            stop(player, removeCamera, disconnected);
        } else {
            VIEWING.remove(controller);
            CLIENT_CHUNK_STREAM_CENTER.remove(controller);
            LOCAL_CHUNK_RESTORES.remove(controller);
        }
    }

    /**
     * A remote TV view has to move the client's chunk-cache center to the ordnance.
     * Moving it home again is not enough: the client already discarded its local
     * chunks, while vanilla's server tracker still considers them sent. Re-send the
     * local view in nearest-first rings, with the first 5x5 arriving immediately and
     * the rest paced over subsequent ticks to avoid a large exit-frame stall.
     */
    private static void beginLocalChunkRestore(ServerPlayer player, Long remoteCenter) {
        if (player.server == null || player.connection == null) return;

        ChunkPos homeCenter = getPlayerWorldChunkCenter(player);
        int centerX = homeCenter.x;
        int centerZ = homeCenter.z;
        sendClientChunkCenter(player, centerX, centerZ);

        if (remoteCenter == null || remoteCenter.longValue() == ChunkPos.asLong(centerX, centerZ)) {
            LOCAL_CHUNK_RESTORES.remove(player.getUUID());
            return;
        }

        int viewDistance = Math.max(CLIENT_CHUNK_STREAM_RADIUS_CHUNKS,
                player.server.getPlayerList().getViewDistance());
        Deque<Long> pending = new ArrayDeque<>((viewDistance * 2 + 1) * (viewDistance * 2 + 1));
        for (int radius = 0; radius <= viewDistance; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == radius) {
                        pending.addLast(ChunkPos.asLong(centerX + dx, centerZ + dz));
                    }
                }
            }
        }

        LocalChunkRestore restore = new LocalChunkRestore(player.level().dimension(), centerX, centerZ, pending);
        LOCAL_CHUNK_RESTORES.put(player.getUUID(), restore);
        sendLocalChunkRestoreBatch(player, restore, LOCAL_CHUNK_RESTORE_INITIAL_PACKETS);
    }

    public static void processLocalChunkRestore(ServerPlayer player) {
        if (player == null || get(player) != null) return;
        LocalChunkRestore restore = LOCAL_CHUNK_RESTORES.get(player.getUUID());
        if (restore == null) return;

        ChunkPos currentCenter = getPlayerWorldChunkCenter(player);
        int currentCenterX = currentCenter.x;
        int currentCenterZ = currentCenter.z;
        if (!restore.dimension().equals(player.level().dimension())
                || Math.abs(currentCenterX - restore.centerX()) > 1
                || Math.abs(currentCenterZ - restore.centerZ()) > 1) {
            LOCAL_CHUNK_RESTORES.remove(player.getUUID());
            return;
        }

        sendLocalChunkRestoreBatch(player, restore, LOCAL_CHUNK_RESTORE_PACKETS_PER_TICK);
    }

    private static void sendLocalChunkRestoreBatch(ServerPlayer player, LocalChunkRestore restore, int packetBudget) {
        if (!(player.level() instanceof ServerLevel level) || player.connection == null) {
            LOCAL_CHUNK_RESTORES.remove(player.getUUID());
            return;
        }

        // Reassert the physical home center while the restore is in progress. This
        // prevents a stale remote-center packet or a VS shipyard-space center update
        // from winning between restore batches.
        sendClientChunkCenter(player, restore.centerX(), restore.centerZ());

        int processed = 0;
        while (processed < packetBudget && !restore.pendingChunks().isEmpty()) {
            processed++;
            ChunkPos pos = new ChunkPos(restore.pendingChunks().removeFirst());
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) {
                // A remote cache center can race vanilla's local player ticket. Do not
                // silently discard that home chunk: synchronously obtain the FULL chunk
                // so the following packet always has real terrain to restore.
                ChunkAccess loaded = level.getChunkSource().getChunk(pos.x, pos.z, ChunkStatus.FULL, true);
                if (loaded instanceof LevelChunk loadedLevelChunk) {
                    chunk = loadedLevelChunk;
                }
            }
            if (chunk != null) {
                // Explicitly clear any stale/colliding client cache slot before the full
                // packet is installed. This also forces the client renderer to rebuild
                // sections that were left blank after the far-away TV view.
                player.connection.send(new ClientboundForgetLevelChunkPacket(pos.x, pos.z));
                player.connection.send(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
            }
        }

        if (restore.pendingChunks().isEmpty()) {
            LOCAL_CHUNK_RESTORES.remove(player.getUUID(), restore);
        }
    }

    public static void clearLocalChunkRestore(ServerPlayer player) {
        if (player != null) {
            LOCAL_CHUNK_RESTORES.remove(player.getUUID());
        }
    }

    private static void streamCameraChunksToClient(ServerLevel level, ServerPlayer player, Vec3 cameraPos) {
        int centerX = SectionPos.blockToSectionCoord((int) Math.floor(cameraPos.x));
        int centerZ = SectionPos.blockToSectionCoord((int) Math.floor(cameraPos.z));
        long centerKey = ChunkPos.asLong(centerX, centerZ);
        UUID playerId = player.getUUID();

        Long previousCenter = CLIENT_CHUNK_STREAM_CENTER.get(playerId);
        if (previousCenter != null && previousCenter.longValue() == centerKey) {
            return;
        }

        CLIENT_CHUNK_STREAM_CENTER.put(playerId, centerKey);
        sendClientChunkCenter(player, centerX, centerZ);

        ChunkPos previousPos = previousCenter == null ? null : new ChunkPos(previousCenter);

        for (int dx = -CLIENT_CHUNK_STREAM_RADIUS_CHUNKS; dx <= CLIENT_CHUNK_STREAM_RADIUS_CHUNKS; dx++) {
            for (int dz = -CLIENT_CHUNK_STREAM_RADIUS_CHUNKS; dz <= CLIENT_CHUNK_STREAM_RADIUS_CHUNKS; dz++) {
                int chunkX = centerX + dx;
                int chunkZ = centerZ + dz;
                if (previousPos != null
                        && Math.abs(chunkX - previousPos.x) <= CLIENT_CHUNK_STREAM_RADIUS_CHUNKS
                        && Math.abs(chunkZ - previousPos.z) <= CLIENT_CHUNK_STREAM_RADIUS_CHUNKS) {
                    continue;
                }

                LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                if (chunk != null) {
                    player.connection.send(new ClientboundLevelChunkWithLightPacket(chunk, level.getLightEngine(), null, null));
                }
            }
        }
    }

    private static void sendClientChunkCenter(ServerPlayer player, int chunkX, int chunkZ) {
        if (player != null && player.connection != null) {
            player.connection.send(new ClientboundSetChunkCacheCenterPacket(chunkX, chunkZ));
        }
    }

    private static ChunkPos getPlayerWorldChunkCenter(ServerPlayer player) {
        Vec3 position = player.position();
        if (ModList.get().isLoaded("valkyrienskies")) {
            try {
                position = ValkyrienSkiesHelper.getEntityWorldPosition(player, 1.0F);
            } catch (Throwable ignored) {
                // Preserve vanilla behavior if VS is between mount/ship lifecycle states.
            }
        }
        return new ChunkPos(SectionPos.blockToSectionCoord((int) Math.floor(position.x)),
                SectionPos.blockToSectionCoord((int) Math.floor(position.z)));
    }

    public static void validate(ServerPlayer player) {
        Entry entry = get(player);
        if (entry == null) return;
        if (player.isDeadOrDying() || player.isRemoved()) {
            stop(player, true, false);
            return;
        }
        ServerLevel level = player.server.getLevel(entry.dimension());
        if (level == null) {
            stop(player, true, false);
            return;
        }
        Entity missile = level.getEntity(entry.missileEntityId());
        Entity camera = level.getEntity(entry.cameraEntityId());
        if (!(missile instanceof TvGuidedOrdnanceEntity) || !missile.isAlive() || !(camera instanceof TvMissileCameraEntity) || !camera.isAlive()) {
            stop(player, true, false);
        }
    }
}
