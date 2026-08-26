package com.grenadeMod.compat.radar;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;

/**
 * Client-local radar display gate. This does not change server radar detection,
 * target acquisition, or weapon locks; it only controls whether WT radar screens
 * are drawn/opened for the local player.
 */
public final class RadarDisplayToggleClient {
    private RadarDisplayToggleClient() {}

    /**
     * Start closed: radar screens now open only from the radar keybind.
     * The server resolves the large modular radar from the seated player's linked
     * control node first, so pilots do not need to look at the radar block.
     */
    private static boolean radarScreensVisible = false;
    private static boolean allowNextModularRadarOpen = false;

    private static final TextColor RADAR_ON_COLOR = TextColor.fromRgb(0x55FF55);
    private static final TextColor RADAR_OFF_COLOR = TextColor.fromRgb(0xFFAA00);

    public static boolean isRadarScreensVisible() {
        return radarScreensVisible;
    }

    public static boolean consumeModularRadarOpenPermit() {
        if (!allowNextModularRadarOpen) return false;
        allowNextModularRadarOpen = false;
        return true;
    }

    public static void tickSeatedGate(Minecraft mc) {
        // Radar screens are pilot-only. If the player dismounts, changes world,
        // or respawns while the gate is still ON, clear it silently so the G-key
        // prompt/state never persists while standing.
        if (mc == null || mc.player == null) {
            radarScreensVisible = false;
            allowNextModularRadarOpen = false;
            SmallRadarHudClient.clear();
            return;
        }
        if (!isPlayerSeated(mc.player.getVehicle()) && (radarScreensVisible || mc.screen instanceof ModularRadarMapScreen)) {
            setVisible(mc, false);
        }
    }

    public static void toggle(Minecraft mc) {
        if (mc == null || mc.player == null) return;

        // Radar screen controls are intentionally available only to seated pilots.
        // Do not show ON/OFF text and do not send an open request while standing.
        if (!isPlayerSeated(mc.player.getVehicle())) {
            return;
        }

        // Turning OFF must work while seated. Do it before any radar lookup so a
        // missing/stale linked radar cannot trap the pilot in the ON state.
        if (radarScreensVisible || mc.screen instanceof ModularRadarMapScreen) {
            setVisible(mc, false);
            message(mc, false);
            return;
        }

        // Turning ON: request the server to resolve the large radar from the
        // seated player's linked control node. No crosshair/block look-at is required.
        radarScreensVisible = true;
        allowNextModularRadarOpen = true;
        com.grenadeMod.compat.ModNetworking.INSTANCE.sendToServer(new RequestOpenModularRadarMapC2SPacket(BlockPos.ZERO));
        message(mc, true);
    }

    private static void setVisible(Minecraft mc, boolean visible) {
        radarScreensVisible = visible;
        if (!radarScreensVisible) {
            allowNextModularRadarOpen = false;
            SmallRadarHudClient.clear();
            if (mc != null && mc.screen instanceof ModularRadarMapScreen) {
                mc.setScreen(null);
            }
        }
    }

    private static boolean isPlayerSeated(Entity vehicle) {
        if (vehicle == null) return false;
        String name = vehicle.getClass().getName();
        return name.endsWith("SeatEntityEntity") || name.contains("valkyrienwarium") && name.toLowerCase(java.util.Locale.ROOT).contains("seat");
    }

    private static void message(Minecraft mc, boolean visible) {
        if (mc != null && mc.player != null) {
            MutableComponent msg = Component.literal(visible ? "RADAR SCREENS: ON" : "RADAR SCREENS: OFF");
            msg.setStyle(Style.EMPTY.withColor(visible ? RADAR_ON_COLOR : RADAR_OFF_COLOR));
            mc.player.displayClientMessage(msg, true);
        }
    }
}
