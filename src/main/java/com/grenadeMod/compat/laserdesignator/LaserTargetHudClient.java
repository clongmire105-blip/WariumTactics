package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.compat.hud.VehicleHudState;
import com.grenadeMod.compat.weapon.WeaponClientState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Locale;

public final class LaserTargetHudClient {
    private LaserTargetHudClient() {}

    private static final int PANEL_WIDTH = 148;
    private static final int PANEL_HEIGHT = 158;
    private static final int MAP_RADIUS = 66;
    private static final int SCREEN_MARGIN = 12;
    private static final double DISPLAY_RANGE = 2400.0D;

    public static void renderHud(GuiGraphics gg, Font font, int screenWidth, int screenHeight, int hudColor) {
        if (gg == null || font == null) return;
        if (!WeaponClientState.laserStrikeCapable) return;
        List<LaserTargetHudSnapshot> targets = WeaponClientState.laserTargets;
        if (targets == null || targets.isEmpty()) return;

        int left = Math.max(SCREEN_MARGIN, screenWidth - PANEL_WIDTH - SCREEN_MARGIN);
        int top = Math.max(SCREEN_MARGIN, screenHeight - PANEL_HEIGHT - SCREEN_MARGIN);
        int cx = left + (PANEL_WIDTH / 2);
        int cy = top + 104;

        // Draw a lightweight overlay. If the nose-radar HUD already rendered under this, these red diamonds
        // sit directly on top of the same scope. If no radar is available, this still gives the strike pilot
        // a usable laser-only target scope.
        gg.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0x33070000);
        gg.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, 0xAAFF3030);
        gg.drawString(font, "LASER", left + 8, top + 31, 0xFFFF6060, true);

        double heading = Math.toRadians(VehicleHudState.getHeadingDegrees());
        double fx = Math.sin(heading);
        double fz = -Math.cos(heading);
        double rightX = Math.cos(heading);
        double rightZ = Math.sin(heading);

        LaserTargetHudSnapshot selected = null;
        for (LaserTargetHudSnapshot target : targets) {
            double ahead = target.relX() * fx + target.relZ() * fz;
            double right = target.relX() * rightX + target.relZ() * rightZ;

            double scaledRight = (right / DISPLAY_RANGE) * MAP_RADIUS;
            double scaledAhead = (ahead / DISPLAY_RANGE) * MAP_RADIUS;
            double scaledLen = Math.sqrt(scaledRight * scaledRight + scaledAhead * scaledAhead);
            if (scaledLen > MAP_RADIUS && scaledLen > 1.0E-6D) {
                double clampScale = MAP_RADIUS / scaledLen;
                scaledRight *= clampScale;
                scaledAhead *= clampScale;
            }

            int px = cx + (int) Math.round(scaledRight);
            int py = cy - (int) Math.round(scaledAhead);
            int r = target.selected() ? 5 : 4;
            drawDiamond(gg, px, py, r, target.selected() ? 0xFFFF2020 : 0xFFFF6060, 0xFF2A0000);
            if (target.selected()) selected = target;
        }

        if (selected == null) selected = targets.get(0);
        String label = "LDR " + selected.slot() + (selected.selected() ? " ACTIVE" : " LOCK");
        gg.drawString(font, label, left + 8, top + 124, 0xFFFF6060, true);
        gg.drawString(font, "DST " + meters(selected.distance()), left + 8, top + 134, 0xFFFFB0B0, false);
    }

    private static String meters(double value) {
        if (!Double.isFinite(value) || value <= 0.0D) return "0 m";
        if (value >= 1000.0D) return String.format(Locale.ROOT, "%.1f km", value / 1000.0D);
        return String.format(Locale.ROOT, "%.0f m", value);
    }

    private static void drawDiamond(GuiGraphics gg, int cx, int cy, int r, int fillColor, int outlineColor) {
        drawLine(gg, cx, cy - r - 1, cx + r + 1, cy, outlineColor);
        drawLine(gg, cx + r + 1, cy, cx, cy + r + 1, outlineColor);
        drawLine(gg, cx, cy + r + 1, cx - r - 1, cy, outlineColor);
        drawLine(gg, cx - r - 1, cy, cx, cy - r - 1, outlineColor);
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            gg.hLine(cx - half, cx + half, cy + dy, fillColor);
        }
    }

    private static void drawLine(GuiGraphics gg, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;

        int x = x0;
        int y = y0;
        while (true) {
            gg.fill(x, y, x + 1, y + 1, color);
            if (x == x1 && y == y1) break;
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
    }
}
