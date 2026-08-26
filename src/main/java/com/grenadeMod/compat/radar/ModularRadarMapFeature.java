package com.grenadeMod.compat.radar;

import com.grenadeMod.grenadeMod;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModularRadarMapFeature {
    private ModularRadarMapFeature() {}

    /**
     * The modular radar map and small nose radar HUD are keybind-only.
     *
     * Older Warium Tactics builds allowed shift-right-clicking a linked small radar block to toggle
     * the pilot nose-radar HUD. That made the radar state depend on a hidden per-block flag instead
     * of the radar-screens keybind, so the block interaction hook was removed intentionally.
     */
}
