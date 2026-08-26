package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.ModItems;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.grenadeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Locale;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LaserDesignationHudClient {
    private LaserDesignationHudClient() {}

    private static LaserDesignationStatusS2CPacket status = new LaserDesignationStatusS2CPacket(LaserDesignationStatusS2CPacket.CLEAR, 0, 100, 0, "");
    private static LaserDesignationWarningS2CPacket warning = new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.CLEAR, 0, "");
    private static long statusUntilTick = -9999L;
    private static long warningUntilTick = -9999L;
    private static long statusReceivedTick = -9999L;
    private static long secondLostBeepTick = -1L;
    private static long lostFlashStartedTick = -9999L;
    private static long hitConfirmUntilTick = -9999L;
    private static final ResourceLocation DESIGNATOR_BEEP = ResourceLocation.fromNamespaceAndPath("crusty_chunks", "beep");

    public static void updateStatus(LaserDesignationStatusS2CPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        int previousState = status.state();
        status = msg == null ? new LaserDesignationStatusS2CPacket(LaserDesignationStatusS2CPacket.CLEAR, 0, 100, 0, "") : msg;
        long now = mc.level == null ? 0L : mc.level.getGameTime();
        statusReceivedTick = now;

        if (status.state() == LaserDesignationStatusS2CPacket.PAINTED && previousState != LaserDesignationStatusS2CPacket.PAINTED) {
            lostFlashStartedTick = -9999L;
            playDesignatorBeep(1.75F);
        } else if (status.state() == LaserDesignationStatusS2CPacket.LOST && previousState != LaserDesignationStatusS2CPacket.LOST) {
            lostFlashStartedTick = now;
            playDesignatorBeep(1.35F);
            secondLostBeepTick = now + 4L;
        }

        statusUntilTick = switch (status.state()) {
            case LaserDesignationStatusS2CPacket.CLEAR -> now;
            case LaserDesignationStatusS2CPacket.LOST -> now + Math.max(45L, status.cooldownTicks());
            case LaserDesignationStatusS2CPacket.COOLDOWN -> now + Math.max(12L, status.cooldownTicks());
            default -> now + 16L;
        };
    }

    public static void updateWarning(LaserDesignationWarningS2CPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        warning = msg == null ? new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.CLEAR, 0, "") : msg;
        long now = mc.level == null ? 0L : mc.level.getGameTime();
        warningUntilTick = warning.state() == LaserDesignationWarningS2CPacket.CLEAR
                ? now
                : now + Math.max(1, warning.displayTicks());
    }

    public static void triggerHitConfirm() {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? 0L : mc.level.getGameTime();
        hitConfirmUntilTick = now + 18L;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        long now = mc.level.getGameTime();
        if (now > statusUntilTick && status.state() != LaserDesignationStatusS2CPacket.CLEAR) {
            status = new LaserDesignationStatusS2CPacket(LaserDesignationStatusS2CPacket.CLEAR, 0, 100, 0, "");
        }
        if (now > warningUntilTick && warning.state() != LaserDesignationWarningS2CPacket.CLEAR) {
            warning = new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.CLEAR, 0, "");
        }
        if (secondLostBeepTick >= 0L && now >= secondLostBeepTick) {
            playDesignatorBeep(1.35F);
            secondLostBeepTick = -1L;
        }
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || !player.isUsingItem() || !player.getUseItem().is(ModItems.LASER_DESIGNATOR_SCOPE.get())) return;
        // Vanilla spyglass is 0.1F. Keep this a little wider so tracking fast aircraft is usable.
        event.setFOV(event.getFOV() * 0.18D);
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() == null || !event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        long tick = mc.level.getGameTime();

        renderPilotWarning(gg, font, sw, tick);
        if (RsCameraClientState.isViewing()) return;
        renderDesignatorStatus(gg, font, sw, sh);
    }

    public static void renderCameraDesignationStatus(GuiGraphics gg, Font font, int x, int y, int hudColor) {
        long now = currentTick();
        if (isLostFlashActive(now)) {
            int textColor = visibleHudColor(hudColor);
            gg.drawString(font, "LTD ONLINE", x, y, textColor, true);
            if (isLostFlashVisible(now)) {
                gg.drawString(font, "PAINT LOCK LOST", x, y + 11, textColor, true);
            }
            return;
        }
        if (status.state() == LaserDesignationStatusS2CPacket.CLEAR) return;

        StatusLine line = cameraStatusLine(hudColor);
        if (line == null) return;

        int textColor = visibleHudColor(hudColor);
        gg.drawString(font, "LTD ONLINE", x, y, textColor, true);
        gg.drawString(font, line.text(), x, y + 11, line.color(), true);

        int nextY = y + 22;
        String mode = RsCameraClientState.getCameraDesignationPointMode();
        if (RsCameraClientState.isCameraDesignationModeEnabled() && mode != null && !mode.isBlank()) {
            String suffix = RsCameraClientState.isCameraDesignationPointActive() ? " LOCK" : " READY";
            gg.drawString(font, "MODE " + mode + suffix, x, nextY, textColor, true);
            nextY += 11;
        }
        if (status.shipName() != null && !status.shipName().isBlank()
                && (status.state() == LaserDesignationStatusS2CPacket.PAINTING || status.state() == LaserDesignationStatusS2CPacket.PAINTED)) {
            gg.drawString(font, status.shipName(), x, nextY, textColor, true);
            nextY += 11;
        }

    }

    public static void renderCameraDesignationWorldBlip(GuiGraphics gg, Font font, Minecraft mc, int screenWidth, int screenHeight, int hudColor) {
        if (gg == null || mc == null || mc.gameRenderer == null) return;
        if (!RsCameraClientState.isViewing() || !RsCameraClientState.isCameraDesignationPointActive()) return;

        Vec3 target = RsCameraClientState.getCameraDesignationPoint();
        if (target == null) return;
        int sx = screenWidth / 2;
        int sy = screenHeight / 2;

        drawEvenHudDiamond(gg, sx, sy, 8, 0xAAFFD000, 0xDDFFD000);
        String xCoord = String.format(Locale.ROOT, "X %.0f", target.x);
        String zCoord = String.format(Locale.ROOT, "Z %.0f", target.z);
        int coordGap = 10;
        int coordWidth = font.width(xCoord) + coordGap + font.width(zCoord);
        int coordX = sx - (coordWidth / 2);
        int coordY = sy + 17;
        gg.drawString(font, xCoord, coordX, coordY, 0xDDFFD000, true);
        gg.drawString(font, zCoord, coordX + font.width(xCoord) + coordGap, coordY, 0xDDFFD000, true);
    }

    public static void renderHitConfirmReticle(GuiGraphics gg, int cx, int cy, int hudColor) {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? 0L : mc.level.getGameTime();
        if (now > hitConfirmUntilTick) return;

        int color = visibleHudColor(hudColor);
        drawHudLine(gg, cx - 46, cy - 34, cx - 15, cy - 10, color);
        drawHudLine(gg, cx + 46, cy - 34, cx + 15, cy - 10, color);
        drawHudLine(gg, cx - 46, cy + 34, cx - 15, cy + 10, color);
        drawHudLine(gg, cx + 46, cy + 34, cx + 15, cy + 10, color);
        drawHudLine(gg, cx - 28, cy, cx - 12, cy, color);
        drawHudLine(gg, cx + 12, cy, cx + 28, cy, color);
        drawHudLine(gg, cx, cy - 28, cx, cy - 12, color);
        drawHudLine(gg, cx, cy + 12, cx, cy + 28, color);
    }

    private static void drawEvenHudDiamond(GuiGraphics gg, int cx, int cy, int radius, int lineColor, int cornerColor) {
        int r = Math.max(2, radius);
        for (int i = 0; i < r; i++) {
            drawPixel(gg, cx - 1 - i, cy - r + i, lineColor);
            drawPixel(gg, cx + i, cy - r + i, lineColor);
            drawPixel(gg, cx - r + i, cy + i, lineColor);
            drawPixel(gg, cx + r - 1 - i, cy + i, lineColor);
        }

        drawPixel(gg, cx - 1, cy - r, cornerColor);
        drawPixel(gg, cx, cy - r, cornerColor);
        drawPixel(gg, cx + r - 1, cy - 1, cornerColor);
        drawPixel(gg, cx + r - 1, cy, cornerColor);
        drawPixel(gg, cx - 1, cy + r - 1, cornerColor);
        drawPixel(gg, cx, cy + r - 1, cornerColor);
        drawPixel(gg, cx - r, cy - 1, cornerColor);
        drawPixel(gg, cx - r, cy, cornerColor);
    }

    private static void drawPixel(GuiGraphics gg, int x, int y, int color) {
        gg.fill(x, y, x + 1, y + 1, color);
    }

    private static void drawHudLine(GuiGraphics gg, int x0, int y0, int x1, int y1, int color) {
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

    private static StatusLine cameraStatusLine(int hudColor) {
        int color = visibleHudColor(hudColor);
        return switch (status.state()) {
            case LaserDesignationStatusS2CPacket.SEARCHING ->
                    RsCameraClientState.isCameraDesignationModeEnabled()
                            ? new StatusLine("SELECT POINT", color, 0, 0)
                            : null;
            case LaserDesignationStatusS2CPacket.PAINTING -> {
                double seconds = status.progressTicks() / 20.0D;
                yield new StatusLine(String.format(Locale.ROOT, "PAINTING %.1f / %.1fs", seconds, status.requiredTicks() / 20.0D),
                        color, status.progressTicks(), Math.max(1, status.requiredTicks()));
            }
            case LaserDesignationStatusS2CPacket.PAINTED ->
                    new StatusLine(RsCameraClientState.isCameraDesignationPointActive() ? "POINT LOCKED" : "VEHICLE PAINTED",
                            color, status.requiredTicks(), Math.max(1, status.requiredTicks()));
            case LaserDesignationStatusS2CPacket.LOST -> {
                if (status.cooldownTicks() > 0) {
                    int remaining = remainingCooldownTicks();
                    yield new StatusLine(String.format(Locale.ROOT, "WAIT %.1fs", remaining / 20.0D),
                            color, remaining, Math.max(1, LaserDesignationServerEvents.COOLDOWN_TICKS));
                }
                yield new StatusLine("TARGET LOST", color, 0, 0);
            }
            case LaserDesignationStatusS2CPacket.COOLDOWN ->
                    new StatusLine(String.format(Locale.ROOT, "WAIT %.1fs", remainingCooldownTicks() / 20.0D),
                            color, remainingCooldownTicks(), Math.max(1, LaserDesignationServerEvents.COOLDOWN_TICKS));
            default -> null;
        };
    }

    private static int visibleHudColor(int hudColor) {
        return (hudColor >>> 24) == 0 ? (0xFF000000 | (hudColor & 0x00FFFFFF)) : hudColor;
    }

    private static void renderPilotWarning(GuiGraphics gg, Font font, int sw, long tick) {
        if (warning.state() == LaserDesignationWarningS2CPacket.CLEAR) return;

        int color;
        String main;
        if (warning.state() == LaserDesignationWarningS2CPacket.BEING_PAINTED) {
            color = 0xFFFFB000;
            main = "DESIGNATED";
            int period = 14;
            if ((tick % period) >= (period / 2)) return;
        } else if (warning.state() == LaserDesignationWarningS2CPacket.PAINT_LOCKED) {
            color = 0xFFFF3030;
            main = "PAINTED";
        } else {
            color = 0xFFAAAAAA;
            main = "PAINT LOST";
        }

        drawCenteredScaled(gg, font, main, sw / 2, 62, 1.55F, color, 0x88000000);
    }

    private static void renderDesignatorStatus(GuiGraphics gg, Font font, int sw, int sh) {
        long now = currentTick();
        if (isLostFlashActive(now)) {
            if (isLostFlashVisible(now)) {
                drawCentered(gg, font, Component.literal("PAINT LOCK LOST"), sw / 2, sh - 116, 0xFF55FF55);
            }
            return;
        }
        if (status.state() == LaserDesignationStatusS2CPacket.CLEAR) return;

        StatusLine statusLine = statusLine();
        if (statusLine == null) return;
        String line = statusLine.text();
        int color = statusLine.color();
        int y = sh - 116;
        if (status.shipName() != null && !status.shipName().isBlank()
                && (status.state() == LaserDesignationStatusS2CPacket.PAINTING || status.state() == LaserDesignationStatusS2CPacket.PAINTED)) {
            drawCentered(gg, font, Component.literal(status.shipName()), sw / 2, y - 12, 0xFF55FF55);
        }
        drawCentered(gg, font, Component.literal(line), sw / 2, y, color);

    }

    private static StatusLine statusLine() {
        return switch (status.state()) {
            case LaserDesignationStatusS2CPacket.SEARCHING -> null;
            case LaserDesignationStatusS2CPacket.PAINTING -> {
                double seconds = status.progressTicks() / 20.0D;
                yield new StatusLine(String.format(Locale.ROOT, "PAINTING %.1f / %.1fs", seconds, status.requiredTicks() / 20.0D),
                        0xFF55FF55, status.progressTicks(), Math.max(1, status.requiredTicks()));
            }
            case LaserDesignationStatusS2CPacket.PAINTED -> isHandheldWorldPointPaint()
                    ? null
                    : new StatusLine("VEHICLE PAINTED", 0xFF55FF55, status.requiredTicks(), Math.max(1, status.requiredTicks()));
            case LaserDesignationStatusS2CPacket.LOST -> {
                if (status.cooldownTicks() > 0) {
                    int remaining = remainingCooldownTicks();
                    yield new StatusLine(String.format(Locale.ROOT, "LOCK LOST - COOLING %.1fs", remaining / 20.0D),
                            0xFF55FF55, remaining, Math.max(1, LaserDesignationServerEvents.COOLDOWN_TICKS));
                }
                yield new StatusLine("PAINT LOCK LOST", 0xFF55FF55, 0, 0);
            }
            case LaserDesignationStatusS2CPacket.COOLDOWN ->
                    new StatusLine(String.format(Locale.ROOT, "COOLDOWN %.1fs", remainingCooldownTicks() / 20.0D),
                            0xFF55FF55, remainingCooldownTicks(), Math.max(1, LaserDesignationServerEvents.COOLDOWN_TICKS));
            default -> null;
        };
    }

    private static boolean isHandheldWorldPointPaint() {
        return "PAINTED POINT".equals(status.shipName());
    }

    private static int remainingCooldownTicks() {
        Minecraft mc = Minecraft.getInstance();
        long now = mc.level == null ? statusReceivedTick : mc.level.getGameTime();
        long elapsed = Math.max(0L, now - statusReceivedTick);
        return Math.max(0, status.cooldownTicks() - (int) elapsed);
    }

    private static long currentTick() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0L : mc.level.getGameTime();
    }

    private static boolean isLostFlashActive(long now) {
        long age = now - lostFlashStartedTick;
        return age >= 0L && age < 40L;
    }

    private static boolean isLostFlashVisible(long now) {
        long age = now - lostFlashStartedTick;
        return age >= 0L && (age < 7L || age >= 13L && age < 20L || age >= 26L && age < 33L);
    }

    private static void drawCentered(GuiGraphics gg, Font font, Component text, int cx, int y, int color) {
        int w = font.width(text);
        gg.drawString(font, text, cx - (w / 2), y, color, true);
    }

    private static void playDesignatorBeep(float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        SoundEvent beep = ForgeRegistries.SOUND_EVENTS.getValue(DESIGNATOR_BEEP);
        if (beep == null) return;
        mc.level.playLocalSound(mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                beep, SoundSource.PLAYERS, 0.75F, pitch, false);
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

    private static void clear() {
        status = new LaserDesignationStatusS2CPacket(LaserDesignationStatusS2CPacket.CLEAR, 0, 100, 0, "");
        warning = new LaserDesignationWarningS2CPacket(LaserDesignationWarningS2CPacket.CLEAR, 0, "");
        statusUntilTick = -9999L;
        warningUntilTick = -9999L;
        statusReceivedTick = -9999L;
        secondLostBeepTick = -1L;
        lostFlashStartedTick = -9999L;
        hitConfirmUntilTick = -9999L;
    }

    private record StatusLine(String text, int color, int barTicks, int barMaxTicks) {}
}
