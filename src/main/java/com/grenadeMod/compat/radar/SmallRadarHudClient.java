package com.grenadeMod.compat.radar;

import com.grenadeMod.config.WariumTacticsClientConfig;
import com.mojang.blaze3d.platform.Window;
import com.grenadeMod.compat.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

public final class SmallRadarHudClient {
    private SmallRadarHudClient() {}

    private static final int PANEL_WIDTH = 148;
    private static final int PANEL_HEIGHT = 158;
    private static final int MAP_RADIUS = 66;
    private static final int SCREEN_MARGIN = 12;
    private static final int UPDATE_INTERVAL_TICKS = 5;

    private static BlockPos activeControlPos;
    private static ModularRadarSnapshot snapshot = ModularRadarSnapshot.empty(null);
    private static long lastRequestTick = -9999L;
    private static long lastUpdateTick = -9999L;

    public static void tick(Minecraft mc, BlockPos controlPos) {
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) {
            clear();
            return;
        }

        if (mc == null || mc.level == null || controlPos == null) {
            clear();
            return;
        }

        if (!controlPos.equals(activeControlPos)) {
            activeControlPos = controlPos.immutable();
            snapshot = ModularRadarSnapshot.empty(controlPos);
            lastRequestTick = -9999L;
            lastUpdateTick = -9999L;
        }

        long gt = mc.level.getGameTime();
        if (gt - lastRequestTick >= UPDATE_INTERVAL_TICKS) {
            ModNetworking.INSTANCE.sendToServer(new RequestSmallRadarHudSnapshotC2SPacket(activeControlPos));
            lastRequestTick = gt;
        }

