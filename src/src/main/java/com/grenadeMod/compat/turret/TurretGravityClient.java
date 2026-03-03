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
            this.imageWidth = 176;
            this.imageHeight = 72;
        }

        @Override
        protected void init() {
            super.init();

            int left = this.leftPos;
            int top = this.topPos;

            this.gravityBox = new EditBox(this.font, left + 20, top + 24, 60, 18, Component.literal("Gravity"));
            this.gravityBox.setValue(String.format(java.util.Locale.ROOT, "%.3f", this.menu.getGravity()));
            this.addRenderableWidget(this.gravityBox);

            this.apply = Button.builder(Component.literal("Apply"), btn -> {
                double g = parseGravity(this.gravityBox.getValue());
                TurretGravityFeature.NET.sendToServer(new TurretGravityFeature.SetGravityC2S(this.menu.shaftPos, g));
            }).bounds(left + 92, top + 23, 60, 20).build();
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
            // simple dark panel
            gg.fill(this.leftPos, this.topPos, this.leftPos + this.imageWidth, this.topPos + this.imageHeight, 0xAA000000);
            gg.drawString(this.font, "Gravity scale (0..2)", this.leftPos + 20, this.topPos + 10, 0xFFFFFF, false);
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
