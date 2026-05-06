package com.grenadeMod.compat.radar;

import net.minecraft.client.Minecraft;

public final class ModularRadarMapClient {
    private ModularRadarMapClient() {}

    public static void open(ModularRadarSnapshot snapshot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.setScreen(new ModularRadarMapScreen(snapshot));
    }

    public static void update(ModularRadarSnapshot snapshot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (mc.screen instanceof ModularRadarMapScreen screen) {
            screen.updateSnapshot(snapshot);
        }
    }
}
