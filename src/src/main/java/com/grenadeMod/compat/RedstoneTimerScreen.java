package com.grenadeMod.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.AttachFace;

public class RedstoneTimerScreen extends AbstractContainerScreen<RedstoneTimerBlock.RedstoneTimerMenu> {
    private EditBox delayInput;

    public RedstoneTimerScreen(RedstoneTimerBlock.RedstoneTimerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = 176;
        this.imageHeight = 90;
    }

    @Override
    protected void init() {
        super.init();
        String oldVal = this.delayInput != null ? this.delayInput.getValue() : String.valueOf(this.menu.getBlockEntity().getDelay());
        int inputWidth = 50;
        int labelWidth = this.font.width(Component.translatable("gui.wariumtactics.redstone_timer.ticks"));
        int totalWidth = labelWidth + 5 + inputWidth; // 5 pixels spacing
        
        int startX = (this.imageWidth - totalWidth) / 2;
        
        this.delayInput = new EditBox(this.font, this.leftPos + startX + labelWidth + 5, this.topPos + 35, inputWidth, 20, Component.literal("Delay"));
        this.delayInput.setValue(oldVal);
        this.delayInput.setFilter(s -> s.matches("\\d*"));
        this.addRenderableWidget(this.delayInput);

        int buttonWidth = 56;
        this.addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> {
            try {
                int delay = Integer.parseInt(this.delayInput.getValue());
                ModNetworking.INSTANCE.sendToServer(new ModNetworking.UpdateTimerDelayPacket(this.menu.getBlockEntity().getBlockPos(), delay));
                this.onClose();
            } catch (NumberFormatException ignored) {}
        }).bounds(this.leftPos + (this.imageWidth - buttonWidth) / 2, this.topPos + 60, buttonWidth, 20).build());

        this.setFocused(this.delayInput);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTicks) {
        this.renderBackground(gg);
        super.render(gg, mouseX, mouseY, partialTicks);
        this.renderTooltip(gg, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics gg, float partialTicks, int mouseX, int mouseY) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        // Draw a simple gray rectangle as background
        gg.fill(this.leftPos, this.topPos, this.leftPos + imageWidth, this.topPos + imageHeight, 0xFFC6C6C6);
        // Draw outline
        gg.renderOutline(this.leftPos, this.topPos, imageWidth, imageHeight, 0xFF000000);
    }

    @Override
    protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
        gg.drawString(this.font, this.title, (this.imageWidth - this.font.width(this.title)) / 2, 6, 4210752, false);
        
        // Display facing direction
        BlockState state = this.menu.getBlockEntity().getBlockState();
        Direction facing = state.getValue(RedstoneTimerBlock.FACING);
        AttachFace face = state.getValue(RedstoneTimerBlock.FACE);
        String directionName = facing.getName();
        if (face == AttachFace.CEILING) directionName = "down";
        else if (face == AttachFace.FLOOR) directionName = "up";
        // Wait, RedstoneTimerBlock extends FaceAttachedHorizontalDirectionalBlock.
        // Usually it points HORIZONTALLY even if on floor/ceiling?
        // Let's just show the facing and the face.
        Component facingText = Component.translatable("gui.wariumtactics.redstone_timer.facing", facing.getName() + " (" + face.getSerializedName() + ")");
        gg.drawString(this.font, facingText, (this.imageWidth - this.font.width(facingText)) / 2, 20, 4210752, false);

        Component ticksLabel = Component.translatable("gui.wariumtactics.redstone_timer.ticks");
        int inputWidth = 50;
        int labelWidth = this.font.width(ticksLabel);
        int totalWidth = labelWidth + 5 + inputWidth;
        int startX = (this.imageWidth - totalWidth) / 2;
        
        gg.drawString(this.font, ticksLabel, startX, 35 + (20 - 9) / 2, 4210752, false); // Vertical center with input box (height 20, font 9)
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) { // Escape
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        return super.mouseClicked(mx, my, button);
    }
}
