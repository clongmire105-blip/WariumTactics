package com.grenadeMod.compat.camera;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Utility helpers for integrating Remote Sight with Valkyrien Warium's control seat
 * WITHOUT linking against VS or Valkyrien Warium classes.
 */
public final class RemoteSightSeatUtil {
    private RemoteSightSeatUtil() {}

    private static final ResourceLocation CONTROL_SEAT_ID = new ResourceLocation("valkyrien_warium", "control_seat");

    /**
     * @return true if the given entity is the Valkyrien Warium control seat (by registry id).
     */
    public static boolean isControlSeat(Entity vehicle) {
        if (vehicle == null) return false;
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        return CONTROL_SEAT_ID.equals(key);
    }
}
