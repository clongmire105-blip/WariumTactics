package com.grenadeMod.compat.aws;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import net.mcreator.valkyrienwarium.ships.ForceInducedShips;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;

import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side cache for WariumVS advanced warning system HUD display.
 * The warning block still performs its native detection; this cache only mirrors the detected urgency
 * so the pilot HUD can render it without running any client-side scan.
 */
public final class MissileWarningHudService {
    private MissileWarningHudService() {}

    private static final ResourceLocation ADVANCED_WARNING_SYSTEM = new ResourceLocation("valkyrien_warium", "advanced_warning_system");
    private static final ResourceLocation IR_MISSILE = new ResourceLocation("crusty_chunks", "ir_missile");
    private static final ResourceLocation SEEKER_SPEAR = new ResourceLocation("crusty_chunks", "seeker_spear_missile_projectile");
    private static final ResourceLocation RADAR_SPEAR = new ResourceLocation("crusty_chunks", "radar_spear_missile_projectile");
    private static final ResourceLocation LARGE_RADAR = new ResourceLocation("crusty_chunks", "large_radar_missile_projectile");

    private static final double DETECTION_RADIUS = 200.0D;
    private static final long CACHE_TTL_TICKS = 40L;
    private static final long WARNING_SCAN_INTERVAL_TICKS = 4L;

    private static final Map<WarningKey, CachedWarning> WARNING_CACHE = new ConcurrentHashMap<>();

    /** Called by the LockWarningTickProcedure mixin. */
    public static void recordWarningTick(LevelAccessor world, BlockPos warningPos) {
        if (!(world instanceof ServerLevel level) || warningPos == null) return;
        if (!isAdvancedWarningSystem(level.getBlockState(warningPos))) return;

        long now = level.getGameTime();
        WarningKey key = new WarningKey(level.dimension().location(), warningPos.immutable());
        CachedWarning previous = WARNING_CACHE.get(key);
        if (previous != null && now - previous.tick() < WARNING_SCAN_INTERVAL_TICKS) return;

        Vec3 sensorWorld = worldPosForSensor(level, warningPos);
        CachedWarning best = computeCurrentWarning(level, warningPos, sensorWorld, now);
        // Cache clear scans too. Otherwise an idle warning system repeats the full
        // 400-block entity query for every HUD request and every native block tick.
        WARNING_CACHE.put(key, best);
    }

    public static MissileWarningHudSnapshot buildForControl(ServerLevel level, BlockPos controlPos) {
        if (level == null || controlPos == null) return MissileWarningHudSnapshot.none();

        MissileWarningLinkSavedData links = MissileWarningLinkSavedData.get(level);
        links.pruneInvalidFor(level, controlPos);
        Set<BlockPos> warningBlocks = links.getLinkedWarnings(controlPos);
        if (warningBlocks.isEmpty()) return MissileWarningHudSnapshot.none();

        long now = level.getGameTime();
        MissileWarningHudSnapshot best = MissileWarningHudSnapshot.none();

        for (BlockPos warningPos : warningBlocks) {
            if (!level.hasChunkAt(warningPos)) continue;
            if (!isAdvancedWarningSystem(level.getBlockState(warningPos))) continue;

            WarningKey key = new WarningKey(level.dimension().location(), warningPos);
            CachedWarning cached = WARNING_CACHE.get(key);
            // Refresh only stale/missing entries; recordWarningTick applies its own
            // short scan throttle for native ticks and concurrent HUD requests.
            if (cached == null || now - cached.tick() >= WARNING_SCAN_INTERVAL_TICKS) {
                recordWarningTick(level, warningPos);
                cached = WARNING_CACHE.get(key);
            }
            if (cached == null || now - cached.tick() > CACHE_TTL_TICKS) continue;

            if (cached.urgency() > best.urgency()
                    || (cached.urgency() == best.urgency() && cached.distance() < best.distance())) {
                best = new MissileWarningHudSnapshot(cached.urgency(), cached.distance(), cached.label(), cached.tick());
            }
        }

        return best;
    }

