package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.ModItems;
import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.rscamera.RsCameraAimState;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraDesignationModeS2CPacket;
import com.grenadeMod.compat.rscamera.RsCameraDesignationPointS2CPacket;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.joml.primitives.AABBd;
import org.joml.primitives.AABBdc;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;
import org.valkyrienskies.mod.common.world.RaycastUtilsKt;
import org.valkyrienskies.mod.api.ValkyrienSkies;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LaserDesignationServerEvents {
    private LaserDesignationServerEvents() {}

    public static final int LOCK_TICKS = 100;
    public static final int COOLDOWN_TICKS = 320;
    public static final int DESIGNATION_TTL_TICKS = 12;

    private static final int SCAN_INTERVAL_TICKS = 2;
    private static final int CAMERA_POINT_SCAN_INTERVAL_TICKS = 4;
    private static final int POINT_LOS_RECHECK_TICKS = 8;
    private static final int STATUS_SEND_INTERVAL_TICKS = 5;
    private static final int PILOT_WARNING_SEND_INTERVAL_TICKS = 5;
    private static final int LOST_DISPLAY_TICKS = 45;
    private static final int MISS_GRACE_TICKS = 10;
    private static final double MAX_RANGE = 1800.0D;
    private static final double START_OFFSET = 6.0D;
    private static final double MIN_AIM_MARGIN = 0.75D;
    private static final double MAX_AIM_MARGIN = 3.25D;
    private static final double AIM_MARGIN_PER_BLOCK = 0.006D;
    private static final double BROAD_SEARCH_EXTRA = 6.0D;
    private static final double LOS_TARGET_EPSILON = 0.65D;
    private static final double SIGHTLINE_TARGET_HIT_ALLOWANCE = MAX_AIM_MARGIN + 1.0D;
    private static final double SIGHTLINE_TARGET_AABB_MARGIN = 1.0D;
    private static final double TARGET_GROUP_AABB_MARGIN = 6.0D;
    private static final double RANGE_AID_INNER_DEGREES = 0.050D;
    private static final double RANGE_AID_MID_DEGREES = 0.100D;
    private static final double RANGE_AID_OUTER_DEGREES = 0.150D;
    private static final int MAX_IGNORED_LOS_HITS = 8;
    private static final boolean EXPERIMENTAL_CAMERA_POINT_DESIGNATION = true;
    private static final int POINT_ANCHOR_STARTUP_GRACE_TICKS = 40;
    private static final int POINT_ANCHOR_RETICLE_MISS_GRACE_SCANS = 5;
    private static final int POINT_ANCHOR_LOS_MISS_GRACE_CHECKS = 2;
    private static final double POINT_RETICLE_HOLD_DEGREES = 8.0D;
    private static final double FOLLOW_VEHICLE_NEAR_RADIUS = 10.0D;
    private static final double FOLLOW_RANGE_GRACE = 128.0D;
    private static final double FOLLOW_MIN_SCAN_RANGE = 96.0D;
    private static final double SLAVE_SELECT_DEGREES = 2.25D;
    private static final double SOFLAM_RETICLE_HOLD_DEGREES = 1.5D;

    private static final Map<UUID, LockState> STATES = new ConcurrentHashMap<>();
    private static final Set<UUID> CAMERA_DESIGNATION_MODE = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> CAMERA_COOLDOWN_UNTIL = new ConcurrentHashMap<>();
    private static final Map<UUID, CameraPointMode> CAMERA_POINT_MODES = new ConcurrentHashMap<>();
    private static final Map<UUID, PointLockState> POINT_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, SoflamPointState> SOFLAM_POINT_STATES = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, LoadedShipCache> LOADED_SHIP_CACHE = new ConcurrentHashMap<>();
    private static long lastDesignationPruneTick = Long.MIN_VALUE;

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        if (!(player.level() instanceof ServerLevel level)) return;

        long now = level.getGameTime();
        if (lastDesignationPruneTick != now) {
            LaserDesignationService.prune(now);
            lastDesignationPruneTick = now;
        }

        if (now % STATUS_SEND_INTERVAL_TICKS == 0L) {
            syncFriendlyPaints(player, now);
        }

        boolean holdingScope = isHoldingScope(player);
        boolean usingScope = isUsingScope(player);
        DesignationSource source = null;

        if (!usingScope && SOFLAM_POINT_STATES.containsKey(player.getUUID())) {
            clearSoflamPointState(player, true, true);
        }

        if (!player.isCreative() && holdingScope && player.getCooldowns().isOnCooldown(ModItems.LASER_DESIGNATOR_SCOPE.get())) {
            if (usingScope) {
                LockState glareState = STATES.computeIfAbsent(player.getUUID(), ignored -> new LockState());
                glareState.sourceType = SourceType.HANDHELD;
                updateGlareMarker(level, player, glareState);
            }
            int remaining = estimateCooldownTicks(player);
            if (now % STATUS_SEND_INTERVAL_TICKS == 0) {
                sendStatus(player, LaserDesignationStatusS2CPacket.COOLDOWN, 0, remaining, "");
            }
            if (!usingScope) {
                removeState(player, false, false);
            }
            return;
        }

        if (usingScope) {
            LockState glareState = STATES.get(player.getUUID());
            if (glareState != null && glareState.hasTarget()) {
                removeState(player, false, false);
            }
            glareState = STATES.computeIfAbsent(player.getUUID(), ignored -> new LockState());
            glareState.sourceType = SourceType.HANDHELD;
            updateGlareMarker(level, player, glareState);
            if (SOFLAM_POINT_STATES.containsKey(player.getUUID())) {
                handleSoflamPointTick(player, level, now);
            } else if (now % STATUS_SEND_INTERVAL_TICKS == 0L) {
                sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
            }
            return;
        }

        if (isCameraDesignationMode(player)) {
            if (EXPERIMENTAL_CAMERA_POINT_DESIGNATION) {
                handleExperimentalCameraDesignationTick(player, level, now);
                return;
            }
            int cameraCooldown = estimateCameraCooldownTicks(player, now);
            if (!player.isCreative() && cameraCooldown > 0) {
                setCameraDesignationMode(player, false);
                if (now % STATUS_SEND_INTERVAL_TICKS == 0) {
                    sendStatus(player, LaserDesignationStatusS2CPacket.COOLDOWN, 0, cameraCooldown, "");
                }
                removeState(player, false, false);
                return;
            }
            source = cameraSource(player);
            if (source == null) {
                removeState(player, true, true);
                return;
            }
        }

        if (source == null) {
            LockState existing = STATES.get(player.getUUID());
            if (existing != null && existing.hasTarget()) {
                removeState(player, true, true);
            } else if (existing != null) {
                removeState(player, false, false);
            } else if (holdingScope && now % 20 == 0) {
                sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
            }
            return;
        }

        LockState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new LockState());
        if (now - state.lastScanTick < SCAN_INTERVAL_TICKS) {
            return;
        }
        state.lastScanTick = now;

        TargetShip target = resolveTargetShip(source.level(), player, source.eye(), source.look(), source.ownShipId());
        boolean targetSeenThisScan = target != null;
        if (target == null && state.hasTarget() && now - state.lastSeenTick <= MISS_GRACE_TICKS
                && canKeepStickyTarget(source.level(), player, source.eye(), source.ownShipId(), state)) {
            target = new TargetShip(state.shipId, state.shipName, state.lastApproxWorldPosition, state.groupShipIds);
        }
        if (target == null) {
            if (state.hasTarget()) {
                removeState(player, true, true);
            } else if (now - state.lastStatusSentTick >= STATUS_SEND_INTERVAL_TICKS) {
                sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, "");
                state.lastStatusSentTick = now;
            }
            return;
        }

        if (state.hasTarget() && (state.sourceType != source.sourceType() || !state.matches(target))) {
            removeState(player, true, true);
            return;
        }

        if (!state.hasTarget()) {
            state.shipId = target.shipId();
            state.shipName = target.shipName();
            state.groupShipIds = target.groupShipIds();
            state.sourceType = source.sourceType();
            state.progressTicks = 0;
            state.locked = false;
        }
        if (targetSeenThisScan) {
            state.lastSeenTick = now;
            state.lastApproxWorldPosition = target.approxWorldPosition();
            state.groupShipIds = mergeShipGroups(state.groupShipIds, target.groupShipIds());
        }

        if (targetSeenThisScan) {
            state.progressTicks = Math.min(LOCK_TICKS, state.progressTicks + SCAN_INTERVAL_TICKS);
        }
        if (state.progressTicks >= LOCK_TICKS) {
            state.locked = true;
            LaserDesignationService.record(new LaserDesignation(
                    source.level().dimension(),
                    state.shipId,
                    player.getUUID(),
                    player.getGameProfile().getName(),
                    source.eye(),
                    target.approxWorldPosition(),
                    now,
                    false,
                    source.frequencyHz(),
                    source.sourceType() == SourceType.HANDHELD
            ));
        }

        updateGlareMarker(source.level(), player, state);
        sendPilotWarnings(source.level(), player, state.groupShipIds, state.locked, state.shipName, now, state);

        if (now - state.lastStatusSentTick >= STATUS_SEND_INTERVAL_TICKS) {
            sendStatus(player, state.locked ? LaserDesignationStatusS2CPacket.PAINTED : LaserDesignationStatusS2CPacket.PAINTING,
                    state.progressTicks, 0, state.shipName);
            if (state.locked && state.sourceType == SourceType.HANDHELD) {
                sendSoflamMarker(player, SoflamPaintMarkerS2CPacket.PAINTED, state.lastApproxWorldPosition);
            }
            state.lastStatusSentTick = now;
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CAMERA_DESIGNATION_MODE.remove(player.getUUID());
            CAMERA_COOLDOWN_UNTIL.remove(player.getUUID());
            CAMERA_POINT_MODES.remove(player.getUUID());
            SOFLAM_POINT_STATES.remove(player.getUUID());
            clearPointState(player, false, false);
            removeState(player, false, true);
            LaserDesignationService.clearByDesignator(player.getUUID());
        }
    }

    public static void forceLost(ServerPlayer player, boolean applyCooldown) {
        boolean hadSoflamPoint = player != null && SOFLAM_POINT_STATES.containsKey(player.getUUID());
        clearSoflamPointState(player, applyCooldown, true);
        if (hadSoflamPoint) {
            LockState glareState = STATES.remove(player.getUUID());
            if (glareState != null) discardGlareMarker(player.serverLevel(), glareState);
            return;
        }
        removeState(player, applyCooldown, true);
    }

    public static void setCameraDesignationMode(ServerPlayer player, boolean enabled) {
        if (player == null) return;
        long now = player.serverLevel().getGameTime();
        UUID playerId = player.getUUID();

        if (!enabled) {
            CAMERA_DESIGNATION_MODE.remove(playerId);
            clearPointState(player, false, false);
            removeState(player, false, false);
            sendCameraMode(player, false, 0);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
            return;
        }

        int cooldown = estimateCameraCooldownTicks(player, now);
        if (!player.isCreative() && cooldown > 0) {
            CAMERA_DESIGNATION_MODE.remove(playerId);
            sendCameraMode(player, false, cooldown);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            sendStatus(player, LaserDesignationStatusS2CPacket.COOLDOWN, 0, cooldown, "");
            return;
        }

        DesignationSource source = cameraSource(player);
        if (source == null) {
            CAMERA_DESIGNATION_MODE.remove(playerId);
            sendCameraMode(player, false, 0);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
            return;
        }

        CAMERA_DESIGNATION_MODE.add(playerId);
        sendCameraMode(player, true, 0);
        sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
        sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, "");
    }

    public static void forceCameraDesignationLost(ServerPlayer player, boolean applyCooldown) {
        if (player == null) return;
        if (isCameraDesignationMode(player) || STATES.containsKey(player.getUUID())) {
            removeState(player, applyCooldown, true);
        }
        clearPointState(player, applyCooldown, true);
        CAMERA_DESIGNATION_MODE.remove(player.getUUID());
        sendCameraMode(player, false, estimateCameraCooldownTicks(player, player.serverLevel().getGameTime()));
        sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
    }

    /**
     * Called when a Warium smoke launcher successfully fires. If the launcher is mounted on the same
     * Valkyrien Skies ship that a designator is painting, smoke breaks the paint and puts the
     * designator scope onto its normal lost-lock cooldown.
     */
    public static void smokeLauncherFired(Level world, BlockPos launcherPos) {
        if (!(world instanceof ServerLevel level) || launcherPos == null) return;

        long smokeShipId = resolveShipIdAtBlock(level, launcherPos);
        if (smokeShipId == Long.MIN_VALUE) return;

        for (UUID designatorId : new ArrayList<>(STATES.keySet())) {
            LockState state = STATES.get(designatorId);
            if (state == null || !state.hasTarget() || !state.containsShip(smokeShipId)) continue;

            ServerPlayer designator = level.getServer().getPlayerList().getPlayer(designatorId);
            if (designator != null) {
                removeState(designator, true, true);
            } else {
                STATES.remove(designatorId);
                LaserDesignationService.clear(level.dimension(), smokeShipId, designatorId);
            }
        }
        for (UUID designatorId : new ArrayList<>(POINT_STATES.keySet())) {
            PointLockState state = POINT_STATES.get(designatorId);
            if (state == null || !state.containsShip(smokeShipId)) continue;

            ServerPlayer designator = level.getServer().getPlayerList().getPlayer(designatorId);
            if (designator != null) {
                clearPointState(designator, true, true);
            } else {
                POINT_STATES.remove(designatorId);
                LaserDesignationService.clearByDesignator(designatorId);
            }
        }
    }

    public static int estimateCooldownTicks(ServerPlayer player) {
        try {
            float pct = player.getCooldowns().getCooldownPercent(ModItems.LASER_DESIGNATOR_SCOPE.get(), 0.0F);
            return Math.max(0, (int) Math.ceil(COOLDOWN_TICKS * pct));
        } catch (Throwable ignored) {
            return COOLDOWN_TICKS;
        }
    }

    private static int estimateCameraCooldownTicks(ServerPlayer player, long now) {
        if (player == null || player.isCreative()) return 0;
        Long until = CAMERA_COOLDOWN_UNTIL.get(player.getUUID());
        if (until == null) return 0;
        if (now >= until) {
            CAMERA_COOLDOWN_UNTIL.remove(player.getUUID());
            return 0;
        }
        return (int) Math.max(0L, until - now);
    }

    private static void startCameraCooldown(ServerPlayer player) {
        if (player == null || player.isCreative()) return;
        CAMERA_COOLDOWN_UNTIL.put(player.getUUID(), player.serverLevel().getGameTime() + COOLDOWN_TICKS);
    }

    private static boolean isCameraDesignationMode(ServerPlayer player) {
        return player != null && CAMERA_DESIGNATION_MODE.contains(player.getUUID());
    }

    private static void sendCameraMode(ServerPlayer player, boolean enabled, int cooldownTicks) {
        if (player == null) return;
        ModNetworking.sendToPlayer(player, new RsCameraDesignationModeS2CPacket(enabled, cooldownTicks));
    }

    private static void sendCameraPointState(ServerPlayer player, CameraPointMode mode, boolean active, Vec3 point) {
        if (player == null) return;
        Vec3 safePoint = point == null ? Vec3.ZERO : point;
        ModNetworking.sendToPlayer(player, new RsCameraDesignationPointS2CPacket(
                mode == null ? CameraPointMode.ANCHOR.label : mode.label,
                active,
                safePoint.x,
                safePoint.y,
                safePoint.z
        ));
    }

    public static void cycleCameraPointDesignationMode(ServerPlayer player) {
        if (player == null) return;
        UUID id = player.getUUID();
        CameraPointMode next = switch (pointMode(player)) {
            case ANCHOR -> CameraPointMode.FOLLOW;
            case FOLLOW -> CameraPointMode.SLAVE;
            case SLAVE -> CameraPointMode.ANCHOR;
        };
        CAMERA_POINT_MODES.put(id, next);

        PointLockState state = POINT_STATES.get(id);
        if (state != null) {
            loseCameraPointDesignation(player, true);
        } else {
            sendCameraPointState(player, next, false, Vec3.ZERO);
            if (isCameraDesignationMode(player)) {
                sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, next.label);
            }
        }
    }

    public static void confirmCameraPointDesignation(ServerPlayer player) {
        if (player == null || !isCameraDesignationMode(player)) return;
        UUID id = player.getUUID();

        if (POINT_STATES.containsKey(id)) {
            clearPointState(player, true, true);
            int cooldown = estimateCameraCooldownTicks(player, player.serverLevel().getGameTime());
            CAMERA_DESIGNATION_MODE.add(id);
            sendCameraMode(player, true, cooldown);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            return;
        }

        long now = player.serverLevel().getGameTime();
        int cooldown = estimateCameraCooldownTicks(player, now);
        if (!player.isCreative() && cooldown > 0) {
            CAMERA_DESIGNATION_MODE.add(id);
            sendCameraMode(player, true, cooldown);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            sendStatus(player, LaserDesignationStatusS2CPacket.COOLDOWN, 0, cooldown, "");
            return;
        }

        DesignationSource source = cameraSource(player);
        if (source == null) {
            CAMERA_DESIGNATION_MODE.remove(id);
            sendCameraMode(player, false, 0);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
            return;
        }

        CameraPointMode mode = pointMode(player);
        CameraPointTarget target = mode == CameraPointMode.SLAVE
                ? resolveSlaveTarget(source, player)
                : resolveCameraPointTarget(source, player, mode);
        if (target == null) {
            sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, mode.label);
            sendCameraPointState(player, mode, false, Vec3.ZERO);
            return;
        }

        PointLockState state = new PointLockState();
        state.mode = mode;
        state.dimension = source.level().dimension();
        state.shipId = target.shipId();
        state.groupShipIds = target.groupShipIds();
        state.shipName = target.shipName();
        state.targetPosition = target.targetPosition();
        state.createdTick = now;
        state.lastSeenTick = now;
        state.lastScanTick = now;
        state.lastLosCheckTick = now;
        state.lastLosGood = true;
        state.lastStatusSentTick = now;
        state.slaveDesignatorId = target.slaveDesignatorId();
        POINT_STATES.put(id, state);

        recordPointDesignation(source, player, state, now);
        sendPointPilotWarnings(source.level(), player, state, now);
        sendStatus(player, LaserDesignationStatusS2CPacket.PAINTED, LOCK_TICKS, 0, state.shipName);
        sendCameraPointState(player, mode, true, state.targetPosition);
    }

    private static void handleExperimentalCameraDesignationTick(ServerPlayer player, ServerLevel level, long now) {
        if (player == null || level == null) return;
        UUID id = player.getUUID();

        int cooldown = estimateCameraCooldownTicks(player, now);
        if (!player.isCreative() && cooldown > 0) {
            if (POINT_STATES.containsKey(id)) {
                clearPointState(player, false, false);
            }
            CAMERA_DESIGNATION_MODE.add(id);
            sendCameraMode(player, true, cooldown);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            if (now % STATUS_SEND_INTERVAL_TICKS == 0) {
                sendStatus(player, LaserDesignationStatusS2CPacket.COOLDOWN, 0, cooldown, "");
            }
            return;
        }

        PointLockState state = POINT_STATES.get(id);
        if (state == null) {
            if (now % STATUS_SEND_INTERVAL_TICKS == 0) {
                CameraPointMode mode = pointMode(player);
                sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, mode.label);
                sendCameraPointState(player, mode, false, Vec3.ZERO);
            }
            return;
        }

        if (now - state.lastScanTick < CAMERA_POINT_SCAN_INTERVAL_TICKS) {
            if (now - state.lastStatusSentTick >= STATUS_SEND_INTERVAL_TICKS) {
                sendStatus(player, LaserDesignationStatusS2CPacket.PAINTED, LOCK_TICKS, 0, state.shipName);
                sendCameraPointState(player, state.mode, true, state.targetPosition);
                state.lastStatusSentTick = now;
            }
            return;
        }
        state.lastScanTick = now;

        DesignationSource source = cameraSource(player);
        if (source == null) {
            clearPointState(player, true, true);
            CAMERA_DESIGNATION_MODE.remove(id);
            int remaining = estimateCameraCooldownTicks(player, now);
            sendCameraMode(player, false, remaining);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
            return;
        }

        if (state.mode == CameraPointMode.SLAVE) {
            LaserDesignation shared = LaserDesignationService.getFreshInfantryPaint(
                    state.dimension, state.slaveDesignatorId, source.frequencyHz(), now);
            if (shared == null || shared.targetPosition() == null) {
                loseCameraPointDesignation(player, true);
                return;
            }
            state.targetPosition = shared.targetPosition();
            state.shipId = shared.targetShipId();
            state.shipName = shared.designatorName() == null || shared.designatorName().isBlank()
                    ? "SLAVE TARGET"
                    : "SLAVE " + shared.designatorName();
        } else if (state.mode == CameraPointMode.FOLLOW) {
            CameraPointTarget target = resolveCameraPointTarget(source, player, CameraPointMode.FOLLOW, state);
            if (target == null) {
                loseCameraPointDesignation(player, true);
                return;
            }
            state.targetPosition = target.targetPosition();
            if (target.shipId() != Long.MIN_VALUE) {
                if (state.shipId == Long.MIN_VALUE || !state.containsAny(target.groupShipIds())) {
                    state.shipId = target.shipId();
                    state.shipName = target.shipName();
                    state.groupShipIds = target.groupShipIds();
                } else {
                    state.groupShipIds = mergeShipGroups(state.groupShipIds, target.groupShipIds());
                }
            }
        } else if (!canMaintainAnchoredPoint(source, player, state, now)) {
            loseCameraPointDesignation(player, true);
            return;
        }

        state.lastSeenTick = now;
        recordPointDesignation(source, player, state, now);
        sendPointPilotWarnings(source.level(), player, state, now);

        if (now - state.lastStatusSentTick >= STATUS_SEND_INTERVAL_TICKS) {
            sendStatus(player, LaserDesignationStatusS2CPacket.PAINTED, LOCK_TICKS, 0, state.shipName);
            sendCameraPointState(player, state.mode, true, state.targetPosition);
            state.lastStatusSentTick = now;
        }
    }

    private static void loseCameraPointDesignation(ServerPlayer player, boolean applyCooldown) {
        if (player == null) return;
        clearPointState(player, applyCooldown, true);
        CAMERA_DESIGNATION_MODE.add(player.getUUID());
        int cooldown = estimateCameraCooldownTicks(player, player.serverLevel().getGameTime());
        sendCameraMode(player, true, cooldown);
        sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
    }

    private static void clearPointState(ServerPlayer player, boolean applyCooldown, boolean notifyLost) {
        if (player == null) return;
        PointLockState state = POINT_STATES.remove(player.getUUID());
        if (state != null) {
            LaserDesignationService.clear(state.dimension, state.shipId, player.getUUID());
            if (!state.groupShipIds.isEmpty()) {
                sendPilotLostWarnings(player.serverLevel(), player, state.groupShipIds, state.shipName);
            }
        }
        if (applyCooldown && state != null && !player.isCreative()) {
            startCameraCooldown(player);
        }
        if (notifyLost && state != null) {
            int cooldown = estimateCameraCooldownTicks(player, player.serverLevel().getGameTime());
            sendStatus(player, LaserDesignationStatusS2CPacket.LOST, LOCK_TICKS, cooldown, state.shipName);
        } else if (state == null) {
            sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
        }
        sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
    }

    private static void recordPointDesignation(DesignationSource source, ServerPlayer player, PointLockState state, long now) {
        if (source == null || player == null || state == null || state.targetPosition == null) return;
        if (state.mode == CameraPointMode.SLAVE) return;
        LaserDesignationService.record(new LaserDesignation(
                source.level().dimension(),
                state.shipId,
                player.getUUID(),
                player.getGameProfile().getName(),
                source.eye(),
                state.targetPosition,
                now,
                false,
                source.frequencyHz(),
                false
        ));
    }

    public static void confirmSoflamPointDesignation(ServerPlayer player) {
        if (player == null || !isUsingScope(player)) return;
        UUID id = player.getUUID();
        if (SOFLAM_POINT_STATES.containsKey(id)) {
            clearSoflamPointState(player, true, true);
            return;
        }
        if (!player.isCreative() && player.getCooldowns().isOnCooldown(ModItems.LASER_DESIGNATOR_SCOPE.get())) return;

        DesignationSource source = handheldSource(player.serverLevel(), player);
        SoflamPointTarget target = resolveSoflamPointTarget(source, player);
        if (source == null || target == null) {
            sendStatus(player, LaserDesignationStatusS2CPacket.SEARCHING, 0, 0, "");
            return;
        }

        long now = source.level().getGameTime();
        SoflamPointState state = new SoflamPointState();
        state.dimension = source.level().dimension();
        state.shipId = target.shipId();
        state.shipName = target.shipName();
        state.targetPosition = target.targetPosition();
        state.shipLocalPosition = target.shipId() == Long.MIN_VALUE
                ? null
                : worldToShipLocal(source.level(), target.shipId(), target.targetPosition());
        state.frequencyHz = source.frequencyHz();
        state.lastSeenTick = now;
        state.lastScanTick = now;
        state.lastStatusSentTick = now;
        SOFLAM_POINT_STATES.put(id, state);
        recordSoflamPoint(source, player, state, now);
        sendStatus(player, LaserDesignationStatusS2CPacket.PAINTED, LOCK_TICKS, 0, state.shipName);
        sendSoflamMarker(player, SoflamPaintMarkerS2CPacket.PAINTED, state.targetPosition);
    }

    private static void handleSoflamPointTick(ServerPlayer player, ServerLevel level, long now) {
        SoflamPointState state = SOFLAM_POINT_STATES.get(player.getUUID());
        if (state == null) return;
        if (now - state.lastScanTick < SCAN_INTERVAL_TICKS) return;
        state.lastScanTick = now;

        DesignationSource source = handheldSource(level, player);
        if (source == null) {
            if (now - state.lastSeenTick > MISS_GRACE_TICKS) clearSoflamPointState(player, true, true);
            return;
        }

        if (state.shipLocalPosition != null && state.shipId != Long.MIN_VALUE) {
            Vec3 movingTarget = shipLocalToWorld(level, state.shipId, state.shipLocalPosition);
            if (movingTarget == null) {
                if (now - state.lastSeenTick > MISS_GRACE_TICKS) clearSoflamPointState(player, true, true);
                return;
            }
            state.targetPosition = movingTarget;
        }

        boolean onReticle = isPointInsideReticle(source.eye(), source.look(), state.targetPosition,
                SOFLAM_RETICLE_HOLD_DEGREES);
        boolean visible = onReticle && hasLineOfSightToTarget(level, player, source.eye(), state.targetPosition,
                source.ownShipId(), state.shipId);
        if (!visible) {
            if (now - state.lastSeenTick > MISS_GRACE_TICKS) clearSoflamPointState(player, true, true);
            return;
        }

        state.frequencyHz = source.frequencyHz();
        state.lastSeenTick = now;
        recordSoflamPoint(source, player, state, now);
        if (now - state.lastStatusSentTick >= STATUS_SEND_INTERVAL_TICKS) {
            sendStatus(player, LaserDesignationStatusS2CPacket.PAINTED, LOCK_TICKS, 0, state.shipName);
            sendSoflamMarker(player, SoflamPaintMarkerS2CPacket.PAINTED, state.targetPosition);
            state.lastStatusSentTick = now;
        }
    }

    private static void recordSoflamPoint(DesignationSource source, ServerPlayer player, SoflamPointState state, long now) {
        LaserDesignationService.record(new LaserDesignation(
                source.level().dimension(), state.shipId, player.getUUID(), player.getGameProfile().getName(),
                source.eye(), state.targetPosition, now, false, state.frequencyHz, true));
    }

    private static void clearSoflamPointState(ServerPlayer player, boolean applyCooldown, boolean notifyLost) {
        if (player == null) return;
        SoflamPointState state = SOFLAM_POINT_STATES.remove(player.getUUID());
        if (state == null) return;
        LaserDesignationService.clear(state.dimension, state.shipId, player.getUUID());
        if (applyCooldown && !player.isCreative()) {
            player.getCooldowns().addCooldown(ModItems.LASER_DESIGNATOR_SCOPE.get(), COOLDOWN_TICKS);
        }
        if (notifyLost) {
            sendStatus(player, LaserDesignationStatusS2CPacket.LOST, LOCK_TICKS,
                    player.isCreative() ? 0 : COOLDOWN_TICKS, state.shipName);
            sendSoflamMarker(player, SoflamPaintMarkerS2CPacket.LOST, state.targetPosition);
        } else {
            sendSoflamMarker(player, SoflamPaintMarkerS2CPacket.CLEAR, Vec3.ZERO);
        }
    }

    private static SoflamPointTarget resolveSoflamPointTarget(DesignationSource source, ServerPlayer player) {
        if (source == null || player == null) return null;
        Vec3 end = source.eye().add(source.look().scale(MAX_RANGE));
        BlockHitResult hit = clipIncludingShips(source.level(), player, source.eye(), end, source.ownShipId());
        if (hit == null || hit.getType() == HitResult.Type.MISS) return null;
        Vec3 point = hit.getLocation();
        if (point.distanceTo(source.eye()) < START_OFFSET) return null;
        long shipId = resolveHitShipId(source.level(), hit, source.ownShipId());
        String name = shipId == Long.MIN_VALUE ? "PAINTED POINT" : "PAINTED VS VEHICLE";
        Ship ship = shipId == Long.MIN_VALUE ? null : findLoadedShip(source.level(), shipId);
        if (ship != null) name = safeShipName(ship);
        return new SoflamPointTarget(shipId, name, point);
    }

    private static CameraPointTarget resolveSlaveTarget(DesignationSource source, ServerPlayer player) {
        if (source == null || player == null) return null;
        LaserDesignation best = null;
        double bestDegrees = Double.POSITIVE_INFINITY;
        long now = source.level().getGameTime();
        for (LaserDesignation designation : LaserDesignationService.getInfantryForFrequency(
                source.level().dimension(), source.frequencyHz(), now)) {
            if (designation == null || designation.targetPosition() == null
                    || player.getUUID().equals(designation.designatorPlayer())) continue;
            Vec3 delta = designation.targetPosition().subtract(source.eye());
            if (delta.lengthSqr() < START_OFFSET * START_OFFSET) continue;
            double degrees = Math.toDegrees(Math.acos(Mth.clamp(delta.normalize().dot(source.look()), -1.0D, 1.0D)));
            if (degrees > SLAVE_SELECT_DEGREES || degrees >= bestDegrees) continue;
            if (!hasLineOfSightToTarget(source.level(), player, source.eye(), designation.targetPosition(),
                    source.ownShipId(), designation.targetShipId())) continue;
            best = designation;
            bestDegrees = degrees;
        }
        if (best == null) return null;
        return new CameraPointTarget(best.targetShipId(), "SLAVE " + best.designatorName(),
                best.targetPosition(), Set.of(), best.designatorPlayer());
    }

    public static LaserDesignation getActiveSlaveDesignation(ServerPlayer player) {
        if (player == null) return null;
        PointLockState state = POINT_STATES.get(player.getUUID());
        if (state == null || state.mode != CameraPointMode.SLAVE || state.slaveDesignatorId == null) return null;
        return LaserDesignationService.getFreshInfantryPaint(state.dimension, state.slaveDesignatorId,
                cameraFrequency(player), player.serverLevel().getGameTime());
    }

    public static void notifySlaveLaunch(ServerPlayer player, LaserDesignation launchedTarget) {
        if (player == null || launchedTarget == null || launchedTarget.designatorPlayer() == null) return;
        LaserDesignation active = getActiveSlaveDesignation(player);
        if (active == null || !active.designatorPlayer().equals(launchedTarget.designatorPlayer())) return;
        ModNetworking.sendToPlayer(player, new FriendlyPaintLaunchS2CPacket(active.designatorPlayer()));
    }

    private static void syncFriendlyPaints(ServerPlayer player, long now) {
        RsCameraViewState.Entry view = RsCameraViewState.get(player);
        if (view == null) return;
        ServerLevel cameraLevel = player.server.getLevel(view.cameraDim());
        if (cameraLevel == null || !(cameraLevel.getBlockEntity(view.cameraPos()) instanceof RsCameraBlockEntity camera)
                || !camera.hasLaserDesignatorUpgrade()) {
            ModNetworking.sendToPlayer(player, new FriendlyPaintSnapshotS2CPacket(List.of(), null));
            return;
        }
        int frequency = camera.getLaserFrequency();
        List<FriendlyPaintSnapshotS2CPacket.Paint> paints = new ArrayList<>();
        for (LaserDesignation designation : LaserDesignationService.getInfantryForFrequency(view.cameraDim(), frequency, now)) {
            if (designation.designatorPlayer() == null || designation.targetPosition() == null
                    || player.getUUID().equals(designation.designatorPlayer())) continue;
            paints.add(new FriendlyPaintSnapshotS2CPacket.Paint(designation.designatorPlayer(), designation.targetPosition()));
            if (paints.size() >= FriendlyPaintSnapshotS2CPacket.MAX_PAINTS) break;
        }
        PointLockState lock = POINT_STATES.get(player.getUUID());
        UUID locked = lock != null && lock.mode == CameraPointMode.SLAVE ? lock.slaveDesignatorId : null;
        ModNetworking.sendToPlayer(player, new FriendlyPaintSnapshotS2CPacket(paints, locked));
    }

    private static int cameraFrequency(ServerPlayer player) {
        RsCameraViewState.Entry view = RsCameraViewState.get(player);
        if (view == null) return LaserFrequency.DEFAULT_HZ;
        ServerLevel level = player.server.getLevel(view.cameraDim());
        if (level != null && level.getBlockEntity(view.cameraPos()) instanceof RsCameraBlockEntity camera) {
            return camera.getLaserFrequency();
        }
        return LaserFrequency.DEFAULT_HZ;
    }

    private static void sendSoflamMarker(ServerPlayer player, int state, Vec3 point) {
        Vec3 safe = point == null ? Vec3.ZERO : point;
        ModNetworking.sendToPlayer(player, new SoflamPaintMarkerS2CPacket(state, safe.x, safe.y, safe.z));
    }

    private static boolean canMaintainAnchoredPoint(DesignationSource source, ServerPlayer player, PointLockState state, long now) {
        if (source == null || player == null || state == null || state.targetPosition == null) return false;
        long ownShipId = source.ownShipId();
        if (now - state.createdTick > POINT_ANCHOR_STARTUP_GRACE_TICKS) {
            if (isPointInsideReticle(source.eye(), source.look(), state.targetPosition)) {
                state.reticleMissScans = 0;
            } else if (++state.reticleMissScans > POINT_ANCHOR_RETICLE_MISS_GRACE_SCANS) {
                return false;
            }
        } else {
            state.reticleMissScans = 0;
        }

        if (now - state.lastLosCheckTick < POINT_LOS_RECHECK_TICKS) {
            return state.losMissChecks <= POINT_ANCHOR_LOS_MISS_GRACE_CHECKS;
        }
        boolean visible = hasLineOfSightToTarget(source.level(), player, source.eye(), state.targetPosition, ownShipId, state.shipId);
        state.lastLosCheckTick = now;
        state.lastLosGood = visible;
        if (visible) {
            state.losMissChecks = 0;
            return true;
        }
        return ++state.losMissChecks <= POINT_ANCHOR_LOS_MISS_GRACE_CHECKS;
    }

    private static boolean isPointInsideReticle(Vec3 eye, Vec3 look, Vec3 point) {
        return isPointInsideReticle(eye, look, point, POINT_RETICLE_HOLD_DEGREES);
    }

    private static boolean isPointInsideReticle(Vec3 eye, Vec3 look, Vec3 point, double maxDegrees) {
        if (eye == null || look == null || point == null || look.lengthSqr() < 1.0E-6D) return false;
        Vec3 toPoint = point.subtract(eye);
        if (toPoint.lengthSqr() < START_OFFSET * START_OFFSET) return false;
        double dot = Mth.clamp(toPoint.normalize().dot(look.normalize()), -1.0D, 1.0D);
        double degrees = Math.toDegrees(Math.acos(dot));
        return degrees <= Math.max(0.0D, maxDegrees);
    }

    private static double followScanRange(Vec3 eye, Vec3 previousTarget) {
        if (eye == null || previousTarget == null) return MAX_RANGE;
        double previousDistance = previousTarget.distanceTo(eye);
        if (!Double.isFinite(previousDistance) || previousDistance <= START_OFFSET) return MAX_RANGE;
        return clamp(previousDistance + FOLLOW_RANGE_GRACE, FOLLOW_MIN_SCAN_RANGE, MAX_RANGE);
    }

    private static CameraPointTarget resolveCameraPointTarget(DesignationSource source, ServerPlayer player, CameraPointMode mode) {
        return resolveCameraPointTarget(source, player, mode, null);
    }

    private static CameraPointTarget resolveCameraPointTarget(DesignationSource source, ServerPlayer player, CameraPointMode mode, PointLockState previousState) {
        if (source == null || player == null || source.look().lengthSqr() < 1.0E-6D) return null;
        ServerLevel level = source.level();
        Vec3 eye = source.eye();
        Vec3 look = source.look().normalize();
        long ownShipId = source.ownShipId();
        double maxRange = mode == CameraPointMode.FOLLOW && previousState != null
                ? followScanRange(eye, previousState.targetPosition)
                : MAX_RANGE;
        Vec3 end = eye.add(look.scale(maxRange));
        BlockHitResult hit = clipIncludingShips(level, player, eye, end, ownShipId);
        if ((hit == null || hit.getType() == HitResult.Type.MISS) && maxRange < MAX_RANGE) {
            end = eye.add(look.scale(MAX_RANGE));
            hit = clipIncludingShips(level, player, eye, end, ownShipId);
        }
        if (hit == null || hit.getType() == HitResult.Type.MISS) return null;

        Vec3 hitLocation = hit.getLocation();
        double distance = hitLocation.distanceTo(eye);
        if (distance < START_OFFSET || distance > MAX_RANGE) return null;

        long shipId = Long.MIN_VALUE;
        Set<Long> group = Set.of();
        String name = mode == CameraPointMode.ANCHOR ? "ANCHOR POINT" : "FOLLOW POINT";

        if (mode == CameraPointMode.FOLLOW) {
            shipId = resolveCachedFollowShipId(level, hitLocation, ownShipId, previousState);
            if (shipId == Long.MIN_VALUE) {
                shipId = resolveHitShipId(level, hit, ownShipId);
            }
            if (shipId == Long.MIN_VALUE) {
                shipId = resolveShipIdNearWorldPoint(level, hitLocation, ownShipId, FOLLOW_VEHICLE_NEAR_RADIUS);
            }
            if (shipId != Long.MIN_VALUE) {
                if (previousState != null && previousState.containsShip(shipId) && !previousState.groupShipIds.isEmpty()) {
                    group = previousState.groupShipIds;
                    shipId = primaryShipId(group, shipId);
                    name = previousState.shipName == null || previousState.shipName.isBlank()
                            ? "FOLLOW VS VEHICLE"
                            : previousState.shipName;
                } else {
                    Ship ship = findLoadedShip(level, shipId);
                    group = buildTargetGroup(level, shipId, ship);
                    shipId = primaryShipId(group, shipId);
                    name = ship == null ? "FOLLOW VS VEHICLE" : "FOLLOW " + safeShipName(ship);
                }
            }
        }

        // clipIncludingShips already returned the first visible collision point for this ray.
        // Running a second full LOS raycast here doubles the VS raycast cost while point painting.
        return new CameraPointTarget(shipId, name, hitLocation, group);
    }

    private static long resolveCachedFollowShipId(ServerLevel level, Vec3 point, long ownShipId, PointLockState previousState) {
        if (level == null || point == null || previousState == null || previousState.groupShipIds.isEmpty()) return Long.MIN_VALUE;
        double margin = FOLLOW_VEHICLE_NEAR_RADIUS;
        AABBdc searchBounds = new AABBd(
                point.x - margin, point.y - margin, point.z - margin,
                point.x + margin, point.y + margin, point.z + margin
        );
        long bestId = Long.MIN_VALUE;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Object rawShip : loadedShipsOrFallback(level, searchBounds)) {
            if (!(rawShip instanceof Ship ship)) continue;
            long id = safeShipId(ship);
            if (id == Long.MIN_VALUE || id == ownShipId || !previousState.containsShip(id)) continue;
            AABBdc aabb = safeWorldAabb(ship);
            if (aabb == null || !isInsideAabb(point, aabb, margin)) continue;
            Vec3 closest = clampToAabb(point, aabb);
            double distance = closest.distanceToSqr(point);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestId = id;
            }
        }
        return bestId;
    }

    private static CameraPointMode pointMode(ServerPlayer player) {
        if (player == null) return CameraPointMode.ANCHOR;
        return CAMERA_POINT_MODES.getOrDefault(player.getUUID(), CameraPointMode.ANCHOR);
    }

    private static DesignationSource handheldSource(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < 1.0E-6D) return null;
        return new DesignationSource(SourceType.HANDHELD, level, eye, look.normalize(), resolveOwnShipId(player),
                LaserFrequency.get(player.getUseItem()));
    }

    private static DesignationSource cameraSource(ServerPlayer player) {
        if (player == null) return null;
        RsCameraViewState.Entry entry = RsCameraViewState.get(player);
        if (entry == null) return null;
        ServerLevel level = player.server.getLevel(entry.cameraDim());
        if (level == null || !level.isLoaded(entry.cameraPos())) return null;
        if (!(level.getBlockEntity(entry.cameraPos()) instanceof RsCameraBlockEntity cameraBe)) return null;
        if (!cameraBe.hasLaserDesignatorUpgrade()) return null;

        Vec3 eye = RsCameraWeaponAimBridge.resolveCameraViewOriginWorld(level, entry.cameraPos());
        float yawOffset = RsCameraAimState.getYaw(player.getUUID());
        float pitchOffset = RsCameraAimState.getPitch(player.getUUID());
        Vec3 look = RsCameraWeaponAimBridge.computeLookWorldFromCamera(level, entry.cameraPos(), yawOffset, pitchOffset);
        if (look == null || look.lengthSqr() < 1.0E-6D) {
            Entity cameraEntity = level.getEntity(entry.cameraEntityId());
            look = cameraEntityLookWorld(level, entry.cameraPos(), cameraEntity);
        }
        if (eye == null || look == null || look.lengthSqr() < 1.0E-6D) return null;
        return new DesignationSource(SourceType.CAMERA, level, eye, look.normalize(), resolveShipIdAtBlock(level, entry.cameraPos()),
                cameraBe.getLaserFrequency());
    }

    private static Vec3 cameraEntityLookWorld(ServerLevel level, BlockPos cameraPos, Entity cameraEntity) {
        if (level == null || cameraPos == null || cameraEntity == null) return null;
        Vec3 look = Vec3.directionFromRotation(cameraEntity.getXRot(), cameraEntity.getYRot());
        if (look == null || look.lengthSqr() < 1.0E-6D) return null;

        try {
            if (ValkyrienSkiesHelper.getShipMountedToData(cameraEntity, null) != null) {
                Vec3 transformed = ValkyrienSkiesHelper.toWorldDirection(level, cameraPos, look);
                if (transformed != null && transformed.lengthSqr() > 1.0E-6D) {
                    return transformed;
                }
            }
        } catch (Throwable ignored) {
        }

        return look;
    }

    private static void removeState(ServerPlayer player, boolean applyCooldown, boolean notifyLost) {
        if (player == null) return;
        boolean cameraModeActive = isCameraDesignationMode(player);
        LockState state = STATES.remove(player.getUUID());
        boolean hadLock = state != null && state.hasTarget();
        SourceType sourceType = state != null ? state.sourceType : (cameraModeActive ? SourceType.CAMERA : SourceType.HANDHELD);
        if (state != null && state.hasTarget()) {
            discardGlareMarker(player.serverLevel(), state);
            LaserDesignationService.clear(player.level().dimension(), state.shipId, player.getUUID());
            sendPilotLostWarnings(player.serverLevel(), player, state.groupShipIds, state.shipName);
            if (state.sourceType == SourceType.HANDHELD) {
                sendSoflamMarker(player, notifyLost ? SoflamPaintMarkerS2CPacket.LOST : SoflamPaintMarkerS2CPacket.CLEAR,
                        state.lastApproxWorldPosition);
            }
        }
        if (state != null && !hadLock) {
            discardGlareMarker(player.serverLevel(), state);
        }
        if (applyCooldown && !player.isCreative() && (hadLock || sourceType == SourceType.CAMERA && cameraModeActive)) {
            if (sourceType == SourceType.CAMERA) {
                startCameraCooldown(player);
            } else {
                player.getCooldowns().addCooldown(ModItems.LASER_DESIGNATOR_SCOPE.get(), COOLDOWN_TICKS);
            }
        }
        if (sourceType == SourceType.CAMERA || cameraModeActive) {
            CAMERA_DESIGNATION_MODE.remove(player.getUUID());
            clearPointState(player, applyCooldown, false);
            int cooldown = estimateCameraCooldownTicks(player, player.serverLevel().getGameTime());
            sendCameraMode(player, false, cooldown);
            sendCameraPointState(player, pointMode(player), false, Vec3.ZERO);
        }
        if (notifyLost && (hadLock || sourceType == SourceType.CAMERA && cameraModeActive)) {
            int cooldown = sourceType == SourceType.CAMERA ? estimateCameraCooldownTicks(player, player.serverLevel().getGameTime()) : COOLDOWN_TICKS;
            sendStatus(player, LaserDesignationStatusS2CPacket.LOST, state == null ? 0 : state.progressTicks, cooldown, state == null ? "" : state.shipName);
        } else if (!hadLock) {
            sendStatus(player, LaserDesignationStatusS2CPacket.CLEAR, 0, 0, "");
        }
    }

    private static void sendStatus(ServerPlayer player, int status, int progressTicks, int cooldownTicks, String shipName) {
        ModNetworking.INSTANCE.send(PacketDistributor.PLAYER.with(() -> player),
                new LaserDesignationStatusS2CPacket(status, Math.max(0, progressTicks), LOCK_TICKS,
                        Math.max(0, cooldownTicks), shipName == null ? "" : shipName));
    }

    private static void discardGlareMarker(ServerLevel level, LockState state) {
        if (level == null || state == null || state.glareEntityId < 0) return;
        try {
            Entity existing = level.getEntity(state.glareEntityId);
            if (existing instanceof LaserDesignatorGlareEntity) {
                existing.discard();
            }
        } catch (Throwable ignored) {
        } finally {
            state.glareEntityId = -1;
        }
    }

    private static boolean isHoldingScope(Player player) {
        return player != null && (isScope(player.getMainHandItem()) || isScope(player.getOffhandItem()));
    }

    private static boolean isUsingScope(Player player) {
        return player != null && player.isUsingItem() && isScope(player.getUseItem());
    }

    private static boolean isScope(ItemStack stack) {
        return stack != null && stack.is(ModItems.LASER_DESIGNATOR_SCOPE.get());
    }

    private static TargetShip resolveTargetShip(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, long ownShipId) {
        if (level == null || player == null || eye == null || look == null) return null;
        if (look.lengthSqr() < 1.0E-6D) return null;
        look = look.normalize();

        double maxDistance = MAX_RANGE;

        return resolveVisibleSurfaceTarget(level, player, eye, look, maxDistance, ownShipId);
    }

    private static TargetShip resolveVisibleSurfaceTarget(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, double maxDistance, long ownShipId) {
        TargetShip center = resolveVisibleSurfaceTargetRay(level, player, eye, look, maxDistance, ownShipId);
        if (center != null) return center;

        Vec3 upHint = Math.abs(look.y) > 0.95D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = look.cross(upHint);
        if (right.lengthSqr() < 1.0E-8D) return null;
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();
        double[] degrees = {RANGE_AID_INNER_DEGREES, RANGE_AID_MID_DEGREES, RANGE_AID_OUTER_DEGREES};
        int[] samples = {4, 8, 8};
        for (int ring = 0; ring < degrees.length; ring++) {
            double angle = Math.toRadians(degrees[ring]);
            double sin = Math.sin(angle);
            double cos = Math.cos(angle);
            int count = samples[ring];
            for (int i = 0; i < count; i++) {
                double theta = (Math.PI * 2.0D * i) / count;
                Vec3 axis = right.scale(Math.cos(theta)).add(up.scale(Math.sin(theta)));
                Vec3 sampleLook = look.scale(cos).add(axis.scale(sin)).normalize();
                TargetShip target = resolveVisibleSurfaceTargetRay(level, player, eye, sampleLook, maxDistance, ownShipId);
                if (target != null) return target;
            }
        }
        return null;
    }

    private static TargetShip resolveVisibleSurfaceTargetRay(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, double maxDistance, long ownShipId) {
        Vec3 end = eye.add(look.scale(maxDistance));
        BlockHitResult hit = clipIncludingShips(level, player, eye, end, ownShipId);
        if (hit == null || hit.getType() == HitResult.Type.MISS) return null;

        Vec3 hitLocation = hit.getLocation();
        double distance = hitLocation.distanceTo(eye);
        if (distance < START_OFFSET || distance > maxDistance) return null;

        long hitShipId = resolveHitShipId(level, hit, ownShipId);
        if (hitShipId == Long.MIN_VALUE || hitShipId == ownShipId) return null;

        Ship hitShip = findLoadedShip(level, hitShipId);
        Set<Long> group = buildTargetGroup(level, hitShipId, hitShip);
        long primaryShipId = primaryShipId(group, hitShipId);
        String name = hitShip == null ? "VS Vehicle" : safeShipName(hitShip);
        return new TargetShip(primaryShipId, name, hitLocation, group);
    }

    private static TargetShip resolveConeTarget(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, double maxDistance, long ownShipId, SightLine sightLine) {
        Vec3 end = eye.add(look.scale(maxDistance));
        double searchRadius = aimMarginForDistance(maxDistance) + BROAD_SEARCH_EXTRA;
        AABBdc searchBounds = new AABBd(
                Math.min(eye.x, end.x) - searchRadius,
                Math.min(eye.y, end.y) - searchRadius,
                Math.min(eye.z, end.z) - searchRadius,
                Math.max(eye.x, end.x) + searchRadius,
                Math.max(eye.y, end.y) + searchRadius,
                Math.max(eye.z, end.z) + searchRadius
        );

        Iterable<?> ships = loadedShipsOrFallback(level, searchBounds);

        TargetCandidate best = null;
        for (Object rawShip : ships) {
            if (!(rawShip instanceof Ship ship)) continue;
            long id;
            try {
                id = ship.getId();
            } catch (Throwable ignored) {
                continue;
            }
            if (id == ownShipId) continue;

            TargetCandidate candidate = scoreShipTarget(level, player, ship, eye, look, maxDistance, ownShipId, sightLine);
            if (candidate != null && (best == null || candidate.score() < best.score())) {
                best = candidate;
            }
        }
        return best == null ? null : new TargetShip(best.shipId(), best.shipName(), best.approxWorldPosition());
    }

    private static Iterable<?> loadedShipsOrFallback(ServerLevel level, AABBdc searchBounds) {
        if (level == null) return List.of();
        if (isFiniteAabb(searchBounds)) {
            try {
                return VSGameUtilsKt.getShipsIntersecting(level, searchBounds);
            } catch (Throwable ignored) {
            }
        }
        try {
            var shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
            if (shipWorld != null) {
                return loadedShipCache(level).ships();
            }
        } catch (Throwable ignored) {
        }
        return List.of();
    }

    private static long resolveHitShipId(ServerLevel level, BlockHitResult hit, long ownShipId) {
        if (level == null || hit == null || hit.getType() == HitResult.Type.MISS) return Long.MIN_VALUE;

        BlockPos hitPos = hit.getBlockPos();
        long direct = resolveShipIdAtBlock(level, hitPos);
        if (direct != Long.MIN_VALUE) return direct;

        boolean shipyard = isShipyardBlock(level, hitPos);
        if (!shipyard && isSolidWorldBlock(level, hitPos)) {
            return Long.MIN_VALUE;
        }

        return resolveShipIdNearWorldPoint(level, hit.getLocation(), ownShipId);
    }

    private static long resolveShipIdNearWorldPoint(ServerLevel level, Vec3 point, long ownShipId) {
        return resolveShipIdNearWorldPoint(level, point, ownShipId, 2.0D);
    }

    private static long resolveShipIdNearWorldPoint(ServerLevel level, Vec3 point, long ownShipId, double radius) {
        if (level == null || point == null) return Long.MIN_VALUE;
        double searchRadius = Math.max(0.5D, radius);
        AABBdc searchBounds = new AABBd(
                point.x - searchRadius, point.y - searchRadius, point.z - searchRadius,
                point.x + searchRadius, point.y + searchRadius, point.z + searchRadius
        );

        long bestId = Long.MIN_VALUE;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Object rawShip : loadedShipsOrFallback(level, searchBounds)) {
            if (!(rawShip instanceof Ship ship)) continue;
            long id = safeShipId(ship);
            if (id == Long.MIN_VALUE || id == ownShipId) continue;
            AABBdc aabb = safeWorldAabb(ship);
            if (aabb == null || !isInsideAabb(point, aabb, searchRadius)) continue;
            Vec3 closest = clampToAabb(point, aabb);
            double distance = closest.distanceToSqr(point);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestId = id;
            }
        }
        return bestId;
    }

    private static Ship findLoadedShip(ServerLevel level, long shipId) {
        if (level == null || shipId == Long.MIN_VALUE) return null;
        return loadedShipCache(level).byId().get(shipId);
    }

    private static Vec3 worldToShipLocal(ServerLevel level, long shipId, Vec3 worldPoint) {
        Ship ship = findLoadedShip(level, shipId);
        if (ship == null || worldPoint == null) return null;
        try {
            return VectorConversionsMCKt.toMinecraft(
                    ship.getWorldToShip().transformPosition(VectorConversionsMCKt.toJOML(worldPoint)));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vec3 shipLocalToWorld(ServerLevel level, long shipId, Vec3 localPoint) {
        Ship ship = findLoadedShip(level, shipId);
        if (ship == null || localPoint == null) return null;
        try {
            return VectorConversionsMCKt.toMinecraft(
                    ship.getShipToWorld().transformPosition(VectorConversionsMCKt.toJOML(localPoint)));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static LoadedShipCache loadedShipCache(ServerLevel level) {
        ResourceKey<Level> dimension = level.dimension();
        long now = level.getGameTime();
        LoadedShipCache cached = LOADED_SHIP_CACHE.get(dimension);
        if (cached != null && cached.tick() == now) return cached;

        List<Ship> ships = new ArrayList<>();
        Map<Long, Ship> byId = new HashMap<>();
        try {
            var shipWorld = VSGameUtilsKt.getShipObjectWorld(level);
            if (shipWorld != null) {
                for (Object rawShip : shipWorld.getLoadedShips()) {
                    if (!(rawShip instanceof Ship ship)) continue;
                    long id = safeShipId(ship);
                    if (id == Long.MIN_VALUE) continue;
                    ships.add(ship);
                    byId.put(id, ship);
                }
            }
        } catch (Throwable ignored) {
        }

        LoadedShipCache fresh = new LoadedShipCache(now, List.copyOf(ships), Map.copyOf(byId));
        LOADED_SHIP_CACHE.put(dimension, fresh);
        return fresh;
    }

    private static boolean isFiniteAabb(AABBdc aabb) {
        return aabb != null
                && Double.isFinite(aabb.minX()) && Double.isFinite(aabb.minY()) && Double.isFinite(aabb.minZ())
                && Double.isFinite(aabb.maxX()) && Double.isFinite(aabb.maxY()) && Double.isFinite(aabb.maxZ());
    }

    private static Set<Long> buildTargetGroup(ServerLevel level, long hitShipId, Ship hitShip) {
        Set<Long> group = new HashSet<>();
        if (hitShipId != Long.MIN_VALUE) group.add(hitShipId);
        AABBdc base = hitShip == null ? null : safeWorldAabb(hitShip);
        if (base == null) return Set.copyOf(group);

        AABBdc searchBounds = inflatedAabb(base, TARGET_GROUP_AABB_MARGIN);
        for (Object rawShip : loadedShipsOrFallback(level, searchBounds)) {
            if (!(rawShip instanceof Ship ship)) continue;
            long id = safeShipId(ship);
            if (id == Long.MIN_VALUE) continue;
            AABBdc aabb = safeWorldAabb(ship);
            if (aabb != null && aabbsTouch(searchBounds, aabb)) {
                group.add(id);
            }
        }
        return Set.copyOf(group);
    }

    private static boolean aabbsTouch(AABBdc a, AABBdc b) {
        return a != null && b != null
                && a.maxX() >= b.minX() && a.minX() <= b.maxX()
                && a.maxY() >= b.minY() && a.minY() <= b.maxY()
                && a.maxZ() >= b.minZ() && a.minZ() <= b.maxZ();
    }

    private static long primaryShipId(Set<Long> group, long fallback) {
        long best = fallback;
        if (group != null) {
            for (long id : group) {
                if (best == Long.MIN_VALUE || id < best) best = id;
            }
        }
        return best;
    }

    private static Set<Long> mergeShipGroups(Set<Long> a, Set<Long> b) {
        if ((a == null || a.isEmpty()) && (b == null || b.isEmpty())) return Set.of();
        Set<Long> merged = new HashSet<>();
        if (a != null) merged.addAll(a);
        if (b != null) merged.addAll(b);
        return Set.copyOf(merged);
    }

    private static TargetCandidate scoreShipTarget(ServerLevel level, ServerPlayer player, Ship ship, Vec3 eye, Vec3 look, double maxDistance, long ownShipId, SightLine sightLine) {
        AABBdc worldAabb = safeWorldAabb(ship);
        if (worldAabb != null) {
            return scoreAabbTarget(level, player, ship, worldAabb, eye, look, maxDistance, ownShipId, sightLine);
        }
        return scorePointTarget(level, player, ship, approximateShipPosition(ship, eye), eye, look, maxDistance, ownShipId, sightLine);
    }

    private static TargetCandidate scoreAabbTarget(ServerLevel level, ServerPlayer player, Ship ship, AABBdc aabb, Vec3 eye, Vec3 look, double maxDistance, long ownShipId, SightLine sightLine) {
        double distanceHint = distanceToAabbCenter(aabb, eye, look);
        if (distanceHint < START_OFFSET || distanceHint > maxDistance) return null;

        double aimMargin = aimMarginForDistance(distanceHint);
        AABBdc aimBox = inflatedAabb(aabb, aimMargin);
        Double alongRay = rayAabbDistance(eye, look, aimBox, maxDistance);
        if (alongRay == null) return null;

        Vec3 linePoint = eye.add(look.scale(alongRay));
        Vec3 closestOnShip = clampToAabb(linePoint, aabb);
        double missDistance = closestOnShip.distanceTo(linePoint);
        if (!passesSightLineGate(sightLine, alongRay, ship.getId(), aabb)) return null;
        if (!hasLineOfSightToTarget(level, player, eye, closestOnShip, ownShipId, ship.getId())) return null;

        double score = missDistance + alongRay * 0.001D;
        return new TargetCandidate(ship.getId(), safeShipName(ship), closestOnShip, score);
    }

    private static TargetCandidate scorePointTarget(ServerLevel level, ServerPlayer player, Ship ship, Vec3 point, Vec3 eye, Vec3 look, double maxDistance, long ownShipId, SightLine sightLine) {
        double alongRay = point.subtract(eye).dot(look);
        if (alongRay < START_OFFSET || alongRay > maxDistance) return null;

        Vec3 linePoint = eye.add(look.scale(alongRay));
        double missDistance = point.distanceTo(linePoint);
        double allowedMiss = aimMarginForDistance(alongRay);
        if (missDistance > allowedMiss) return null;
        if (!passesSightLineGate(sightLine, alongRay, ship.getId(), null)) return null;
        if (!hasLineOfSightToTarget(level, player, eye, point, ownShipId, ship.getId())) return null;

        double score = missDistance + alongRay * 0.001D;
        return new TargetCandidate(ship.getId(), safeShipName(ship), point, score);
    }

    private static AABBdc safeWorldAabb(Ship ship) {
        try {
            AABBdc aabb = ship.getWorldAABB();
            if (aabb == null) return null;
            if (!Double.isFinite(aabb.minX()) || !Double.isFinite(aabb.minY()) || !Double.isFinite(aabb.minZ())) return null;
            if (!Double.isFinite(aabb.maxX()) || !Double.isFinite(aabb.maxY()) || !Double.isFinite(aabb.maxZ())) return null;
            if (aabb.maxX() < aabb.minX() || aabb.maxY() < aabb.minY() || aabb.maxZ() < aabb.minZ()) return null;
            return aabb;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vec3 clampToAabb(Vec3 point, AABBdc aabb) {
        return new Vec3(
                clamp(point.x, aabb.minX(), aabb.maxX()),
                clamp(point.y, aabb.minY(), aabb.maxY()),
                clamp(point.z, aabb.minZ(), aabb.maxZ())
        );
    }

    private static AABBdc inflatedAabb(AABBdc aabb, double margin) {
        double safeMargin = Math.max(0.0D, margin);
        return new AABBd(
                aabb.minX() - safeMargin,
                aabb.minY() - safeMargin,
                aabb.minZ() - safeMargin,
                aabb.maxX() + safeMargin,
                aabb.maxY() + safeMargin,
                aabb.maxZ() + safeMargin
        );
    }

    private static Double rayAabbDistance(Vec3 origin, Vec3 direction, AABBdc aabb, double maxDistance) {
        double tMin = START_OFFSET;
        double tMax = maxDistance;

        double[] originValues = {origin.x, origin.y, origin.z};
        double[] directionValues = {direction.x, direction.y, direction.z};
        double[] minValues = {aabb.minX(), aabb.minY(), aabb.minZ()};
        double[] maxValues = {aabb.maxX(), aabb.maxY(), aabb.maxZ()};

        for (int axis = 0; axis < 3; axis++) {
            double dir = directionValues[axis];
            double o = originValues[axis];
            double min = minValues[axis];
            double max = maxValues[axis];

            if (Math.abs(dir) < 1.0E-8D) {
                if (o < min || o > max) return null;
                continue;
            }

            double t1 = (min - o) / dir;
            double t2 = (max - o) / dir;
            if (t1 > t2) {
                double tmp = t1;
                t1 = t2;
                t2 = tmp;
            }
            tMin = Math.max(tMin, t1);
            tMax = Math.min(tMax, t2);
            if (tMax < tMin) return null;
        }

        return tMin <= maxDistance ? tMin : null;
    }

    private static double distanceToAabbCenter(AABBdc aabb, Vec3 eye, Vec3 look) {
        Vec3 center = new Vec3(
                (aabb.minX() + aabb.maxX()) * 0.5D,
                (aabb.minY() + aabb.maxY()) * 0.5D,
                (aabb.minZ() + aabb.maxZ()) * 0.5D
        );
        return center.subtract(eye).dot(look);
    }

    private static boolean hasLineOfSightToTarget(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 targetPoint, long ownShipId, long targetShipId) {
        Vec3 delta = targetPoint.subtract(eye);
        double targetDistance = delta.length();
        if (targetDistance <= START_OFFSET) return false;

        Vec3 direction = delta.normalize();
        Vec3 from = eye;
        for (int i = 0; i < MAX_IGNORED_LOS_HITS; i++) {
            BlockHitResult hit = clipIncludingShips(level, player, from, targetPoint, ownShipId);
            if (hit.getType() == HitResult.Type.MISS) return true;

            BlockPos hitPos = hit.getBlockPos();
            Vec3 hitLocation = hit.getLocation();
            double hitDistance = hitLocation.distanceTo(eye);
            long hitShipId = resolveShipIdAtBlock(level, hitPos);

            if (hitDistance >= targetDistance - LOS_TARGET_EPSILON) {
                return true;
            }

            if (hitShipId == targetShipId && targetDistance - hitDistance <= SIGHTLINE_TARGET_HIT_ALLOWANCE) {
                return true;
            }

            if (hitShipId == ownShipId) {
                from = hitLocation.add(direction.scale(LOS_TARGET_EPSILON));
                if (from.distanceTo(eye) >= targetDistance) return true;
                continue;
            }

            return false;
        }
        return false;
    }

    private static boolean canKeepStickyTarget(ServerLevel level, ServerPlayer player, Vec3 sourceEye, long ownShipId, LockState state) {
        if (level == null || player == null || state == null || !state.hasTarget()) return false;
        return hasLineOfSightToTarget(level, player, sourceEye == null ? player.getEyePosition(1.0F) : sourceEye,
                state.lastApproxWorldPosition, ownShipId, state.shipId);
    }

    private static SightLine resolveSightLine(ServerLevel level, ServerPlayer player, Vec3 eye, Vec3 look, double maxDistance, long ownShipId) {
        Vec3 end = eye.add(look.scale(maxDistance));
        Vec3 from = eye;
        for (int i = 0; i < MAX_IGNORED_LOS_HITS; i++) {
            BlockHitResult hit = clipIncludingShips(level, player, from, end, ownShipId);
            if (hit.getType() == HitResult.Type.MISS) return SightLine.clear();

            Vec3 location = hit.getLocation();
            double distance = location.distanceTo(eye);
            long shipId = resolveShipIdAtBlock(level, hit.getBlockPos());
            if (shipId == ownShipId) {
                from = location.add(look.scale(LOS_TARGET_EPSILON));
                if (from.distanceTo(eye) >= maxDistance) return SightLine.clear();
                continue;
            }
            return new SightLine(true, distance, shipId, location);
        }
        return SightLine.blockedAt(eye.add(look.scale(START_OFFSET)), START_OFFSET);
    }

    private static boolean passesSightLineGate(SightLine sightLine, double candidateDistance, long targetShipId, AABBdc targetAabb) {
        if (sightLine == null || !sightLine.blocked()) return true;

        if (sightLine.distance() > candidateDistance + SIGHTLINE_TARGET_HIT_ALLOWANCE) {
            return true;
        }

        boolean hitTarget = sightLine.shipId() == targetShipId
                || (targetAabb != null && isInsideAabb(sightLine.location(), targetAabb, SIGHTLINE_TARGET_AABB_MARGIN));
        return hitTarget && sightLine.distance() + SIGHTLINE_TARGET_HIT_ALLOWANCE >= candidateDistance;
    }

    private static BlockHitResult clipIncludingShips(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to, long ownShipId) {
        ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        try {
            Long excludedShipId = ownShipId == Long.MIN_VALUE ? null : ownShipId;
            return RaycastUtilsKt.clipIncludeShips(level, context, false, excludedShipId);
        } catch (Throwable ignored) {
            return level.clip(context);
        }
    }

    private static boolean isInsideAabb(Vec3 point, AABBdc aabb, double margin) {
        if (point == null || aabb == null) return false;
        double safeMargin = Math.max(0.0D, margin);
        return point.x >= aabb.minX() - safeMargin && point.x <= aabb.maxX() + safeMargin
                && point.y >= aabb.minY() - safeMargin && point.y <= aabb.maxY() + safeMargin
                && point.z >= aabb.minZ() - safeMargin && point.z <= aabb.maxZ() + safeMargin;
    }

    private static double aimMarginForDistance(double distance) {
        return clamp(MIN_AIM_MARGIN + distance * AIM_MARGIN_PER_BLOCK, MIN_AIM_MARGIN, MAX_AIM_MARGIN);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long resolveShipIdAtBlock(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return Long.MIN_VALUE;
        try {
            Ship ship = ValkyrienSkies.getShipManagingBlock(level, pos.getX(), pos.getY(), pos.getZ());
            if (ship != null) return ship.getId();
        } catch (Throwable ignored) {
        }
        try {
            Ship ship = ValkyrienSkies.getShipManagingBlock(level, pos);
            if (ship != null) return ship.getId();
        } catch (Throwable ignored) {
        }
        try {
            Ship ship = VSGameUtilsKt.getShipManagingPos(level, pos);
            if (ship != null) return ship.getId();
        } catch (Throwable ignored) {
        }
        try {
            Ship ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
            if (ship != null) return ship.getId();
        } catch (Throwable ignored) {
        }
        return Long.MIN_VALUE;
    }

    private static long safeShipId(Ship ship) {
        try {
            return ship == null ? Long.MIN_VALUE : ship.getId();
        } catch (Throwable ignored) {
            return Long.MIN_VALUE;
        }
    }

    private static boolean isShipyardBlock(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return false;
        try {
            return VSGameUtilsKt.isBlockInShipyard(level, pos);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSolidWorldBlock(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) return false;
        try {
            BlockState state = level.getBlockState(pos);
            return state != null && !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isBlockOnShip(ServerLevel level, BlockPos pos, long shipId) {
        if (level == null || pos == null || shipId == Long.MIN_VALUE) return false;
        try {
            Ship ship = ValkyrienSkies.getShipManagingBlock(level, pos.getX(), pos.getY(), pos.getZ());
            return ship != null && ship.getId() == shipId;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static long resolveOwnShipId(ServerPlayer player) {
        try {
            Ship ship = null;
            Entity vehicle = player.getVehicle();
            if (vehicle != null) ship = ValkyrienSkies.getShipManagingEntity(vehicle);
            if (ship == null) ship = ValkyrienSkies.getShipManagingEntity(player);
            return ship == null ? Long.MIN_VALUE : ship.getId();
        } catch (Throwable ignored) {
            return Long.MIN_VALUE;
        }
    }

    private static String safeShipName(Ship ship) {
        try {
            String slug = ship.getSlug();
            if (slug != null && !slug.isBlank()) return slug;
        } catch (Throwable ignored) {
        }
        try {
            return "Ship " + ship.getId();
        } catch (Throwable ignored) {
            return "VS Vehicle";
        }
    }

    private static Vec3 approximateShipPosition(Ship ship, Vec3 fallback) {
        try {
            var tx = ship.getTransform();
            if (tx != null && tx.getPositionInWorld() != null) {
                var p = tx.getPositionInWorld();
                return new Vec3(p.x(), p.y(), p.z());
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static void updateGlareMarker(ServerLevel level, ServerPlayer player, LockState state) {
        if (level == null || player == null || state == null) return;
        try {
            Entity existing = state.glareEntityId >= 0 ? level.getEntity(state.glareEntityId) : null;
            LaserDesignatorGlareEntity glare;
            if (existing instanceof LaserDesignatorGlareEntity marker && marker.isAlive()) {
                glare = marker;
            } else {
                glare = new LaserDesignatorGlareEntity(ModEntities.LASER_DESIGNATOR_GLARE.get(), level);
                glare.setOwnerUuid(player.getUUID());
                glare.snapToDesignator(player);
                level.addFreshEntity(glare);
                state.glareEntityId = glare.getId();
            }
            glare.snapToDesignator(player);
        } catch (Throwable ignored) {
        }
    }

    private static void sendPilotWarnings(ServerLevel level, ServerPlayer designator, Set<Long> targetShipIds, boolean locked, String shipName, long now, LockState state) {
        if (now - state.lastPilotWarningSentTick < PILOT_WARNING_SEND_INTERVAL_TICKS) return;
        int warnState = locked ? LaserDesignationWarningS2CPacket.PAINT_LOCKED : LaserDesignationWarningS2CPacket.BEING_PAINTED;
        String source = "";
        for (ServerPlayer candidate : level.players()) {
            if (candidate == null || candidate == designator) continue;
            if (isPilotOnAnyShip(candidate, targetShipIds)) {
                ModNetworking.INSTANCE.send(PacketDistributor.PLAYER.with(() -> candidate),
                        new LaserDesignationWarningS2CPacket(warnState, 15, source));
            }
        }
        state.lastPilotWarningSentTick = now;
    }

    private static void sendPointPilotWarnings(ServerLevel level, ServerPlayer designator, PointLockState state, long now) {
        if (level == null || state == null || state.groupShipIds.isEmpty()) return;
        if (now - state.lastPilotWarningSentTick < PILOT_WARNING_SEND_INTERVAL_TICKS) return;
        String source = "";
        for (ServerPlayer candidate : level.players()) {
            if (candidate == null || candidate == designator) continue;
            if (isPilotOnAnyShip(candidate, state.groupShipIds)) {
                ModNetworking.INSTANCE.send(PacketDistributor.PLAYER.with(() -> candidate),
                        new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.PAINT_LOCKED, 15, source));
            }
        }
        state.lastPilotWarningSentTick = now;
    }

    private static void sendPilotLostWarnings(ServerLevel level, ServerPlayer designator, Set<Long> targetShipIds, String shipName) {
        if (level == null) return;
        String source = "";
        for (ServerPlayer candidate : level.players()) {
            if (candidate == null || candidate == designator) continue;
            if (isPilotOnAnyShip(candidate, targetShipIds)) {
                ModNetworking.INSTANCE.send(PacketDistributor.PLAYER.with(() -> candidate),
                        new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.LOST, LOST_DISPLAY_TICKS, source));
            }
        }
    }

    private static boolean isPilotOnAnyShip(ServerPlayer player, Set<Long> shipIds) {
        if (shipIds == null || shipIds.isEmpty()) return false;
        for (long shipId : shipIds) {
            if (isPilotOnShip(player, shipId)) return true;
        }
        return false;
    }

    private static boolean isPilotOnShip(ServerPlayer player, long shipId) {
        if (player == null || player.getVehicle() == null) return false;
        try {
            Ship ship = ValkyrienSkies.getShipManagingEntity(player.getVehicle());
            if (ship == null) ship = ValkyrienSkies.getShipManagingEntity(player);
            if (ship != null && ship.getId() == shipId) return true;
        } catch (Throwable ignored) {
        }

        try {
            Entity seat = player.getVehicle();
            var tag = seat.getPersistentData();
            if (tag != null && tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
                int x = (int) Math.floor(tag.getDouble("ControlX"));
                int y = (int) Math.floor(tag.getDouble("ControlY"));
                int z = (int) Math.floor(tag.getDouble("ControlZ"));
                Ship controlShip = ValkyrienSkies.getShipManagingBlock(player.level(), x, y, z);
                if (controlShip != null && controlShip.getId() == shipId) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private enum CameraPointMode {
        ANCHOR("ANCHOR"),
        FOLLOW("FOLLOW"),
        SLAVE("SLAVE");

        private final String label;

        CameraPointMode(String label) {
            this.label = label;
        }
    }

    private static final class PointLockState {
        CameraPointMode mode = CameraPointMode.ANCHOR;
        net.minecraft.resources.ResourceKey<Level> dimension = Level.OVERWORLD;
        long shipId = Long.MIN_VALUE;
        Set<Long> groupShipIds = Set.of();
        String shipName = "ANCHOR POINT";
        Vec3 targetPosition = Vec3.ZERO;
        long createdTick = -9999L;
        long lastSeenTick = -9999L;
        long lastScanTick = -9999L;
        long lastLosCheckTick = -9999L;
        long lastStatusSentTick = -9999L;
        long lastPilotWarningSentTick = -9999L;
        boolean lastLosGood = true;
        int reticleMissScans;
        int losMissChecks;
        UUID slaveDesignatorId;

        boolean containsShip(long id) {
            return id != Long.MIN_VALUE && (shipId == id || groupShipIds.contains(id));
        }

        boolean containsAny(Set<Long> ids) {
            if (ids == null || ids.isEmpty()) return false;
            for (long id : ids) {
                if (containsShip(id)) return true;
            }
            return false;
        }
    }

    private static final class LockState {
        long shipId = Long.MIN_VALUE;
        Set<Long> groupShipIds = Set.of();
        String shipName = "";
        SourceType sourceType = SourceType.HANDHELD;
        int progressTicks = 0;
        boolean locked = false;
        long lastScanTick = -9999L;
        long lastSeenTick = -9999L;
        long lastStatusSentTick = -9999L;
        long lastPilotWarningSentTick = -9999L;
        Vec3 lastApproxWorldPosition = Vec3.ZERO;
        int glareEntityId = -1;

        boolean hasTarget() {
            return shipId != Long.MIN_VALUE;
        }

        boolean containsShip(long id) {
            return id != Long.MIN_VALUE && (shipId == id || groupShipIds.contains(id));
        }

        boolean matches(TargetShip target) {
            if (target == null || !hasTarget()) return false;
            if (containsShip(target.shipId())) return true;
            for (long id : target.groupShipIds()) {
                if (containsShip(id)) return true;
            }
            return false;
        }
    }

    private enum SourceType {
        HANDHELD,
        CAMERA
    }

    private record DesignationSource(SourceType sourceType, ServerLevel level, Vec3 eye, Vec3 look, long ownShipId,
                                     int frequencyHz) {}

    private record TargetShip(long shipId, String shipName, Vec3 approxWorldPosition, Set<Long> groupShipIds) {
        TargetShip(long shipId, String shipName, Vec3 approxWorldPosition) {
            this(shipId, shipName, approxWorldPosition, shipId == Long.MIN_VALUE ? Set.of() : Set.of(shipId));
        }

        TargetShip {
            groupShipIds = groupShipIds == null || groupShipIds.isEmpty()
                    ? (shipId == Long.MIN_VALUE ? Set.of() : Set.of(shipId))
                    : Set.copyOf(groupShipIds);
        }
    }

    private record TargetCandidate(long shipId, String shipName, Vec3 approxWorldPosition, double score) {}

    private record CameraPointTarget(long shipId, String shipName, Vec3 targetPosition, Set<Long> groupShipIds,
                                     UUID slaveDesignatorId) {
        CameraPointTarget(long shipId, String shipName, Vec3 targetPosition, Set<Long> groupShipIds) {
            this(shipId, shipName, targetPosition, groupShipIds, null);
        }

        CameraPointTarget {
            groupShipIds = groupShipIds == null ? Set.of() : Set.copyOf(groupShipIds);
        }
    }

    private static final class SoflamPointState {
        ResourceKey<Level> dimension = Level.OVERWORLD;
        long shipId = Long.MIN_VALUE;
        String shipName = "PAINTED POINT";
        Vec3 targetPosition = Vec3.ZERO;
        Vec3 shipLocalPosition;
        int frequencyHz = LaserFrequency.DEFAULT_HZ;
        long lastSeenTick = -9999L;
        long lastScanTick = -9999L;
        long lastStatusSentTick = -9999L;
    }

    private record SoflamPointTarget(long shipId, String shipName, Vec3 targetPosition) {
    }

    private record LoadedShipCache(long tick, List<Ship> ships, Map<Long, Ship> byId) {}

    private record SightLine(boolean blocked, double distance, long shipId, Vec3 location) {
        static SightLine clear() {
            return new SightLine(false, Double.POSITIVE_INFINITY, Long.MIN_VALUE, Vec3.ZERO);
        }

        static SightLine blockedAt(Vec3 location, double distance) {
            return new SightLine(true, distance, Long.MIN_VALUE, location == null ? Vec3.ZERO : location);
        }
    }
}
