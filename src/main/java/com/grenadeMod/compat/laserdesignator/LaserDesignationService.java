package com.grenadeMod.compat.laserdesignator;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server-side registry of actively maintained laser-painted VS ships. */
public final class LaserDesignationService {
    private LaserDesignationService() {}

    private static final Map<Key, LaserDesignation> ACTIVE = new ConcurrentHashMap<>();

    public static void record(LaserDesignation designation) {
        if (designation == null) return;
        Key key = new Key(designation.dimension(), designation.targetShipId(), designation.designatorPlayer());
        ACTIVE.compute(key, (ignored, existing) -> existing != null && existing.persistentForTesting()
                ? designation.asPersistentForTesting()
                : designation);
    }

    public static void recordPersistentForTesting(LaserDesignation designation) {
        if (designation == null) return;
        ACTIVE.put(new Key(designation.dimension(), designation.targetShipId(), designation.designatorPlayer()),
                designation.asPersistentForTesting());
    }

    public static void clear(ResourceKey<Level> dimension, long targetShipId, UUID designatorPlayer) {
        if (dimension == null || designatorPlayer == null) return;
        ACTIVE.remove(new Key(dimension, targetShipId, designatorPlayer));
    }

    public static int clearForShip(ResourceKey<Level> dimension, long targetShipId) {
        if (dimension == null) return 0;
        int before = ACTIVE.size();
        ACTIVE.keySet().removeIf(key -> key.dimension().equals(dimension) && key.shipId() == targetShipId);
        return Math.max(0, before - ACTIVE.size());
    }

    public static boolean hasPersistentForTesting(ResourceKey<Level> dimension, long targetShipId, long gameTime) {
        if (dimension == null) return false;
        prune(gameTime);
        for (LaserDesignation designation : ACTIVE.values()) {
            if (designation.dimension().equals(dimension)
                    && designation.targetShipId() == targetShipId
                    && designation.persistentForTesting()
                    && designation.isFresh(gameTime)) {
                return true;
            }
        }
        return false;
    }

    public static List<LaserDesignation> getForShip(ResourceKey<Level> dimension, long targetShipId, long gameTime) {
        prune(gameTime);
        List<LaserDesignation> out = new ArrayList<>();
        for (LaserDesignation designation : ACTIVE.values()) {
            if (designation.dimension().equals(dimension)
                    && designation.targetShipId() == targetShipId
                    && designation.isFresh(gameTime)) {
                out.add(designation);
            }
        }
        return out;
    }

    public static List<LaserDesignation> getAllFresh(long gameTime) {
        prune(gameTime);
        List<LaserDesignation> out = new ArrayList<>();
        for (LaserDesignation designation : ACTIVE.values()) {
            if (designation.isFresh(gameTime)) out.add(designation);
        }
        return out;
    }

    public static List<LaserDesignation> getAllFreshForDimension(ResourceKey<Level> dimension, long gameTime) {
        prune(gameTime);
        List<LaserDesignation> out = new ArrayList<>();
        if (dimension == null) return out;
        for (LaserDesignation designation : ACTIVE.values()) {
            if (designation.dimension().equals(dimension) && designation.isFresh(gameTime)) {
                out.add(designation);
            }
        }
        return out;
    }

    public static List<LaserDesignation> getInfantryForFrequency(ResourceKey<Level> dimension, int frequency, long gameTime) {
        int channel = LaserFrequency.sanitize(frequency);
        List<LaserDesignation> out = new ArrayList<>();
        for (LaserDesignation designation : getAllFreshForDimension(dimension, gameTime)) {
            if (designation.infantryPaint() && designation.frequencyHz() == channel) {
                out.add(designation);
            }
        }
        return out;
    }

    public static LaserDesignation getFreshInfantryPaint(ResourceKey<Level> dimension, UUID designator,
                                                          int frequency, long gameTime) {
        if (dimension == null || designator == null) return null;
        for (LaserDesignation designation : getInfantryForFrequency(dimension, frequency, gameTime)) {
            if (designator.equals(designation.designatorPlayer())) return designation;
        }
        return null;
    }

    public static void clearByDesignator(UUID designatorPlayer) {
        if (designatorPlayer == null) return;
        ACTIVE.keySet().removeIf(key -> key.designatorPlayer().equals(designatorPlayer));
    }

    public static void prune(long gameTime) {
        Iterator<Map.Entry<Key, LaserDesignation>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, LaserDesignation> entry = it.next();
            if (!entry.getValue().isFresh(gameTime)) {
                it.remove();
            }
        }
    }

    private record Key(ResourceKey<Level> dimension, long shipId, UUID designatorPlayer) {}
}
