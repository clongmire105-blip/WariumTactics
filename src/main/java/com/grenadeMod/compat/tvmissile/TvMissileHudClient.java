package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


/**
 * Minimal TV missile HUD. It intentionally mirrors the RS camera sight reticle
 * without drawing the full RS camera compass / weapons computer panel.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class TvMissileHudClient {
    private static final int LINE_THICK = 2;
    private static final int HUD_COLOR = 0xFFFFFFFF;
    private static final int HUD_COLOR_DIM = 0xE6FFFFFF;

    private TvMissileHudClient() {}

    /** Hide vanilla HUD while TV static is covering the screen, and hide vanilla crosshair in live TV view. */
    @SubscribeEvent
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (TvMissileClientState.isDisconnectStaticActive()) {
            event.setCanceled(true);
            return;
        }
        if (!TvMissileClientState.isViewing()) return;
        try {
            if (event.getOverlay() != null && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
                event.setCanceled(true);
            }
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public static void onOverlayPost(RenderGuiOverlayEvent.Post event) {
        try {
            if (event.getOverlay() == null || !event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        } catch (Throwable ignored) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        GuiGraphics gg = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        if (TvMissileClientState.isDisconnectStaticActive()) return;

        if (!TvMissileClientState.isViewing()) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;

        int cx = sw / 2;
        int cy = sh / 2;

        drawCornerReticle(gg, cx, cy);
        if (TvMissileClientState.showsFuel()) {
            drawFuelReadout(gg, mc, cx, cy);
        }
    }

    private static void drawCornerReticle(GuiGraphics gg, int cx, int cy) {
        // Same rectangle + center-gap crosshair proportions as RsCameraHudClient.
        int halfW = 95;
        int halfH = 58;
        int cornerLen = 16;

        int left = cx - halfW;
        int right = cx + halfW;
        int top = cy - halfH;
        int bottom = cy + halfH;

        // Top-left
        fill(gg, left, top, left + cornerLen, top + LINE_THICK);
        fill(gg, left, top, left + LINE_THICK, top + cornerLen);

        // Top-right
        fill(gg, right - cornerLen, top, right, top + LINE_THICK);
        fill(gg, right - LINE_THICK, top, right, top + cornerLen);

        // Bottom-left
        fill(gg, left, bottom - LINE_THICK, left + cornerLen, bottom);
        fill(gg, left, bottom - cornerLen, left + LINE_THICK, bottom);

        // Bottom-right
        fill(gg, right - cornerLen, bottom - LINE_THICK, right, bottom);
        fill(gg, right - LINE_THICK, bottom - cornerLen, right, bottom);

        int armLen = 28;
        int gap = 4;

        fill(gg, cx - armLen, cy - (LINE_THICK / 2), cx - gap, cy + (LINE_THICK - (LINE_THICK / 2)));
        fill(gg, cx + gap, cy - (LINE_THICK / 2), cx + armLen, cy + (LINE_THICK - (LINE_THICK / 2)));
        fill(gg, cx - (LINE_THICK / 2), cy - armLen, cx + (LINE_THICK - (LINE_THICK / 2)), cy - gap);
        fill(gg, cx - (LINE_THICK / 2), cy + gap, cx + (LINE_THICK - (LINE_THICK / 2)), cy + armLen);
    }

    private static void drawFuelReadout(GuiGraphics gg, Minecraft mc, int cx, int cy) {
        String text = "FUEL " + TvMissileClientState.getFuelPercent() + "%";
        int y = cy + 68;
        gg.drawString(mc.font, text, cx - mc.font.width(text) / 2, y, HUD_COLOR_DIM, false);
    }

    private static void fill(GuiGraphics gg, int x1, int y1, int x2, int y2) {
        gg.fill(x1, y1, x2, y2, HUD_COLOR_DIM);
    }
}
