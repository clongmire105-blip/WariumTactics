package com.grenadeMod.client.illumination;

import com.grenadeMod.compat.illumination.AbstractIlluminationProjectileEntity;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Optional Sodium Dynamic Lights wide-light bridge.
 *
 * This uses reflection/proxies only. There are no hard class references to sodiumdynamiclights,
 * so Warium Tactics still loads normally without the optional client mod.
 */
public final class SodiumWideLightCompat {
    private static final int LUMINANCE = 15;
    private static final double GROUND_LIGHT_Y_OFFSET = 2.5D;
    private static final double AIR_LIGHT_Y_OFFSET = -4.0D;
    private static final int MAX_FLARE_SOURCES = 37;
    private static final int MAX_MORTAR_SOURCES = 61;
    private static final int MAX_ARTILLERY_SOURCES = 91;

    private static final Map<UUID, PayloadWideLights> PAYLOAD_LIGHTS = new HashMap<>();
    private static Object sodiumInstance;
    private static Class<?> dynamicLightSourceInterface;
    private static Method addLightSourceMethod;
    private static Method removeLightSourceMethod;
    private static Method scheduleChunkRebuildMethod;
    private static boolean initialized;
    private static boolean available;
    private static ClientLevel lastLevel;

    private SodiumWideLightCompat() {}

    public static void tick(ClientLevel level, List<AbstractIlluminationProjectileEntity> payloads, boolean rebuildSamples) {
        if (!ensureInitialized()) {
            clearAll();
            return;
        }

        if (lastLevel != level) {
            clearAll();
            lastLevel = level;
        }

        if (!rebuildSamples) {
            return;
        }

        Set<UUID> activeIds = new HashSet<>();
        for (AbstractIlluminationProjectileEntity payload : payloads) {
            if (!payload.isActiveIllumination()) {
                continue;
            }
            UUID id = payload.getUUID();
            activeIds.add(id);
            updatePayload(level, payload);
        }

        List<UUID> stale = new ArrayList<>();
        for (UUID id : PAYLOAD_LIGHTS.keySet()) {
            if (!activeIds.contains(id)) {
                stale.add(id);
            }
        }
        for (UUID id : stale) {
            removePayload(id);
        }
    }

    public static void clearAll() {
        if (!PAYLOAD_LIGHTS.isEmpty()) {
            for (UUID id : new ArrayList<>(PAYLOAD_LIGHTS.keySet())) {
                removePayload(id);
            }
        }
        lastLevel = null;
    }

    private static void updatePayload(ClientLevel level, AbstractIlluminationProjectileEntity payload) {
        UUID id = payload.getUUID();
        PayloadWideLights lights = PAYLOAD_LIGHTS.computeIfAbsent(id, ignored -> new PayloadWideLights());
        List<LightSample> samples = buildSamples(level, payload);
        lights.resize(samples.size());

        for (int i = 0; i < samples.size(); i++) {
            LightSample sample = samples.get(i);
            WideLightSource source = lights.sources.get(i);
            if (source == null) {
                source = new WideLightSource(level, sample.x, sample.y, sample.z);
                lights.sources.set(i, source);
                addSource(source);
            } else {
                source.update(level, sample.x, sample.y, sample.z, LUMINANCE);
            }
        }
    }

    private static List<LightSample> buildSamples(ClientLevel level, AbstractIlluminationProjectileEntity payload) {
        List<LightSample> samples = new ArrayList<>();
        int radius = Math.max(8, payload.clientLightRadius());
        int step = Math.max(7, payload.clientLightStep());
        int cap = sourceCapFor(radius);
        BlockPos center = payload.blockPosition();

        samples.add(new LightSample(payload.getX(), payload.getY(), payload.getZ()));
        samples.add(new LightSample(payload.getX(), payload.getY() + AIR_LIGHT_Y_OFFSET, payload.getZ()));

        addGroundSample(level, samples, center.getX(), center.getZ(), cap);

        int ringCount = Math.max(1, radius / step);
        outer:
        for (int ring = 1; ring <= ringCount; ring++) {
            int distance = Math.min(radius, ring * step);
            int points = Math.max(8, ring * 8);
            for (int i = 0; i < points; i++) {
                if (samples.size() >= cap) {
                    break outer;
                }
                double angle = (Math.PI * 2.0D * i) / points;
                int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
                int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
                addGroundSample(level, samples, x, z, cap);
            }
        }

        return samples;
    }

