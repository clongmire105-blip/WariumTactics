package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.entity.FlareProjectileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side sampled light manager for Warium's native flare projectile.
 *
 * The flare itself remains the only visual and particle entity. Its persistent
 * data carries the illumination parameters, avoiding the previous custom
 * payload/companion-flare pair that fought over the same render position.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class IlluminationServerLightManager {
    public static final String NBT_ILLUMINATION_ACTIVE = "WT_IlluminationActive";
    private static final String NBT_RADIUS = "WT_IlluminationRadius";
    private static final String NBT_STEP = "WT_IlluminationSampleStep";
    private static final String NBT_DEPLOY_TICK = "WT_IlluminationDeployTick";
    private static final String NBT_ANCHOR_X = "WT_IlluminationAnchorX";
    private static final String NBT_ANCHOR_Y = "WT_IlluminationAnchorY";
    private static final String NBT_ANCHOR_Z = "WT_IlluminationAnchorZ";
    private static final String NBT_DEPLOYED = "WT_IlluminationDeployed";

    private static final int UPDATE_INTERVAL_TICKS = 10;
    private static final int ABOVE_SURFACE_BLOCKS = 5;
    private static final Map<ResourceKey<Level>, LevelLights> LEVEL_LIGHTS = new HashMap<>();

    private IlluminationServerLightManager() {
    }

    public static void attachNativeFlare(FlareProjectileEntity flare, int radius, int sampleStep, int deployDelayTicks) {
        flare.getPersistentData().putBoolean(NBT_ILLUMINATION_ACTIVE, true);
        flare.getPersistentData().putInt(NBT_RADIUS, Math.max(8, radius));
        flare.getPersistentData().putInt(NBT_STEP, Math.max(6, sampleStep));
        flare.getPersistentData().putInt(NBT_DEPLOY_TICK, Math.max(0, deployDelayTicks));
        if (deployDelayTicks <= 0) {
            deploy(flare);
        }
        if (flare.level() instanceof ServerLevel level) {
            LEVEL_LIGHTS.computeIfAbsent(level.dimension(), key -> new LevelLights()).activeFlareIds.add(flare.getUUID());
        }
    }

    /** Kept for legacy custom payload cleanup during world upgrades. */
    public static void clearPayload(Level level, UUID id) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        clearPayload(serverLevel, id);
    }

    private static void updatePayload(ServerLevel level, Entity flare, int radius, int step) {
        LevelLights lights = LEVEL_LIGHTS.computeIfAbsent(level.dimension(), key -> new LevelLights());
        UUID id = flare.getUUID();
        if (lights.payloadLights.containsKey(id)
                && flare.tickCount % UPDATE_INTERVAL_TICKS != 0
                && flare.tickCount > 1) {
            return;
        }

        Set<BlockPos> wanted = buildLightSamples(level, lights, flare.blockPosition(), radius, step);
        Set<BlockPos> old = lights.payloadLights.put(id, wanted);

        if (old != null) {
            for (BlockPos pos : old) {
                if (!wanted.contains(pos)) {
                    decrementLight(level, lights, pos);
                }
            }
        }

        for (BlockPos pos : wanted) {
            if (old == null || !old.contains(pos)) {
                incrementLight(level, lights, pos);
            }
        }
    }

    private static void clearPayload(ServerLevel level, UUID id) {
        LevelLights lights = LEVEL_LIGHTS.get(level.dimension());
        if (lights == null) {
            return;
        }

        Set<BlockPos> old = lights.payloadLights.remove(id);
        if (old != null) {
            for (BlockPos pos : old) {
                decrementLight(level, lights, pos);
            }
        }

        if (lights.activeFlareIds.isEmpty() && lights.payloadLights.isEmpty() && lights.refCounts.isEmpty()) {
            LEVEL_LIGHTS.remove(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide() || !(event.level instanceof ServerLevel level)) {
            return;
        }

        LevelLights lights = LEVEL_LIGHTS.get(level.dimension());
        if (lights == null) {
            return;
        }

        for (UUID flareId : new HashSet<>(lights.activeFlareIds)) {
            Entity entity = level.getEntity(flareId);
            if (entity instanceof FlareProjectileEntity flare
                    && flare.getPersistentData().getBoolean(NBT_ILLUMINATION_ACTIVE)
                    && !flare.isRemoved()) {
                if (!flare.getPersistentData().getBoolean(NBT_DEPLOYED)
                        && flare.tickCount >= flare.getPersistentData().getInt(NBT_DEPLOY_TICK)) {
                    deploy(flare);
                }
                if (flare.getPersistentData().getBoolean(NBT_DEPLOYED)) {
                    stabilize(flare);
                    updatePayload(
                            level,
                            flare,
                            flare.getPersistentData().getInt(NBT_RADIUS),
                            flare.getPersistentData().getInt(NBT_STEP)
                    );
                }
            } else {
                clearPayload(level, flareId);
                lights.activeFlareIds.remove(flareId);
            }
        }

        if (lights.activeFlareIds.isEmpty() && lights.payloadLights.isEmpty() && lights.refCounts.isEmpty()) {
            LEVEL_LIGHTS.remove(level.dimension());
        }
    }

    private static void deploy(FlareProjectileEntity flare) {
        flare.getPersistentData().putBoolean(NBT_DEPLOYED, true);
        flare.getPersistentData().putDouble(NBT_ANCHOR_X, flare.getX());
        flare.getPersistentData().putDouble(NBT_ANCHOR_Y, flare.getY());
        flare.getPersistentData().putDouble(NBT_ANCHOR_Z, flare.getZ());
        stabilize(flare);
    }

    private static void stabilize(FlareProjectileEntity flare) {
        double x = flare.getPersistentData().getDouble(NBT_ANCHOR_X);
        double y = flare.getPersistentData().getDouble(NBT_ANCHOR_Y);
        double z = flare.getPersistentData().getDouble(NBT_ANCHOR_Z);
        flare.setNoGravity(true);
        flare.noPhysics = true;
        flare.setDeltaMovement(Vec3.ZERO);
        flare.setPos(x, y, z);
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            LevelLights lights = LEVEL_LIGHTS.get(level.dimension());
            if (lights == null) {
                continue;
            }
            for (BlockPos pos : new HashSet<>(lights.refCounts.keySet())) {
                removeTrackedLightBlock(level, pos);
            }
        }
        LEVEL_LIGHTS.clear();
    }

    private static Set<BlockPos> buildLightSamples(ServerLevel level, LevelLights lights, BlockPos center, int radius, int step) {
        Set<BlockPos> wanted = new HashSet<>();
        int boundedRadius = Math.max(8, radius);
        int boundedStep = Math.max(6, step);
        int radiusSq = boundedRadius * boundedRadius;

        for (int dx = -boundedRadius; dx <= boundedRadius; dx += boundedStep) {
            for (int dz = -boundedRadius; dz <= boundedRadius; dz += boundedStep) {
                if (dx * dx + dz * dz > radiusSq) {
                    continue;
                }

                int x = center.getX() + dx;
                int z = center.getZ() + dz;
                BlockPos chunkCheck = new BlockPos(x, center.getY(), z);
                if (!level.hasChunkAt(chunkCheck)) {
                    continue;
                }

                int firstAirAboveSurface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                int lightY = firstAirAboveSurface + ABOVE_SURFACE_BLOCKS - 1;
                if (lightY > center.getY() + 2) {
                    continue;
                }

                addIfValid(level, lights, wanted, new BlockPos(x, lightY, z));
            }
        }

        int groundAtCenter = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ());
        BlockPos centerLight = new BlockPos(center.getX(), groundAtCenter + ABOVE_SURFACE_BLOCKS - 1, center.getZ());
        if (centerLight.getY() <= center.getY() + 2) {
            addIfValid(level, lights, wanted, centerLight);
        }

        return wanted;
    }

    private static void addIfValid(ServerLevel level, LevelLights lights, Set<BlockPos> wanted, BlockPos pos) {
        if (canPlaceLight(level, lights, pos)) {
            wanted.add(pos.immutable());
        }
    }

    private static boolean canPlaceLight(ServerLevel level, LevelLights lights, BlockPos pos) {
        if (pos.getY() <= level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight() || !level.hasChunkAt(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.isAir() || (state.is(ModBlocks.FLASHLIGHT_LIGHT.get()) && lights.refCounts.containsKey(pos));
    }

    private static void incrementLight(ServerLevel level, LevelLights lights, BlockPos pos) {
        int count = lights.refCounts.getOrDefault(pos, 0);
        lights.refCounts.put(pos, count + 1);
        if (count == 0 && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, ModBlocks.FLASHLIGHT_LIGHT.get().defaultBlockState(), 3);
        }
    }

    private static void decrementLight(ServerLevel level, LevelLights lights, BlockPos pos) {
        int count = lights.refCounts.getOrDefault(pos, 0) - 1;
        if (count > 0) {
            lights.refCounts.put(pos, count);
            return;
        }
        lights.refCounts.remove(pos);
        removeTrackedLightBlock(level, pos);
    }

    private static void removeTrackedLightBlock(ServerLevel level, BlockPos pos) {
        if (level.hasChunkAt(pos) && level.getBlockState(pos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
            level.removeBlock(pos, false);
        }
    }

    private static final class LevelLights {
        private final Set<UUID> activeFlareIds = new HashSet<>();
        private final Map<UUID, Set<BlockPos>> payloadLights = new HashMap<>();
        private final Map<BlockPos, Integer> refCounts = new HashMap<>();
    }
}