    private static CachedWarning computeCurrentWarning(ServerLevel level, BlockPos warningPos, Vec3 sensorWorld, long now) {
        CachedWarning physicalMissile = level.getEntitiesOfClass(Entity.class, new AABB(sensorWorld, sensorWorld).inflate(DETECTION_RADIUS), MissileWarningHudService::isWarningRelevantEntity)
                .stream()
                .map(entity -> toWarning(level, warningPos, sensorWorld, now, entity))
                .filter(w -> w.urgency() > 0)
                .max(Comparator.comparingInt(CachedWarning::urgency).thenComparing(w -> -w.distance()))
                .orElse(new CachedWarning(0, 0.0D, "", now));

        CachedWarning nativeRadarPing = nativeRadarPingWarning(level, warningPos, now);
        if (nativeRadarPing.urgency() > physicalMissile.urgency()) {
            return nativeRadarPing;
        }
        if (nativeRadarPing.urgency() == physicalMissile.urgency()
                && nativeRadarPing.urgency() > 0
                && nativeRadarPing.distance() < physicalMissile.distance()) {
            return nativeRadarPing;
        }
        return physicalMissile;
    }

    private static CachedWarning toWarning(ServerLevel level, BlockPos warningPos, Vec3 sensorWorld, long now, Entity missile) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(missile.getType());
        if (id == null) return new CachedWarning(0, 0.0D, "", now);

        Vec3 missilePos = missile.position();
        double distance = sensorWorld.distanceTo(missilePos);
        if (distance > DETECTION_RADIUS) return new CachedWarning(0, 0.0D, "", now);

        double nextDistance = sensorWorld.distanceTo(missilePos.add(missile.getDeltaMovement()));
        boolean closing = nextDistance < distance;
        if (!closing) return new CachedWarning(0, 0.0D, "", now);

        if (IR_MISSILE.equals(id) || SEEKER_SPEAR.equals(id)) {
            return new CachedWarning(3, distance, "MISSILE", now);
        }
        if (RADAR_SPEAR.equals(id) || LARGE_RADAR.equals(id)) {
            return new CachedWarning(2, distance, "RADAR MISSILE", now);
        }
        return new CachedWarning(0, 0.0D, "", now);
    }

    /**
     * WariumVS radar/SARH missiles do not always have to be within the 200-block missile-proximity
     * warning radius before the native warning system reports a radar lock. The native procedure marks
     * the VS ship with ForceInducedShips.RadarPing, then consumes that flag when the warning block ticks.
     * Because our mixin runs at the HEAD of the same warning tick, reading this flag here mirrors the
     * real WariumVS RWR state instead of trying to infer it only from nearby projectile entities.
     */
    private static CachedWarning nativeRadarPingWarning(ServerLevel level, BlockPos warningPos, long now) {
        try {
            LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, warningPos);
            if (ship == null) return new CachedWarning(0, 0.0D, "", now);

            ForceInducedShips data = ForceInducedShips.getOrCreate(ship);
            if (data != null && Boolean.TRUE.equals(data.getBoolData("RadarPing"))) {
                return new CachedWarning(2, 0.0D, "RADAR MISSILE", now);
            }
        } catch (Throwable ignored) {
        }
        return new CachedWarning(0, 0.0D, "", now);
    }

    private static boolean isWarningRelevantEntity(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return IR_MISSILE.equals(id) || SEEKER_SPEAR.equals(id) || RADAR_SPEAR.equals(id) || LARGE_RADAR.equals(id);
    }

    private static boolean isAdvancedWarningSystem(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return ADVANCED_WARNING_SYSTEM.equals(id);
    }

    private static Vec3 worldPosForSensor(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        Vec3 localCenter = Vec3.atCenterOf(pos);
        if (ship == null) return localCenter;
        Vector3dc transformed = ship.getShipToWorld().transformPosition(VectorConversionsMCKt.toJOML(localCenter));
        return VectorConversionsMCKt.toMinecraft(transformed);
    }

    private record WarningKey(ResourceLocation dimension, BlockPos pos) {}
    private record CachedWarning(int urgency, double distance, String label, long tick) {}
}