    private static void addGroundSample(ClientLevel level, List<LightSample> samples, int x, int z, int cap) {
        if (samples.size() >= cap) {
            return;
        }
        BlockPos chunkCheck = new BlockPos(x, level.getMinBuildHeight() + 1, z);
        if (!level.hasChunkAt(chunkCheck)) {
            return;
        }
        int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        double y = Math.max(level.getMinBuildHeight() + 1.0D, Math.min(level.getMaxBuildHeight() - 2.0D, groundY + GROUND_LIGHT_Y_OFFSET));
        samples.add(new LightSample(x + 0.5D, y, z + 0.5D));
    }

    private static int sourceCapFor(int radius) {
        if (radius <= 34) {
            return MAX_FLARE_SOURCES;
        }
        if (radius <= 56) {
            return MAX_MORTAR_SOURCES;
        }
        return MAX_ARTILLERY_SOURCES;
    }

    private static boolean ensureInitialized() {
        if (initialized) {
            return available;
        }
        initialized = true;
        try {
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            dynamicLightSourceInterface = Class.forName("toni.sodiumdynamiclights.DynamicLightSource", false, classLoader);
            Class<?> sodiumClass = Class.forName("toni.sodiumdynamiclights.SodiumDynamicLights", false, classLoader);
            Class<?> levelRendererClass = Class.forName("net.minecraft.client.renderer.LevelRenderer", false, classLoader);

            Method getMethod = sodiumClass.getMethod("get");
            sodiumInstance = getMethod.invoke(null);
            addLightSourceMethod = sodiumClass.getMethod("addLightSource", dynamicLightSourceInterface);
            removeLightSourceMethod = sodiumClass.getMethod("removeLightSource", dynamicLightSourceInterface);
            scheduleChunkRebuildMethod = sodiumClass.getMethod("scheduleChunkRebuild", levelRendererClass, BlockPos.class);

            available = sodiumInstance != null;
            if (available) {
                grenadeMod.LOGGER.info("Registered wide-area illumination virtual light bridge for Sodium Dynamic Lights.");
            }
        } catch (Throwable throwable) {
            available = false;
            grenadeMod.LOGGER.warn("Sodium Dynamic Lights is present, but wide-area illumination could not initialize.", throwable);
        }
        return available;
    }

    private static void addSource(WideLightSource source) {
        if (!ensureInitialized()) {
            return;
        }
        try {
            addLightSourceMethod.invoke(sodiumInstance, source.proxy);
        } catch (Throwable throwable) {
            grenadeMod.LOGGER.warn("Failed to add wide-area illumination light source.", throwable);
        }
    }

    private static void removeSource(WideLightSource source) {
        if (!ensureInitialized()) {
            return;
        }
        try {
            source.luminance = 0;
            removeLightSourceMethod.invoke(sodiumInstance, source.proxy);
        } catch (Throwable throwable) {
            grenadeMod.LOGGER.warn("Failed to remove wide-area illumination light source.", throwable);
        }
    }

    private static void removePayload(UUID id) {
        PayloadWideLights lights = PAYLOAD_LIGHTS.remove(id);
        if (lights == null) {
            return;
        }
        for (WideLightSource source : lights.sources) {
            if (source != null) {
                removeSource(source);
            }
        }
    }

    private static final class PayloadWideLights {
        private final List<WideLightSource> sources = new ArrayList<>();

        private void resize(int size) {
            while (sources.size() < size) {
                sources.add(null);
            }
            while (sources.size() > size) {
                WideLightSource removed = sources.remove(sources.size() - 1);
                if (removed != null) {
                    removeSource(removed);
                }
            }
        }
    }

