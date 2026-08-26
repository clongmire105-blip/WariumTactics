package com.grenadeMod.compat.hud;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Per-vehicle pilot HUD appearance and feature configuration. */
public class HudColorScreen extends Screen {
    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 278;

    private static final List<FeatureToggle> FEATURES = List.of(
            new FeatureToggle("Compass", HudFeatureConfig.COMPASS),
            new FeatureToggle("Coordinates", HudFeatureConfig.COORDINATES),
            new FeatureToggle("Pitch / Roll", HudFeatureConfig.ATTITUDE),
            new FeatureToggle("Speed", HudFeatureConfig.SPEED),
            new FeatureToggle("Transponder", HudFeatureConfig.TRANSPONDER),
            new FeatureToggle("Fuel", HudFeatureConfig.FUEL),
            new FeatureToggle("Weapons", HudFeatureConfig.WEAPONS),
            new FeatureToggle("Radar", HudFeatureConfig.RADAR),
            new FeatureToggle("Missile Warning", HudFeatureConfig.MISSILE_WARNING),
            new FeatureToggle("CCIP / Reticle", HudFeatureConfig.RETICLE),
            new FeatureToggle("Turret Direction", HudFeatureConfig.TURRET_INDICATOR)
    );

    private final BlockPos controlPos;
    private EditBox input;
    private Button hudEnabledToggle;
    private int parsedColor = 0xFF55FF55;
    private int featureMask = HudFeatureConfig.ALL;
    private boolean valid = true;
    private boolean hudEnabled = true;

    public HudColorScreen(BlockPos controlPos) {
        super(Component.literal("Pilot HUD Configuration"));
        this.controlPos = controlPos;
    }

    @Override
    protected void init() {
        super.init();
        String prefill = "#55FF55";
        try {
            var level = Minecraft.getInstance().level;
            var be = level == null ? null : level.getBlockEntity(controlPos);
            if (be != null) {
                var tag = be.getPersistentData();
                if (tag.contains("HudColor")) {
                    prefill = String.format("#%06X", tag.getInt("HudColor") & 0x00FFFFFF);
                }
                hudEnabled = !tag.contains("HudEnabled") || tag.getBoolean("HudEnabled");
                featureMask = tag.contains("HudFeatureMask")
                        ? HudFeatureConfig.sanitize(tag.getInt("HudFeatureMask"))
                        : HudFeatureConfig.ALL;
            }
        } catch (Throwable ignored) {
        }

        int px = (width - PANEL_WIDTH) / 2;
        int py = (height - PANEL_HEIGHT) / 2;

        input = new EditBox(font, px + 104, py + 37, 145, 20, Component.literal("#RRGGBB"));
        input.setValue(prefill);
        input.setMaxLength(9);
        input.setFilter(s -> s.matches("[#0-9a-fA-F]*"));
        addRenderableWidget(input);

        hudEnabledToggle = addRenderableWidget(Button.builder(hudEnabledLabel(), button -> {
            hudEnabled = !hudEnabled;
            button.setMessage(hudEnabledLabel());
        }).bounds(px + 255, py + 37, 95, 20).build());

        int startY = py + 80;
        for (int i = 0; i < FEATURES.size(); i++) {
            FeatureToggle feature = FEATURES.get(i);
            int column = i % 2;
            int row = i / 2;
            addRenderableWidget(Button.builder(featureLabel(feature), button -> {
                featureMask ^= feature.bit();
                button.setMessage(featureLabel(feature));
            }).bounds(px + 10 + (column * 172), startY + (row * 25), 166, 20).build());
        }

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> trySend())
                .bounds(px + 101, py + 246, 74, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), button -> onClose())
                .bounds(px + 185, py + 246, 74, 20).build());

        setFocused(input);
        updateParse();
    }

    private Component featureLabel(FeatureToggle feature) {
        boolean enabled = (featureMask & feature.bit()) != 0;
        return Component.literal(feature.name() + ": " + (enabled ? "ON" : "OFF"));
    }

    private Component hudEnabledLabel() {
        return Component.literal("HUD: " + (hudEnabled ? "ON" : "OFF"));
    }

    private void updateParse() {
        int color = parseHexColor(input.getValue());
        valid = color != -1;
        if (valid) parsedColor = color;
    }

    private void trySend() {
        updateParse();
        if (!valid) return;
        ModNetworking.INSTANCE.sendToServer(
                new SetHudColorC2SPacket(controlPos, parsedColor, hudEnabled, featureMask));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            onClose();
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            trySend();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        boolean result = super.charTyped(codePoint, modifiers);
        updateParse();
        return result;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        int px = (width - PANEL_WIDTH) / 2;
        int py = (height - PANEL_HEIGHT) / 2;
        graphics.fill(px, py, px + PANEL_WIDTH, py + PANEL_HEIGHT, 0xE6101113);
        graphics.renderOutline(px, py, PANEL_WIDTH, PANEL_HEIGHT, 0xFF687078);

        graphics.drawString(font, title, px + 10, py + 10, 0xFFFFFFFF, false);
        graphics.drawString(font, "HUD color", px + 10, py + 43, 0xFFC5C8CC, false);
        graphics.fill(px + 70, py + 39, px + 94, py + 55, valid ? parsedColor : 0xFFAA2222);
        graphics.renderOutline(px + 70, py + 39, 24, 16, 0xFF303438);
        graphics.drawString(font, "Visible elements", px + 10, py + 66, 0xFFC5C8CC, false);
        if (!valid) {
            graphics.drawString(font, "Use #RRGGBB or #AARRGGBB", px + 104, py + 60, 0xFFFF5555, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static int parseHexColor(String value) {
        if (value == null) return -1;
        String text = value.trim();
        if (text.startsWith("#")) text = text.substring(1);
        if (text.length() != 6 && text.length() != 8) return -1;
        try {
            long parsed = Long.parseLong(text, 16);
            return text.length() == 6
                    ? 0xFF000000 | (int) (parsed & 0xFFFFFF)
                    : (int) parsed;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private record FeatureToggle(String name, int bit) {
    }
}
