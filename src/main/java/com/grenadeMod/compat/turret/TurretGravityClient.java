package com.grenadeMod.compat.turret;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Client GUI for editing turret ship gravity. */
public final class TurretGravityClient {
    private TurretGravityClient() {}

    public static final class Screen extends AbstractContainerScreen<TurretGravityFeature.GravityMenu> {

        private EditBox gravityBox;
        private Button apply;

        public Screen(TurretGravityFeature.GravityMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 220;
            this.imageHeight = 112;
        }

        @Override
        protected void init() {
            super.init();

            int left = this.leftPos;
            int top = this.topPos;

            this.gravityBox = new EditBox(this.font, left + 14, top + 44, 82, 20, Component.literal("Gravity scale"));
            this.gravityBox.setMaxLength(8);
            this.gravityBox.setValue(String.format(java.util.Locale.ROOT, "%.3f", this.menu.getGravity()));
            this.addRenderableWidget(this.gravityBox);

            this.apply = Button.builder(Component.literal("Apply"), btn -> {
                double g = parseGravity(this.gravityBox.getValue());
                TurretGravityFeature.NET.sendToServer(new TurretGravityFeature.SetGravityC2S(this.menu.shaftPos, g));
            }).bounds(left + 108, top + 43, 72, 22).build();
            this.addRenderableWidget(this.apply);
        }

        private static double parseGravity(String s) {
            try {
                return Double.parseDouble(s.trim());
            } catch (Throwable t) {
                return 1.0;
            }
        }

        @Override
        protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
            gg.fill(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, 0xCC000000);
            gg.renderOutline(this.leftPos, this.topPos, this.imageWidth, this.imageHeight, 0xFF55AAFF);

            int x = this.leftPos + 14;
            int y = this.topPos + 10;
            gg.drawString(this.font, "Turret Gravity", x, y, 0xFFFFFFFF, false);
            gg.drawString(this.font, "Gravity scale", x, y + 22, 0xFFBFD7FF, false);
            gg.drawString(this.font, "0.000 = zero-G", x, y + 62, 0xFFAAAAAA, false);
            gg.drawString(this.font, "1.000 = normal gravity", x, y + 74, 0xFFAAAAAA, false);
        }

        @Override
        protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
            // Suppress the default inventory-title labels; this compact utility
            // screen draws all labels explicitly in renderBg to avoid overlap.
        }

        @Override
        public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            this.renderBackground(gg);
            super.render(gg, mouseX, mouseY, partialTick);
            this.renderTooltip(gg, mouseX, mouseY);
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (this.gravityBox != null) this.gravityBox.tick();
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (this.gravityBox != null && this.gravityBox.isFocused()) {
                return this.gravityBox.keyPressed(keyCode, scanCode, modifiers) || this.gravityBox.canConsumeInput();
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public boolean charTyped(char codePoint, int modifiers) {
            if (this.gravityBox != null && this.gravityBox.isFocused()) {
                return this.gravityBox.charTyped(codePoint, modifiers);
            }
            return super.charTyped(codePoint, modifiers);
        }

        @Override
        public void onClose() {
            super.onClose();
            Minecraft.getInstance().setScreen(null);
        }
    }
}
