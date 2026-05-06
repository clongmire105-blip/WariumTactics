package com.grenadeMod.compat.aws;

import com.grenadeMod.compat.ModNetworking;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

import java.util.Locale;

public final class MissileWarningHudClient {
    private MissileWarningHudClient() {}

    private static final int UPDATE_INTERVAL_TICKS = 5;
    private static final long STALE_TICKS = 25L;

    private static BlockPos activeControlPos;
    private static MissileWarningHudSnapshot snapshot = MissileWarningHudSnapshot.none();
    private static long lastRequestTick = -9999L;
    private static long lastUpdateTick = -9999L;

    public static void tick(Minecraft mc, BlockPos controlPos) {
        if (mc == null || mc.level == null || controlPos == null) {
            clear();
            return;
        }

        if (!controlPos.equals(activeControlPos)) {
            activeControlPos = controlPos.immutable();
            snapshot = MissileWarningHudSnapshot.none();
            lastRequestTick = -9999L;
            lastUpdateTick = -9999L;
        }

        long gt = mc.level.getGameTime();
        if (gt - lastRequestTick >= UPDATE_INTERVAL_TICKS) {
            ModNetworking.INSTANCE.sendToServer(new RequestMissileWarningHudSnapshotC2SPacket(activeControlPos));
            lastRequestTick = gt;
        }

        if (gt - lastUpdateTick > STALE_TICKS) {
            snapshot = MissileWarningHudSnapshot.none();
        }
    }

    public static void update(BlockPos controlPos, MissileWarningHudSnapshot incoming) {
        Minecraft mc = Minecraft.getInstance();
        if (controlPos == null || incoming == null) return;
        if (activeControlPos != null && !activeControlPos.equals(controlPos)) return;

        activeControlPos = controlPos.immutable();
        snapshot = incoming;
        if (mc.level != null) lastUpdateTick = mc.level.getGameTime();
    }

    public static void clear() {
        activeControlPos = null;
        snapshot = MissileWarningHudSnapshot.none();
        lastRequestTick = -9999L;
        lastUpdateTick = -9999L;
    }

    public static void renderHud(GuiGraphics gg, Font font, int screenWidth, int hudColor) {
        Minecraft mc = Minecraft.getInstance();
        if (gg == null || font == null || mc.level == null || snapshot == null || !snapshot.active()) return;

        long tick = mc.level.getGameTime();
        int urgency = snapshot.urgency();
        int period = urgency >= 3 ? 6 : 12;
        int onTicks = urgency >= 3 ? 3 : 6;
        if ((tick % period) >= onTicks) return;

        String main = urgency >= 3 ? "MISSILE" : "RADAR MISSILE";
        String sub = snapshot.distance() > 0.0D
                ? String.format(Locale.ROOT, "%.0f m", snapshot.distance())
                : "";

        int color = urgency >= 3 ? 0xFFFF3030 : 0xFFFFB000;
        int shadow = urgency >= 3 ? 0xFF320000 : 0xFF2A1600;

        int y = 30;
        drawCenteredScaled(gg, font, main, screenWidth / 2, y, 1.65F, color, shadow);
        if (!sub.isBlank()) {
            drawCenteredScaled(gg, font, sub, screenWidth / 2, y + 18, 1.0F, color, shadow);
        }
    }

    private static void drawCenteredScaled(GuiGraphics gg, Font font, String text, int cx, int y, float scale, int color, int shadowColor) {
        PoseStack pose = gg.pose();
        pose.pushPose();
        pose.translate(cx, y, 0.0D);
        pose.scale(scale, scale, 1.0F);
        int w = font.width(text);
        int x = -w / 2;
        gg.drawString(font, text, x + 1, 1, shadowColor, false);
        gg.drawString(font, text, x, 0, color, true);
        pose.popPose();
    }
}