        if (gt - lastUpdateTick > 40L) {
            snapshot = ModularRadarSnapshot.empty(activeControlPos);
        }
    }

    public static void update(BlockPos controlPos, ModularRadarSnapshot incoming) {
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) return;

        Minecraft mc = Minecraft.getInstance();
        if (incoming == null || controlPos == null) return;
        if (activeControlPos != null && !activeControlPos.equals(controlPos)) return;

        activeControlPos = controlPos.immutable();
        snapshot = incoming;
        if (mc != null && mc.level != null) {
            lastUpdateTick = mc.level.getGameTime();
        }
    }

    public static void clear() {
        activeControlPos = null;
        snapshot = ModularRadarSnapshot.empty(null);
        lastRequestTick = -9999L;
        lastUpdateTick = -9999L;
    }

    public static void renderHud(GuiGraphics gg, Font font, int screenWidth, int screenHeight, int hudColor) {
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) return;
        if (gg == null || font == null || snapshot == null || !snapshot.validRadar() || !snapshot.functional()) return;

        Minecraft mc = Minecraft.getInstance();
        Window window = mc == null ? null : mc.getWindow();
        int forcedScale = WariumTacticsClientConfig.RADAR_HUD_GUI_SCALE.get();
        double minecraftScale = window == null ? 0.0D : window.getGuiScale();

        if (forcedScale > 0 && minecraftScale > 0.0D) {
            double poseScale = forcedScale / minecraftScale;
            if (Math.abs(poseScale - 1.0D) > 1.0E-4D) {
                int virtualWidth = Math.max(1, (int) Math.ceil(screenWidth / poseScale));
                int virtualHeight = Math.max(1, (int) Math.ceil(screenHeight / poseScale));
                gg.pose().pushPose();
                gg.pose().scale((float) poseScale, (float) poseScale, 1.0F);
                renderHudUnscaled(gg, font, virtualWidth, virtualHeight, hudColor);
                gg.pose().popPose();
                return;
            }
        }

        renderHudUnscaled(gg, font, screenWidth, screenHeight, hudColor);
    }

    private static void renderHudUnscaled(GuiGraphics gg, Font font, int screenWidth, int screenHeight, int hudColor) {
        int left = Math.max(SCREEN_MARGIN, screenWidth - PANEL_WIDTH - SCREEN_MARGIN);
        int top = Math.max(SCREEN_MARGIN, screenHeight - PANEL_HEIGHT - SCREEN_MARGIN);
        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;
        int cx = left + (PANEL_WIDTH / 2);
        int cy = top + 104;

        gg.fill(left, top, right, bottom, 0xAA07110C);
        gg.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, hudColor);
        gg.drawString(font, "NOSE RADAR", left + 8, top + 7, hudColor, true);
        gg.drawString(font, "90° / 2.0 km", left + 8, top + 18, 0xFFB5FFD0, false);

        renderScope(gg, font, cx, cy);
        renderTargetReadout(gg, font, left + 8, top + 124, hudColor);
    }

    private static void renderScope(GuiGraphics gg, Font font, int cx, int cy) {
        drawConeArcApprox(gg, cx, cy, MAP_RADIUS, 0xFF1C8F45);
        drawConeArcApprox(gg, cx, cy, MAP_RADIUS * 2 / 3, 0xFF115E31);
        drawConeArcApprox(gg, cx, cy, MAP_RADIUS / 3, 0xFF0D4626);

        int sideX = (int) Math.round(MAP_RADIUS * 0.70710678D);
        int sideY = (int) Math.round(MAP_RADIUS * 0.70710678D);
        drawLine(gg, cx, cy, cx - sideX, cy - sideY, 0xFF0E5F2E);
        drawLine(gg, cx, cy, cx + sideX, cy - sideY, 0xFF0E5F2E);
        gg.vLine(cx, cy - MAP_RADIUS, cy, 0xFF0E5F2E);
        gg.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF2AFF7A);

        double range = Math.max(1.0D, snapshot.range());
        double fx = snapshot.forwardX();
        double fz = snapshot.forwardZ();
        double fLen = Math.sqrt(fx * fx + fz * fz);
        if (fLen < 1.0E-6D) {
            fx = 0.0D;
            fz = -1.0D;
        } else {
            fx /= fLen;
            fz /= fLen;
        }
        double rightX = -fz;
        double rightZ = fx;

        for (RadarTargetSnapshot target : snapshot.targets()) {
            double ahead = target.relX() * fx + target.relZ() * fz;
            double right = target.relX() * rightX + target.relZ() * rightZ;

            // Small radar has a 90-degree forward cone: ±45 degrees from the radar facing.
            if (ahead <= 0.0D || Math.abs(right) > ahead) continue;

            double scaledRight = (right / range) * MAP_RADIUS;
            double scaledAhead = (ahead / range) * MAP_RADIUS;
            double scaledLen = Math.sqrt(scaledRight * scaledRight + scaledAhead * scaledAhead);
            if (scaledLen > MAP_RADIUS && scaledLen > 1.0E-6D) {
                double clampScale = MAP_RADIUS / scaledLen;
                scaledRight *= clampScale;
                scaledAhead *= clampScale;
            }

            int px = cx + (int) Math.round(scaledRight);
            int py = cy - (int) Math.round(scaledAhead);
            if (target.selected()) {
                drawCircle(gg, px, py, 4, 0xFF339CFF, 0xFF001C44);
            } else {
                gg.fill(px - 2, py - 2, px + 3, py + 3, 0xFF2AFF7A);
                gg.renderOutline(px - 3, py - 3, 7, 7, 0xFF001A08);
            }
        }
    }

    private static void renderTargetReadout(GuiGraphics gg, Font font, int x, int y, int hudColor) {
        RadarTargetSnapshot target = selectedOrNearestTarget();
        if (target == null) {
            gg.drawString(font, "NO LOCK", x, y, 0xFF6FBF84, false);
            return;
        }

        int labelColor = target.selected() ? 0xFF339CFF : hudColor;
        gg.drawString(font, "TGT " + target.slot() + (target.selected() ? " ACTIVE" : " LOCK"), x, y, labelColor, true);
        gg.drawString(font, "DST " + meters(target.distance()), x, y + 10, 0xFFB5FFD0, false);
        gg.drawString(font, String.format(java.util.Locale.ROOT, "REL %.1f  CLS %.1f", target.relativeSpeed(), target.closingSpeed()), x, y + 20, 0xFFB5FFD0, false);
    }

    private static RadarTargetSnapshot selectedOrNearestTarget() {
        RadarTargetSnapshot nearest = null;
        for (RadarTargetSnapshot target : snapshot.targets()) {
            if (target.selected()) return target;
            if (nearest == null || target.distance() < nearest.distance()) nearest = target;
        }
        return nearest;
    }

    private static String meters(double value) {
        if (!Double.isFinite(value) || value <= 0.0D) return "0 m";
        if (value >= 1000.0D) return String.format(java.util.Locale.ROOT, "%.1f km", value / 1000.0D);
        return String.format(java.util.Locale.ROOT, "%.0f m", value);
    }

    private static void drawConeArcApprox(GuiGraphics gg, int cx, int cy, int radius, int color) {
        int prevX = cx + (int) Math.round(Math.cos(Math.toRadians(135.0D)) * radius);
        int prevY = cy - (int) Math.round(Math.sin(Math.toRadians(135.0D)) * radius);
        for (int a = 134; a >= 45; a -= 1) {
            double rad = Math.toRadians(a);
            int x = cx + (int) Math.round(Math.cos(rad) * radius);
            int y = cy - (int) Math.round(Math.sin(rad) * radius);
            drawLine(gg, prevX, prevY, x, y, color);
            prevX = x;
            prevY = y;
        }
    }

    private static void drawCircle(GuiGraphics gg, int cx, int cy, int r, int fillColor, int outlineColor) {
        for (int dy = -r - 1; dy <= r + 1; dy++) {
            for (int dx = -r - 1; dx <= r + 1; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 <= (r + 1) * (r + 1) && d2 >= (r - 1) * (r - 1)) {
                    gg.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, outlineColor);
                } else if (d2 <= r * r) {
                    gg.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, fillColor);
                }
            }
        }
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
