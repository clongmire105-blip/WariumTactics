package com.grenadeMod.compat.weapon;

import net.minecraft.resources.ResourceLocation;

import java.lang.reflect.Field;
import java.util.Map;

public class WeaponHudServiceReflection {
    @SuppressWarnings("unchecked")
    public static boolean hasAbbrev(ResourceLocation id) {
        try {
            Field f = WeaponHudService.class.getDeclaredField("ABBREV");
            f.setAccessible(true);
            Map<ResourceLocation, String> m = (Map<ResourceLocation, String>) f.get(null);
            return m.containsKey(id);
        } catch (Throwable t) {
            return false;
        }
    }
}
