package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModItems;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class RsCameraUpgradeScreen extends AbstractContainerScreen<RsCameraUpgradeMenu> {
    private static final ResourceLocation HOPPER_TEXTURE = new ResourceLocation("minecraft", "textures/gui/container/hopper.png");

    public RsCameraUpgradeScreen(RsCameraUpgradeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 133;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        RenderSystem.setShaderTexture(0, HOPPER_TEXTURE);
        guiGraphics.blit(HOPPER_TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, 8, 6, 0x404040, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
        renderEmptySlotTooltip(guiGraphics, mouseX, mouseY);
    }

    private void renderEmptySlotTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.hoveredSlot == null || this.hoveredSlot.hasItem()) {
            return;
        }
        int idx = this.hoveredSlot.index;
        Component c = switch (idx) {
            case 0 -> ModItems.ZOOM_LENS_UPGRADE.get().getDescription();
            case 1 -> ModItems.NV_PHOTOCELL.get().getDescription();
            case 2 -> ModItems.LASER_DESIGNATOR.get().getDescription();
            case 3 -> ModItems.REMOTE_WEAPONS_COMPUTER.get().getDescription();
            case 4 -> ModItems.STEEL_HOUSING.get().getDescription();
            default -> null;
        };
        if (c != null) {
            guiGraphics.renderTooltip(this.font, List.of(c), ItemStack.EMPTY.getTooltipImage(), mouseX, mouseY);
        }
    }
}
