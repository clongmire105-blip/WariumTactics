package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class ModularRadarMapScreen extends Screen {
    private static final int PANEL_WIDTH = 270;
    private static final int PANEL_HEIGHT = 250;
    private static final int MAP_RADIUS = 82;
    private static final int UPDATE_INTERVAL_TICKS = 5;

    private ModularRadarSnapshot snapshot;
    private int ticksOpen;

    public ModularRadarMapScreen(ModularRadarSnapshot snapshot) {
        super(Component.literal("Modular Radar Map"));
        this.snapshot = snapshot == null ? ModularRadarSnapshot.empty(null) : snapshot;
    }

    public void updateSnapshot(ModularRadarSnapshot snapshot) {
        if (snapshot != null && snapshot.radarPos().equals(this.snapshot.radarPos())) {
            this.snapshot = snapshot;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) {
            this.onClose();
            return;
        }
        ticksOpen++;
        if (ticksOpen % UPDATE_INTERVAL_TICKS == 0 && snapshot != null && snapshot.validRadar()) {
            ModNetworking.INSTANCE.sendToServer(new RequestModularRadarSnapshotC2SPacket(snapshot.radarPos()));
        }
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        if (!RadarDisplayToggleClient.isRadarScreensVisible()) {
            this.onClose();
            return;
        }
        if (snapshot == null || !snapshot.validRadar() || !snapshot.functional()) {
            this.onClose();
            return;
        }

        this.renderBackground(gg);

        int left = (this.width - PANEL_WIDTH) / 2;
        int top = (this.height - PANEL_HEIGHT) / 2;
        int right = left + PANEL_WIDTH;
        int bottom = top + PANEL_HEIGHT;
        int cx = left + PANEL_WIDTH / 2;
        int cy = top + 184;

        gg.fill(left, top, right, bottom, 0xEE07110C);
        gg.renderOutline(left, top, PANEL_WIDTH, PANEL_HEIGHT, 0xFF2AFF7A);
        gg.drawString(this.font, this.title, left + 10, top + 8, 0xFF7CFF9B, false);

        renderStatus(gg, left, top);
        renderScope(gg, cx, cy, mouseX, mouseY);
        renderFooter(gg, left, bottom);

        super.render(gg, mouseX, mouseY, partialTick);
    }

    private void renderStatus(GuiGraphics gg, int left, int top) {
        int line = top + 24;
        if (!snapshot.validRadar()) {
            gg.drawString(this.font, Component.literal("Invalid radar core").withStyle(ChatFormatting.RED), left + 10, line, 0xFFFF5555, false);
            return;
        }

        int statusColor = snapshot.functional() ? 0xFF7CFF9B : 0xFFFFAA44;
        String status = snapshot.functional() ? "ONLINE" : "OFFLINE / BAD SHAPE";
        gg.drawString(this.font, "Status: " + status, left + 10, line, statusColor, false);
        gg.drawString(this.font, "Size: " + snapshot.size() + " / 6", left + 10, line + 12, 0xFFB5FFD0, false);
        gg.drawString(this.font, "Range: " + meters(snapshot.range()), left + 92, line + 12, 0xFFB5FFD0, false);
        gg.drawString(this.font, "Contacts: " + snapshot.targets().size(), left + 185, line + 12, 0xFFB5FFD0, false);
    }

    private void renderScope(GuiGraphics gg, int cx, int cy, int mouseX, int mouseY) {
        // Forward 180-degree radar fan. The radar origin sits on the bottom-center baseline.
        drawSemiCircleApprox(gg, cx, cy, MAP_RADIUS, 0xFF1C8F45);
        drawSemiCircleApprox(gg, cx, cy, MAP_RADIUS * 2 / 3, 0xFF115E31);
        drawSemiCircleApprox(gg, cx, cy, MAP_RADIUS / 3, 0xFF0D4626);

        // Forward fan boundary and centerline.
        gg.hLine(cx - MAP_RADIUS, cx + MAP_RADIUS, cy, 0xFF0E5F2E);
        gg.vLine(cx, cy - MAP_RADIUS, cy, 0xFF0E5F2E);
        gg.drawString(this.font, "FWD", cx - 11, cy - MAP_RADIUS - 12, 0xFF2AFF7A, false);

        // Radar origin marker.
        gg.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF2AFF7A);

        RadarTargetSnapshot hovered = null;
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
            // The modular radar is a forward-facing 180-degree sensor. Do not draw contacts behind the fan origin.
            if (ahead < 0.0D) continue;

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
                drawCircle(gg, px, py, 5, 0xFF339CFF, 0xFF001C44);
            } else {
                int color = 0xFF2AFF7A;
                gg.fill(px - 3, py - 3, px + 4, py + 4, color);
                gg.renderOutline(px - 4, py - 4, 9, 9, 0xFF001A08);
            }
            gg.drawString(this.font, String.valueOf(target.slot()), px + 7, py - 4, target.selected() ? 0xFFBBDFFF : 0xFFE4FFE9, false);

            if (mouseX >= px - 5 && mouseX <= px + 5 && mouseY >= py - 5 && mouseY <= py + 5) {
                hovered = target;
            }
        }

        if (hovered != null) {
            gg.renderComponentTooltip(this.font, tooltipFor(hovered), mouseX, mouseY);
        }
    }

    private void renderFooter(GuiGraphics gg, int left, int bottom) {
        String hint = "Updates: 4/s";
        gg.drawString(this.font, hint, left + 10, bottom - 18, 0xFF6FBF84, false);
    }

    private List<Component> tooltipFor(RadarTargetSnapshot target) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("Target " + target.slot()).withStyle(ChatFormatting.GREEN));
        lines.add(Component.literal("Distance: " + meters(target.distance())));
        lines.add(Component.literal(String.format("Relative speed: %.1f m/s", target.relativeSpeed())));
        lines.add(Component.literal(String.format("Closing speed: %.1f m/s", target.closingSpeed())));
        lines.add(Component.literal(String.format("Altitude delta: %.1f m", target.relY())));
        lines.add(Component.literal(String.format("Confirmation: %.0f", target.confirmation())));
        return lines;
    }

    private static String meters(double value) {
        if (!Double.isFinite(value) || value <= 0.0D) return "0 m";
        if (value >= 1000.0D) return String.format("%.1f km", value / 1000.0D);
        return String.format("%.0f m", value);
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

    private static void drawSemiCircleApprox(GuiGraphics gg, int cx, int cy, int radius, int color) {
        int prevX = cx - radius;
        int prevY = cy;
        for (int a = 175; a >= 0; a -= 5) {
            double rad = Math.toRadians(a);
            int x = cx + (int) Math.round(Math.cos(rad) * radius);
            int y = cy - (int) Math.round(Math.sin(rad) * radius);
            drawLine(gg, prevX, prevY, x, y, color);
            prevX = x;
            prevY = y;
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
