package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.laserdesignator.LaserFrequency;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Hex + HUD ON/OFF configuration UI for a single RS Camera block. */
public class RsCameraHudConfigScreen extends Screen {

    private static final int PANEL_W = 260;
    private static final int PANEL_H = 228;

    private final BlockPos cameraPos;
    private EditBox input;
    private EditBox laserFrequencyInput;
    private Button hudEnabledToggle;
    private Button nightVisionToggle;
    private Button mountModeToggle;

    private int parsedColor = RsCameraHudDefaults.DEFAULT_HUD_COLOR; // fallback
    private boolean valid = true;
    private boolean hudEnabled = true;
    private boolean nightVision = false;
    private boolean hasLaserDesignator = false;
    private int laserFrequency = LaserFrequency.DEFAULT_HZ;
    private RsCameraBlockEntity.CameraMountMode mountMode = RsCameraBlockEntity.CameraMountMode.TOP;

    public RsCameraHudConfigScreen(BlockPos cameraPos) {
        super(Component.literal("Camera HUD"));
        this.cameraPos = cameraPos;
    }

    @Override
    protected void init() {
        super.init();

        int px = (this.width - PANEL_W) / 2;
        int py = (this.height - PANEL_H) / 2;

        // Prefill with existing values if present
        String prefill = RsCameraHudDefaults.DEFAULT_HUD_HEX;
        try {
            var mc = Minecraft.getInstance();
            if (mc.level != null) {
                var be = mc.level.getBlockEntity(cameraPos);
                if (be instanceof RsCameraBlockEntity rbe) {
                    int argb = rbe.getHudColor();
                    prefill = String.format("#%06X", (argb & 0x00FFFFFF));
                    hudEnabled = rbe.isHudEnabled();
                    nightVision = rbe.isNightVisionEnabled();
                    mountMode = rbe.getMountMode();
                    hasLaserDesignator = rbe.hasLaserDesignatorUpgrade();
                    laserFrequency = rbe.getLaserFrequency();
                }
            }
        } catch (Throwable ignored) {
        }

        // Color input
        int inputX = px + 60;
        int inputY = py + 74;
        int inputW = PANEL_W - 70;
        int inputH = 20;

        this.input = new EditBox(this.font, inputX, inputY, inputW, inputH, Component.literal("#RRGGBB"));
        this.input.setValue(prefill);
        this.input.setMaxLength(9); // # + 8
        this.input.setFilter(s -> s.matches("[#0-9a-fA-F]*"));
        // Fires for paste/backspace/etc.
        this.input.setResponder(s -> updateParse());
        this.addRenderableWidget(this.input);

        this.laserFrequencyInput = new EditBox(this.font, px + 96, py + 100, PANEL_W - 106, 20,
                Component.literal("Laser FM frequency in Hz"));
        this.laserFrequencyInput.setMaxLength(9);
        this.laserFrequencyInput.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        this.laserFrequencyInput.setValue(Integer.toString(laserFrequency));
        this.laserFrequencyInput.setVisible(hasLaserDesignator);
        this.addRenderableWidget(this.laserFrequencyInput);

        // HUD toggle
        this.hudEnabledToggle = this.addRenderableWidget(Button.builder(hudEnabledLabel(), b -> {
            this.hudEnabled = !this.hudEnabled;
            this.hudEnabledToggle.setMessage(hudEnabledLabel());
        }).bounds(px + 10, py + 126, PANEL_W - 20, 20).build());

        // Night vision toggle (green TV stacked shader)
        this.nightVisionToggle = this.addRenderableWidget(Button.builder(nightVisionLabel(), b -> {
            this.nightVision = !this.nightVision;
            this.nightVisionToggle.setMessage(nightVisionLabel());
        }).bounds(px + 10, py + 148, PANEL_W - 20, 20).build());

        // Camera mount position
        this.mountModeToggle = this.addRenderableWidget(Button.builder(mountModeLabel(), b -> {
            this.mountMode = this.mountMode.next();
            this.mountModeToggle.setMessage(mountModeLabel());
        }).bounds(px + 10, py + 170, PANEL_W - 20, 20).build());

        // Done / Cancel
        int btnW = 80;
        int btnY = py + 198;
        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> trySendAndClose())
                .bounds(px + (PANEL_W / 2) - btnW - 6, btnY, btnW, 20)
                .build());

        this.addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> this.onClose())
                .bounds(px + (PANEL_W / 2) + 6, btnY, btnW, 20)
                .build());

        this.setFocused(this.input);
        updateParse();
    }

    private void updateParse() {
        if (this.input == null) return;
        int c = parseHexColor(this.input.getValue());
        if (c == -1) {
            valid = false;
            return;
        }
        valid = true;
        parsedColor = c;
    }

    private void trySendAndClose() {
        updateParse();
        if (!valid) return;
        if (hasLaserDesignator) {
            try {
                laserFrequency = LaserFrequency.sanitize(Integer.parseInt(laserFrequencyInput.getValue()));
            } catch (NumberFormatException ignored) {
                return;
            }
        }
        ModNetworking.INSTANCE.sendToServer(new SetRsCameraHudConfigC2SPacket(
                cameraPos, parsedColor, hudEnabled, nightVision, mountMode, laserFrequency));
        this.onClose();
    }

    @Override
    public void onClose() {
        super.onClose();
        RsCameraHudConfigClientEvents.markClosed();
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) mc.setScreen(null);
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
            trySendAndClose();
            return true;
        }
        boolean r = super.keyPressed(keyCode, scanCode, modifiers);
        updateParse();
        return r;
    }

    @Override
    public void tick() {
        super.tick();
        updateParse();
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gg);

        int px = (this.width - PANEL_W) / 2;
        int py = (this.height - PANEL_H) / 2;

        gg.fill(px, py, px + PANEL_W, py + PANEL_H, 0xCC000000);
        gg.renderOutline(px, py, PANEL_W, PANEL_H, 0xFF404040);

        gg.drawString(this.font, this.title, px + 10, py + 10, 0xFFFFFFFF, false);
        gg.drawString(this.font, Component.literal("Enter hex: #RRGGBB (or AARRGGBB)"), px + 10, py + 26, 0xFFB0B0B0, false);

        // Preview swatch
        int swatchX = px + 10;
        int swatchY = py + 46;
        gg.fill(swatchX, swatchY, swatchX + 44, swatchY + 16, valid ? parsedColor : 0xFFAA2222);
        gg.renderOutline(swatchX, swatchY, 44, 16, 0xFF202020);

        gg.drawString(this.font, Component.literal("CAM HUD"), swatchX + 54, swatchY + 4, valid ? parsedColor : 0xFFFF5555, true);

        gg.drawString(this.font, Component.literal("Hex:"), px + 10, py + 64, 0xFFB0B0B0, false);

        if (hasLaserDesignator) {
            gg.drawString(this.font, Component.literal("Laser FM [Hz]:"), px + 10, py + 106, 0xFFB0B0B0, false);
        }

        if (!valid) {
            gg.drawString(this.font, Component.literal("Invalid color"), px + 100, py + 64, 0xFFFF5555, false);
        }

        super.render(gg, mouseX, mouseY, partialTick);
    }

    private Component hudEnabledLabel() {
        return Component.literal("HUD: " + (hudEnabled ? "ON" : "OFF"));
    }

    private Component nightVisionLabel() {
        return Component.literal("Night Vision: " + (nightVision ? "ON" : "OFF") + "  (I toggles while viewing)");
    }

    private Component mountModeLabel() {
        return Component.literal("Camera Mount: " + mountMode.name());
    }

    /** @return ARGB int, or -1 if invalid. */
    private static int parseHexColor(String s) {
        if (s == null) return -1;
        String t = s.trim();
        if (t.startsWith("#")) t = t.substring(1);
        if (t.length() != 6 && t.length() != 8) return -1;
        try {
            long v = Long.parseLong(t, 16);
            if (t.length() == 6) {
                return (0xFF << 24) | (int) (v & 0xFFFFFF);
            } else {
                return (int) (v & 0xFFFFFFFFL);
            }
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