    private static final class LightSample {
        private final double x;
        private final double y;
        private final double z;

        private LightSample(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final class WideLightSource implements InvocationHandler {
        private final Object proxy;
        private ClientLevel level;
        private double x;
        private double y;
        private double z;
        private double prevX = Double.NaN;
        private double prevY = Double.NaN;
        private double prevZ = Double.NaN;
        private int luminance = LUMINANCE;
        private int lastLuminance = -1;

        private WideLightSource(ClientLevel level, double x, double y, double z) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.proxy = Proxy.newProxyInstance(dynamicLightSourceInterface.getClassLoader(), new Class<?>[]{dynamicLightSourceInterface}, this);
        }

        private void update(ClientLevel level, double x, double y, double z, int luminance) {
            this.level = level;
            this.x = x;
            this.y = y;
            this.z = z;
            this.luminance = luminance;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            switch (name) {
                case "sdl$getDynamicLightX": return x;
                case "sdl$getDynamicLightY": return y;
                case "sdl$getDynamicLightZ": return z;
                case "sdl$getDynamicLightLevel": return level;
                case "sdl$isDynamicLightEnabled": return luminance > 0;
                case "sdl$setDynamicLightEnabled":
                    luminance = Boolean.TRUE.equals(args != null && args.length > 0 ? args[0] : Boolean.FALSE) ? LUMINANCE : 0;
                    return null;
                case "sdl$resetDynamicLight":
                    lastLuminance = 0;
                    return null;
                case "sdl$getLuminance": return luminance;
                case "sdl$dynamicLightTick": return null;
                case "sdl$shouldUpdateDynamicLight": return true;
                case "sodiumdynamiclights$updateDynamicLight":
                    return updateDynamicLight(args != null && args.length > 0 ? args[0] : null);
                case "sodiumdynamiclights$scheduleTrackedChunksRebuild":
                    scheduleCurrentAndPrevious(args != null && args.length > 0 ? args[0] : null);
                    return null;
                case "toString": return "WariumTacticsWideIlluminationLight";
                case "hashCode": return System.identityHashCode(this);
                case "equals": return proxy == (args != null && args.length > 0 ? args[0] : null);
                default: return defaultValue(method.getReturnType());
            }
        }

        private boolean updateDynamicLight(Object levelRenderer) {
            boolean moved = Double.isNaN(prevX)
                    || Math.abs(x - prevX) > 0.25D
                    || Math.abs(y - prevY) > 0.25D
                    || Math.abs(z - prevZ) > 0.25D
                    || luminance != lastLuminance;
            if (!moved) {
                return false;
            }
            scheduleCurrentAndPrevious(levelRenderer);
            prevX = x;
            prevY = y;
            prevZ = z;
            lastLuminance = luminance;
            return true;
        }

        private void scheduleCurrentAndPrevious(Object levelRenderer) {
            if (levelRenderer == null || scheduleChunkRebuildMethod == null) {
                return;
            }
            scheduleAt(levelRenderer, x, y, z);
            if (!Double.isNaN(prevX)) {
                scheduleAt(levelRenderer, prevX, prevY, prevZ);
            }
        }

        private void scheduleAt(Object levelRenderer, double sx, double sy, double sz) {
            int bx = (int) Math.floor(sx);
            int by = (int) Math.floor(sy);
            int bz = (int) Math.floor(sz);
            for (int dx = -8; dx <= 8; dx += 8) {
                for (int dy = -8; dy <= 8; dy += 8) {
                    for (int dz = -8; dz <= 8; dz += 8) {
                        try {
                            scheduleChunkRebuildMethod.invoke(null, levelRenderer, new BlockPos(bx + dx, by + dy, bz + dz));
                        } catch (Throwable ignored) {
                            return;
                        }
                    }
                }
            }
        }
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0F;
        }
        if (returnType == double.class) {
            return 0.0D;
        }
        if (returnType == char.class) {
            return '\0';
        }
        return null;
    }
}
