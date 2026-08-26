package com.grenadeMod.compat.radar;

import net.minecraft.client.Minecraft;

public final class ModularRadarMapClient {
    private ModularRadarMapClient() {}

    public static void open(ModularRadarSnapshot snapshot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) {
            if (mc.screen instanceof ModularRadarMapScreen) mc.setScreen(null);
            RadarDisplayToggleClient.consumeModularRadarOpenPermit();
            return;
        }
        if (!RadarDisplayToggleClient.consumeModularRadarOpenPermit()) {
            return;
        }
        if (snapshot == null || !snapshot.validRadar() || !snapshot.functional()) {
            return;
        }
        mc.setScreen(new ModularRadarMapScreen(snapshot));
    }

    public static void update(ModularRadarSnapshot snapshot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) {
            if (mc.screen instanceof ModularRadarMapScreen) mc.setScreen(null);
            return;
        }
        if (mc.screen instanceof ModularRadarMapScreen screen) {
            if (snapshot == null || !snapshot.validRadar() || !snapshot.functional()) {
                mc.setScreen(null);
                return;
            }
            screen.updateSnapshot(snapshot);
        }
    }
}
