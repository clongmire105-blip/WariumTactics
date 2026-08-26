package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

public class RsCameraUpgradeScreen extends AbstractContainerScreen<RsCameraUpgradeMenu> {
    private static final int PANEL = 0xFFD8DADC;
    private static final int PANEL_INSET = 0xFFC4C8CB;
    private static final int HEADER = 0xFF24292F;
    private static final int ACCENT = 0xFF57D38C;
    private static final String[] SLOT_LABELS = {"ZOOM", "NV", "LTD", "RWC", "ARM"};

    public RsCameraUpgradeScreen(RsCameraUpgradeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 72;
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        guiGraphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF15191D);
        guiGraphics.fill(x + 1, y + 1, x + this.imageWidth - 1, y + this.imageHeight - 1, PANEL);
        guiGraphics.fill(x + 1, y + 1, x + this.imageWidth - 1, y + 19, HEADER);
        guiGraphics.fill(x + 1, y + 19, x + this.imageWidth - 1, y + 21, ACCENT);

        guiGraphics.fill(x + 7, y + 25, x + this.imageWidth - 7, y + 67, PANEL_INSET);
        guiGraphics.fill(x + 7, y + 79, x + this.imageWidth - 7, y + 161, PANEL_INSET);
        for (int i = 0; i < 5; i++) {
            drawSlot(guiGraphics, x + 16 + i * 32, y + 31, true);
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlot(guiGraphics, x + 8 + col * 18, y + 84 + row * 18, false);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlot(guiGraphics, x + 8 + col * 18, y + 142, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, 8, 6, 0xFFFFFFFF, false);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, 8, this.inventoryLabelY, 0xFF30353A, false);
        for (int i = 0; i < SLOT_LABELS.length; i++) {
            String label = SLOT_LABELS[i];
            int centerX = 24 + i * 32;
            guiGraphics.drawString(this.font, label, centerX - this.font.width(label) / 2, 52, 0xFF343A40, false);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
        renderEmptySlotTooltip(guiGraphics, mouseX, mouseY);
    }

    private void renderEmptySlotTooltip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.hoveredSlot == null || this.hoveredSlot.hasItem()) return;
        int menuSlot = this.menu.slots.indexOf(this.hoveredSlot);
        if (menuSlot < 0 || menuSlot >= 5) return;
        Component name = switch (menuSlot) {
            case 0 -> ModItems.ZOOM_LENS_UPGRADE.get().getDescription();
            case 1 -> ModItems.NV_PHOTOCELL.get().getDescription();
            case 2 -> ModItems.LASER_DESIGNATOR.get().getDescription();
            case 3 -> ModItems.REMOTE_WEAPONS_COMPUTER.get().getDescription();
            case 4 -> ModItems.STEEL_HOUSING.get().getDescription();
            default -> null;
        };
        Component function = switch (menuSlot) {
            case 0 -> Component.literal("Variable optical zoom").withStyle(ChatFormatting.GRAY);
            case 1 -> Component.literal("Camera night vision").withStyle(ChatFormatting.GRAY);
            case 2 -> Component.literal("Laser designation and FM sharing").withStyle(ChatFormatting.GRAY);
            case 3 -> Component.literal("Camera-assisted weapon control").withStyle(ChatFormatting.GRAY);
            case 4 -> Component.literal("Steel camera reinforcement").withStyle(ChatFormatting.GRAY);
            default -> null;
        };
        if (name != null && function != null) {
            guiGraphics.renderTooltip(this.font, List.of(name, function), ItemStack.EMPTY.getTooltipImage(), mouseX, mouseY);
        }
    }

    private static void drawSlot(GuiGraphics guiGraphics, int x, int y, boolean upgrade) {
        int border = upgrade ? 0xFF3B7658 : 0xFF555A5E;
        guiGraphics.fill(x - 2, y - 2, x + 18, y + 18, border);
        guiGraphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF1F2428);
        guiGraphics.fill(x, y, x + 16, y + 16, 0xFF8E9498);
        guiGraphics.fill(x, y, x + 16, y + 1, 0xFF5E6468);
        guiGraphics.fill(x, y, x + 1, y + 16, 0xFF5E6468);
        guiGraphics.fill(x + 15, y + 1, x + 16, y + 16, 0xFFE7E9EA);
        guiGraphics.fill(x + 1, y + 15, x + 16, y + 16, 0xFFE7E9EA);
    }
}
