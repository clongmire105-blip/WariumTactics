package com.grenadeMod.compat.laserdesignator;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public record LaserDesignation(
        ResourceKey<Level> dimension,
        long targetShipId,
        UUID designatorPlayer,
        String designatorName,
        Vec3 designatorPosition,
        Vec3 targetPosition,
        long lastSeenTick,
        boolean persistentForTesting,
        int frequencyHz,
        boolean infantryPaint
) {
    public LaserDesignation(ResourceKey<Level> dimension,
                            long targetShipId,
                            UUID designatorPlayer,
                            String designatorName,
                            Vec3 designatorPosition,
                            Vec3 targetPosition,
                            long lastSeenTick) {
        this(dimension, targetShipId, designatorPlayer, designatorName, designatorPosition, targetPosition,
                lastSeenTick, false, LaserFrequency.DEFAULT_HZ, false);
    }

    public LaserDesignation(ResourceKey<Level> dimension,
                            long targetShipId,
                            UUID designatorPlayer,
                            String designatorName,
                            Vec3 designatorPosition,
                            Vec3 targetPosition,
                            long lastSeenTick,
                            boolean persistentForTesting) {
        this(dimension, targetShipId, designatorPlayer, designatorName, designatorPosition, targetPosition,
                lastSeenTick, persistentForTesting, LaserFrequency.DEFAULT_HZ, false);
    }

    public LaserDesignation asPersistentForTesting() {
        if (persistentForTesting) return this;
        return new LaserDesignation(dimension, targetShipId, designatorPlayer, designatorName,
                designatorPosition, targetPosition, lastSeenTick, true, frequencyHz, infantryPaint);
    }

    public boolean isFresh(long gameTime) {
        if (persistentForTesting) {
            return true;
        }
        return gameTime - lastSeenTick <= LaserDesignationServerEvents.DESIGNATION_TTL_TICKS;
    }
}
