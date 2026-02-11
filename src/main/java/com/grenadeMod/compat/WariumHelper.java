package com.grenadeMod.compat;

import net.minecraft.world.level.Level;
import java.lang.reflect.Field;

public class WariumHelper {

    /**
     * Attempts to get the "BLOCK_BUSTER" explosion interaction from Warium.
     * Fallback to Level.ExplosionInteraction.TNT if not found.
     */
    public static Level.ExplosionInteraction getBlockBusterInteraction() {
        try {
            // common package for MCreator-generated enums/interactions in Warium
            Class<?> interactionClass = Class.forName("net.mcreator.warium.WariumModExplosionInteraction");
            Field field = interactionClass.getField("BLOCK_BUSTER");
            return (Level.ExplosionInteraction) field.get(null);
        } catch (Throwable t) {
            try {
                // Try alternative package if the first one fails
                Class<?> altClass = Class.forName("net.mcreator.warium.init.WariumModExplosionInteractions");
                Field field = altClass.getField("BLOCK_BUSTER");
                return (Level.ExplosionInteraction) field.get(null);
            } catch (Throwable t2) {
                // If all fails, return vanilla TNT
                return Level.ExplosionInteraction.TNT;
            }
        }
    }
}
