package com.grenadeMod.compat.camera;

import com.mojang.blaze3d.systems.RenderSystem;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.camera.StopViewingC2SPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;

/**
 * Overlay screen for remote-sight mode.
 *
 * Key design points:
 *  - Captures mouse/buttons to prevent breaking/placing blocks while viewing
 *  - Provides a cursor that can move around the locked view
 *  - Renders yaw/pitch above the hotbar
 */
public class RemoteSightScreen extends Screen {

    private void enablePassEvents() {
        try {
            Field f = Screen.class.getDeclaredField("passEvents");
            f.setAccessible(true);
            f.setBoolean(this, true);
        } catch (Throwable ignored) {
            // field may not exist in this mapping; fine.
        }
    }


    // Maximum angle deflection derived from cursor position.
    // This will later be driven by weapon limits, but it feels like a decent "tank sight" default.
    private static final float MAX_YAW_DEG = 30.5f;
    private static final float MAX_PITCH_DEG = 22.5f;

    // Cursor travel scaling: pixels per degree of deflection.
    // Keep modest so the aim box stays comfortably within the screen.
    private static final float PX_PER_DEG = 6.0f;

    public RemoteSightScreen() {
        super(Component.literal("Remote Sight"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        enablePassEvents();
        super.init();
        RemoteSightClientState.resetToCenter();
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        // GuiEventListener#mouseMoved is void in 1.20.1; we simply track the cursor and consume
        // click/drag interactions elsewhere.
        clampAndSet(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        clampAndSet(mouseX, mouseY);
        return true;
    }

    private static void clampAndSet(double x, double y) {
    Minecraft mc = Minecraft.getInstance();
    int w = mc.getWindow().getGuiScaledWidth();
    int h = mc.getWindow().getGuiScaledHeight();

    double centerX = w * 0.5;
    double centerY = h * 0.5;

    // Define an "aim box" around the center that represents the full +/- yaw and +/- pitch limits.
    double halfW = MAX_YAW_DEG * PX_PER_DEG;
    double halfH = MAX_PITCH_DEG * PX_PER_DEG;

    // Clamp cursor to the aim box (do NOT allow going beyond limits).
    x = Math.max(centerX - halfW, Math.min(centerX + halfW, x));
    y = Math.max(centerY - halfH, Math.min(centerY + halfH, y));

    RemoteSightClientState.cursorX = x;
    RemoteSightClientState.cursorY = y;

    // Normalize to [-1,1] relative to the aim box.
    double nx = (x - centerX) / halfW;
    double ny = (y - centerY) / halfH;

    // Map to degrees.
    // Invert pitch so: up = positive, down = negative (screen Y increases downward).
    RemoteSightClientState.aimYaw = (float) (nx * MAX_YAW_DEG);
    RemoteSightClientState.aimPitch = (float) (-ny * MAX_PITCH_DEG);
}

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Consume all clicks so no world interaction happens.
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // ESC or BACKSPACE should fully exit remote-sight (return to player POV).
        if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            ModNetworking.INSTANCE.sendToServer(new StopViewingC2SPacket());
            this.onClose();
            return true;
        }
        return true; // consume all keys so the world doesn't receive them
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        // Render the game behind us
        super.render(gg, mouseX, mouseY, partialTick);

        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();

// Draw an orange outline showing the yaw/pitch limits (aim box).
int borderColor = 0xFFFF7A00; // neon orange
double centerX = w * 0.5;
double centerY = h * 0.5;
int minX = (int) Math.round(centerX - (MAX_YAW_DEG * PX_PER_DEG));
int maxX = (int) Math.round(centerX + (MAX_YAW_DEG * PX_PER_DEG));
int minY = (int) Math.round(centerY - (MAX_PITCH_DEG * PX_PER_DEG)); // +pitch (up)
int maxY = (int) Math.round(centerY + (MAX_PITCH_DEG * PX_PER_DEG)); // -pitch (down)

// 1px outline rectangle
gg.fill(minX, minY, maxX + 1, minY + 1, borderColor); // top
gg.fill(minX, maxY, maxX + 1, maxY + 1, borderColor); // bottom
gg.fill(minX, minY, minX + 1, maxY + 1, borderColor); // left
gg.fill(maxX, minY, maxX + 1, maxY + 1, borderColor); // right


        // Draw a simple cursor/crosshair
        int cx = (int) RemoteSightClientState.cursorX;
        int cy = (int) RemoteSightClientState.cursorY;
        int size = 4;

        // Crosshair lines (white)
        gg.fill(cx - size, cy, cx + size + 1, cy + 1, 0xFFFFFFFF);
        gg.fill(cx, cy - size, cx + 1, cy + size + 1, 0xFFFFFFFF);

        // Yaw/pitch text above the hotbar in neon orange
        int color = 0xFFFF7A00;
        String text = String.format("Yaw: %+.1f   Pitch: %+.1f", RemoteSightClientState.aimYaw, RemoteSightClientState.aimPitch);
        int textW = mc.font.width(text);
        int x = (w - textW) / 2;
        int y = h - 62; // slightly above hotbar
        gg.drawString(mc.font, text, x, y, color, true);
    }
}
