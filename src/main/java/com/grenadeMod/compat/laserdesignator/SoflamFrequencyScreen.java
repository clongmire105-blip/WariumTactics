package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Small client input screen used by shift-use on the SOFLAM. */
public final class SoflamFrequencyScreen extends Screen {
    private final InteractionHand hand;
    private EditBox frequencyInput;
    private Component validationMessage = Component.empty();

    private SoflamFrequencyScreen(InteractionHand hand) {
        super(Component.literal("SOFLAM FM Frequency"));
        this.hand = hand == null ? InteractionHand.MAIN_HAND : hand;
    }

    public static void open(InteractionHand hand) {
        Minecraft.getInstance().setScreen(new SoflamFrequencyScreen(hand));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int top = this.height / 2 - 34;
        ItemStack held = this.minecraft == null || this.minecraft.player == null
                ? ItemStack.EMPTY
                : this.minecraft.player.getItemInHand(hand);

        frequencyInput = new EditBox(this.font, cx - 70, top + 22, 140, 20, Component.literal("Frequency in Hz"));
        frequencyInput.setMaxLength(9);
        frequencyInput.setFilter(value -> value.isEmpty() || value.chars().allMatch(Character::isDigit));
        frequencyInput.setValue(Integer.toString(LaserFrequency.get(held)));
        addRenderableWidget(frequencyInput);
        addRenderableWidget(Button.builder(Component.literal("Set"), button -> submit())
                .bounds(cx - 45, top + 49, 90, 20)
                .build());
        setInitialFocus(frequencyInput);
    }

    private void submit() {
        int frequency;
        try {
            frequency = Integer.parseInt(frequencyInput.getValue());
        } catch (NumberFormatException ignored) {
            validationMessage = Component.literal("Enter a positive integer.");
            return;
        }
        if (frequency <= 0) {
            validationMessage = Component.literal("Frequency must be greater than zero.");
            return;
        }

        frequency = LaserFrequency.sanitize(frequency);
        if (minecraft != null && minecraft.player != null) {
            LaserFrequency.set(minecraft.player.getItemInHand(hand), frequency);
        }
        ModNetworking.INSTANCE.sendToServer(new SetSoflamFrequencyC2SPacket(hand, frequency));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            submit();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        int cx = this.width / 2;
        int top = this.height / 2 - 34;
        graphics.drawCenteredString(this.font, this.title, cx, top, 0xFFFFFFFF);
        graphics.drawCenteredString(this.font, "Positive integer [Hz]", cx, top + 75, 0xFFAAAAAA);
        if (!validationMessage.getString().isEmpty()) {
            graphics.drawCenteredString(this.font, validationMessage, cx, top + 88, 0xFFFF5555);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
