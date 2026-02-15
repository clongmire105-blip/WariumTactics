package com.grenadeMod.compat.hud;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Simple hex color input for per-vehicle HUD tint.
 *
 * Usage:
 *  - Right-click valkyrien_warium:vehicle_control_node with valkyrien_warium:control_shifter.
 *  - Enter #RRGGBB or RRGGBB (also accepts AARRGGBB).
 */
public class HudColorScreen extends Screen {

    private final BlockPos controlPos;
    private EditBox input;
    private Button done;
    private Button hudEnabledToggle;

    private int parsedColor = 0xFF55FF55; // fallback
    private boolean valid = true;
    private boolean hudEnabled = true;

    public HudColorScreen(BlockPos controlPos) {
        super(Component.literal("HUD Color"));
        this.controlPos = controlPos;
    }

    @Override
    protected void init() {
        super.init();

        int w = this.width;
        int h = this.height;

        // Prefill with existing color (if present)
        String prefill = "#55FF55";
        try {
            var mc = Minecraft.getInstance();
            if (mc.level != null) {
                var be = mc.level.getBlockEntity(controlPos);
                if (be != null) {
                    if (be.getPersistentData().contains("HudColor")) {
                        int argb = be.getPersistentData().getInt("HudColor");
                        prefill = String.format("#%06X", (argb & 0x00FFFFFF));
                    }
                    if (be.getPersistentData().contains("HudEnabled")) {
                        hudEnabled = be.getPersistentData().getBoolean("HudEnabled");
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        int boxW = 140;
        int boxH = 20;
        int x = (w - boxW) / 2;
        int y = (h / 2) - 10;

        this.input = new EditBox(this.font, x, y, boxW, boxH, Component.literal("#RRGGBB"));
        this.input.setValue(prefill);
        this.input.setMaxLength(9); // # + 8
        this.input.setFilter(s -> s.matches("[#0-9a-fA-F]*"));
        this.addRenderableWidget(this.input);

        int btnW = 70;
        this.done = Button.builder(Component.translatable("gui.done"), b -> {
            trySend();
        }).bounds((w / 2) - btnW - 5, y + 52, btnW, 20).build();
        this.addRenderableWidget(this.done);

        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
                .bounds((w / 2) + 5, y + 52, btnW, 20).build());

        this.hudEnabledToggle = this.addRenderableWidget(Button.builder(hudEnabledLabel(), b -> {
            this.hudEnabled = !this.hudEnabled;
            this.hudEnabledToggle.setMessage(hudEnabledLabel());
        }).bounds((w / 2) - 75, y + 28, 150, 20).build());

        this.setFocused(this.input);

        // Initial parse
        updateParse();
    }

    private void updateParse() {
        String s = this.input.getValue();
        int c = parseHexColor(s);
        if (c == -1) {
            valid = false;
            return;
        }
        valid = true;
        parsedColor = c;
    }

    private void trySend() {
        updateParse();
        if (!valid) return;
        ModNetworking.INSTANCE.sendToServer(new SetHudColorC2SPacket(controlPos, parsedColor, hudEnabled));
        this.onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // ESC
        if (keyCode == 256) {
            this.onClose();
            return true;
        }
        // ENTER
        if (keyCode == 257 || keyCode == 335) {
            trySend();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        boolean r = super.charTyped(codePoint, modifiers);
        updateParse();
        return r;
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gg);

        int w = this.width;
        int h = this.height;

        // Panel
        int pw = 260;
        int ph = 146;
        int px = (w - pw) / 2;
        int py = (h - ph) / 2 - 10;
        gg.fill(px, py, px + pw, py + ph, 0xCC000000);
        gg.renderOutline(px, py, pw, ph, 0xFF404040);

        // Title + instructions
        gg.drawString(this.font, this.title, px + 10, py + 10, 0xFFFFFFFF, false);
        gg.drawString(this.font, Component.literal("Enter hex: #RRGGBB (or AARRGGBB)"), px + 10, py + 26, 0xFFB0B0B0, false);

        // Preview swatch
        int swatchX = px + 10;
        int swatchY = py + 48;
        gg.fill(swatchX, swatchY, swatchX + 40, swatchY + 16, valid ? parsedColor : 0xFFAA2222);
        gg.renderOutline(swatchX, swatchY, 40, 16, 0xFF202020);

        // Sample text
        gg.drawString(this.font, Component.literal("HUD SAMPLE"), swatchX + 50, swatchY + 4, valid ? parsedColor : 0xFFFF5555, true);

        gg.drawString(this.font, Component.literal("HUD enabled:"), px + 10, py + 74, 0xFFB0B0B0, false);

        // Error
        if (!valid) {
            gg.drawString(this.font, Component.literal("Invalid color. Example: #55FF55"), px + 10, py + 92, 0xFFFF5555, false);
        }

        super.render(gg, mouseX, mouseY, partialTick);
    }

    private Component hudEnabledLabel() {
        return Component.literal("HUD: " + (hudEnabled ? "ON" : "OFF"));
    }

    /**
     * @return ARGB int, or -1 if invalid.
     */
    private static int parseHexColor(String s) {
        if (s == null) return -1;
        String t = s.trim();
        if (t.startsWith("#")) t = t.substring(1);

        if (t.length() != 6 && t.length() != 8) return -1;

        try {
            long v = Long.parseLong(t, 16);
            if (t.length() == 6) {
                // RRGGBB
                return (0xFF << 24) | (int) (v & 0xFFFFFF);
            } else {
                // AARRGGBB
                return (int) (v & 0xFFFFFFFFL);
            }
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
