package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.weapon.WeaponClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Camera-view HUD overlay (only while RS remote camera viewing).
 * Draws:
 *  - Compass tape
 *  - Corner brackets + plus reticle (with center gap)
 *  - Yaw/Pitch readout
 *  - Movement boundary box w/ indicator square
 *  - Zoom state
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class RsCameraHudClient {

    // Dynamic per-camera HUD tint (read from the RS camera block entity).
    private static int HUD_COLOR = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
    private static int HUD_COLOR_DIM = 0xCC55FF55;
    private static final int LINE_THICK = 2;

    // -------------------------
    // HUD glow tuning
    // -------------------------
    // Increase GLOW_RADIUS for a larger halo (costs more fill calls).
    private static final int GLOW_RADIUS = 0; // pixels
    // Scales how bright the halo is relative to the HUD alpha.
    // 0.25 = subtle, 0.45 = medium, 0.65 = strong.
    private static final float GLOW_INTENSITY = 0.65f;

    private RsCameraHudClient() {}

    /** Hide vanilla crosshair while in camera view (we render our own). */
    @SubscribeEvent
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (!RsCameraClientState.isViewing()) return;
        try {
            if (event.getOverlay() != null && event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) {
                event.setCanceled(true);
            }
        } catch (Throwable ignored) {
            // If the overlay id API changes, we simply won't cancel.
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
        if (!RsCameraClientState.isViewing()) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;

        // HUD config is provided by the server in the start packet, and updated live (works on VS ships).
        if (!RsCameraClientState.isHudEnabled()) return;
        int hudColor = RsCameraClientState.getHudColorArgb();

        HUD_COLOR = (hudColor >>> 24) == 0 ? (0xFF000000 | (hudColor & 0x00FFFFFF)) : hudColor;
        HUD_COLOR_DIM = (0xCC000000) | (HUD_COLOR & 0x00FFFFFF);

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int cy = sh / 2;

        // -------------------------
        // Compass tape (top-center)
        // -------------------------
        float heading = normalizeHeading(RsCameraClientState.getCamYaw());
        renderCompassTape(gg, font, sw, 8, heading);

        // -------------------------
        // Zoom text (between compass and reticle box)
        // -------------------------
        String zoom = RsCameraClientState.isZoomed() ? "ZOOM 3X" : "ZOOM 1X";
        // Slightly lower so it does not collide with the heading readout.
        int zoomY = 56;
        gg.drawString(font, zoom, cx - (font.width(zoom) / 2), zoomY, HUD_COLOR, true);

        
        // -------------------------
        // Camera mode identifier (just below zoom, above the reticle brackets)
        // -------------------------
        String camMode = RsCameraClientState.isNightVisionEnabled() ? "[CAM]: NV" : "[CAM]: DAY";
        int camModeY = zoomY + font.lineHeight + 2;
        gg.drawString(font, camMode, cx - (font.width(camMode) / 2), camModeY, HUD_COLOR, true);

// -------------------------
        // Reticle: corner brackets + plus
        // -------------------------
        drawCornerReticle(gg, cx, cy);

        // -------------------------
        // Weapon HUD (right of reticle)
        // -------------------------
        drawWeaponHud(gg, font, sw, sh, cx, cy);

        // -------------------------
        // Movement boundary box (bottom-center)
        // -------------------------
        int boxW = 150;
        int boxH = 44;
        int boxX = cx - (boxW / 2);
        int boxY = sh - 70;
        drawMovementBox(gg, boxX, boxY, boxW, boxH);

        // -------------------------
        // Yaw/Pitch values (between reticle and movement box)
        // -------------------------
        float yaw = RsCameraClientState.getYawOffset();
        float pitch = RsCameraClientState.getPitchOffset();
        String yp = String.format("YAW %+05.1f  PITCH %+05.1f", yaw, pitch);
        int ypY = ((cy + boxY) / 2) - (font.lineHeight / 2);
        gg.drawString(font, yp, cx - (font.width(yp) / 2), ypY, HUD_COLOR, true);
    }


    private static void drawWeaponHud(GuiGraphics gg, Font font, int sw, int sh, int cx, int cy) {
        // Mirror vehicle HUD weapon list, but anchored to the reticle.
        // Only meaningful if this camera is linked to a vehicle control node.
        var control = RsCameraClientState.getControlPos();

        // Reticle box size (must match drawCornerReticle)
        int halfW = 95;
        int halfH = 58;

        int x = cx + halfW + 22;
        int y = cy - halfH + 6;

        // Clamp within screen bounds
        int maxX = sw - 140;
        if (x > maxX) x = maxX;
        if (x < 10) x = 10;
        if (y < 10) y = 10;

        if (control == null) {
            gg.drawString(font, "NO CTRL", x, y, HUD_COLOR, true);
            return;
        }

        if (!WeaponClientState.matchesControl(control)) {
            gg.drawString(font, "SYNC...", x, y, HUD_COLOR, true);
            return;
        }

        gg.drawString(font, "TGRTS: " + WeaponClientState.radarTargets, x, y, HUD_COLOR, true);
        gg.drawString(font, "CH " + WeaponClientState.channel, x, y + (font.lineHeight + 2), HUD_COLOR, true);
        int ly = y + ((font.lineHeight + 2) * 2);

        int shown = 0;
        for (String lineText : WeaponClientState.lines) {
            gg.drawString(font, lineText, x, ly, HUD_COLOR, true);
            ly += (font.lineHeight + 2);
            shown++;
            if (shown >= 6) break;
        }
    }

    // -------------------------
    // Rendering helpers
    // -------------------------

    private static void drawCornerReticle(GuiGraphics gg, int cx, int cy) {
        // Corner bracket box size (rectangle, wider than tall)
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

        // Plus reticle with small center gap
        int armLen = 28;
        int gap = 4;

        // Horizontal (left segment)
        fill(gg, cx - armLen, cy - (LINE_THICK / 2), cx - gap, cy + (LINE_THICK - (LINE_THICK / 2)));
        // Horizontal (right segment)
        fill(gg, cx + gap, cy - (LINE_THICK / 2), cx + armLen, cy + (LINE_THICK - (LINE_THICK / 2)));

        // Vertical (top segment)
        fill(gg, cx - (LINE_THICK / 2), cy - armLen, cx + (LINE_THICK - (LINE_THICK / 2)), cy - gap);
        // Vertical (bottom segment)
        fill(gg, cx - (LINE_THICK / 2), cy + gap, cx + (LINE_THICK - (LINE_THICK / 2)), cy + armLen);
    }

    private static void drawMovementBox(GuiGraphics gg, int x, int y, int w, int h) {
        // Border
        fill(gg, x, y, x + w, y + LINE_THICK);                 // top
        fill(gg, x, y + h - LINE_THICK, x + w, y + h);         // bottom
        fill(gg, x, y, x + LINE_THICK, y + h);                 // left
        fill(gg, x + w - LINE_THICK, y, x + w, y + h);         // right

        // Indicator square based on yaw/pitch offsets.
        float yawOff = RsCameraClientState.getYawOffset();
        float pitOff = RsCameraClientState.getPitchOffset();

        // yaw: +right, -left
        float nx = Mth.clamp(yawOff / 90.0f, -1.0f, 1.0f);
        // pitch: +up, -down (screen Y is inverted)
        float ny = Mth.clamp((-pitOff) / 90.0f, -1.0f, 1.0f);

        int pad = 6;
        int sq = 6;

        int cx = x + (w / 2);
        int cy = y + (h / 2);
        int maxX = (w / 2) - pad - (sq / 2);
        int maxY = (h / 2) - pad - (sq / 2);

        int px = cx + Math.round(nx * maxX) - (sq / 2);
        int py = cy + Math.round(ny * maxY) - (sq / 2);

        // Clamp inside the box
        px = Mth.clamp(px, x + pad, x + w - pad - sq);
        py = Mth.clamp(py, y + pad, y + h - pad - sq);

        fill(gg, px, py, px + sq, py + sq);
    }

    private static void fill(GuiGraphics gg, int x1, int y1, int x2, int y2) {
        // Emissive-style glow: draw a few low-alpha expanded passes, then the crisp core.
        // This is purely screen-space (does not light the world), but reads as "glowing".

        int rgb = HUD_COLOR_DIM & 0x00FFFFFF;
        int baseA = (HUD_COLOR_DIM >>> 24) & 0xFF;

        // Halo passes (outer -> inner). Use a non-linear falloff so it looks softer.
        for (int r = GLOW_RADIUS; r >= 1; r--) {
            float falloff = 1.0f / (r * r); // 1, 1/4, 1/9 ...
            int a = (int) (baseA * GLOW_INTENSITY * falloff);
            if (a <= 0) continue;
            if (a > 0xFF) a = 0xFF;
            int glow = (a << 24) | rgb;
            gg.fill(x1 - r, y1 - r, x2 + r, y2 + r, glow);
        }

        // Crisp core line.
        gg.fill(x1, y1, x2, y2, HUD_COLOR_DIM);
    }

    private static float normalizeHeading(float headingDeg) {
        float h = headingDeg % 360f;
        if (h < 0f) h += 360f;
        return h;
    }

    private static void renderCompassTape(GuiGraphics gg, Font font, int screenWidth, int y, float headingDeg) {
        // Mirrors the style used by the vehicle HUD, but uses the camera yaw instead of vehicle heading.
        int centerX = screenWidth / 2;
        int pixelsPerDegree = 2;
        int spanDeg = 60;

        // Center caret
        gg.drawString(font, "^", centerX - (font.width("^") / 2), y, HUD_COLOR, true);

        for (int d = -spanDeg; d <= spanDeg; d += 10) {
            int x = centerX + (d * pixelsPerDegree);
            if (d % 30 == 0) {
                int deg = normalizeDeg(Math.round(headingDeg + d));
                String lbl = compassLabel(deg);
                gg.drawString(font, "|", x, y + 8, HUD_COLOR, true);
                gg.drawString(font, lbl, x - (font.width(lbl) / 2), y + 18, HUD_COLOR, true);
            } else {
                gg.drawString(font, ".", x, y + 10, HUD_COLOR, true);
            }
        }

        String hdg = String.format("%03.0f", headingDeg);
        gg.drawString(font, hdg, centerX - (font.width(hdg) / 2), y + 30, HUD_COLOR, true);
    }

    private static int normalizeDeg(int deg) {
        int d = deg % 360;
        if (d < 0) d += 360;
        return d;
    }

    private static String compassLabel(int deg) {
        if (deg >= 338 || deg < 23) return "N";
        if (deg < 68) return "NE";
        if (deg < 113) return "E";
        if (deg < 158) return "SE";
        if (deg < 203) return "S";
        if (deg < 248) return "SW";
        if (deg < 293) return "W";
        return "NW";
    }
}
