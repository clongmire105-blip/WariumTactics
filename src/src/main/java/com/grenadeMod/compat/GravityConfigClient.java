package com.grenadeMod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Client UI for setting turret-ship gravity (WariumVS GravityInducedShips attachment). */
public final class GravityConfigClient {

    private GravityConfigClient() {}

    /** Latest gravity value received from server for the currently-open screen. */
    static volatile double lastServerGravity = 1.0;

    public static void open(BlockPos shaftPos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.setScreen(new GravityConfigScreen(shaftPos));

        // Ask server for current value.
        ModNetworking.INSTANCE.sendToServer(new GravityQueryC2SPacket(shaftPos));
    }

    /** Called from S2C packet handler. */
    static void onServerGravity(BlockPos shaftPos, double gravity) {
        lastServerGravity = gravity;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (mc.screen instanceof GravityConfigScreen s) {
            if (s.shaftPos != null && s.shaftPos.equals(shaftPos)) {
                s.setGravityText(gravity);
            }
        }
    }

    static final class GravityConfigScreen extends Screen {
        final BlockPos shaftPos;
        private EditBox gravityBox;

        GravityConfigScreen(BlockPos shaftPos) {
            super(Component.literal("Turret Gravity"));
            this.shaftPos = shaftPos;
        }

        @Override
        protected void init() {
            int cx = this.width / 2;
            int cy = this.height / 2;

            this.gravityBox = new EditBox(this.font, cx - 60, cy - 10, 120, 20, Component.literal("Gravity"));
            this.gravityBox.setValue(String.format(java.util.Locale.ROOT, "%.3f", GravityConfigClient.lastServerGravity));
            this.addRenderableWidget(this.gravityBox);

            this.addRenderableWidget(Button.builder(Component.literal("Apply"), b -> {
                double g = parseGravity(this.gravityBox.getValue(), 1.0);
                g = Math.max(-2.0, Math.min(2.0, g));
                ModNetworking.INSTANCE.sendToServer(new GravitySetC2SPacket(this.shaftPos, g));
            }).bounds(cx - 60, cy + 20, 58, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                    .bounds(cx + 2, cy + 20, 58, 20).build());
        }

        void setGravityText(double g) {
            if (this.gravityBox != null) {
                this.gravityBox.setValue(String.format(java.util.Locale.ROOT, "%.3f", g));
            }
        }

        private static double parseGravity(String s, double def) {
            try {
                return Double.parseDouble(s.trim());
            } catch (Exception ignored) {
                return def;
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
