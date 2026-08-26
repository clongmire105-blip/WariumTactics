package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class C4ActiveCountClient {
    private static final int DISPLAY_TICKS = 60;
    private static int ticksVisible;

    private C4ActiveCountClient() {
    }

    public static void show() {
        ticksVisible = DISPLAY_TICKS;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (ticksVisible > 0) ticksVisible--;
        if (Minecraft.getInstance().player == null) {
            C4ArmingState.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.font == null) return;

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = minecraft.font;
        int x = minecraft.getWindow().getGuiScaledWidth() / 2;
        int counterY = minecraft.getWindow().getGuiScaledHeight() - 68;
        if (C4ArmingState.isArming()) {
            String arming = "Arming" + ".".repeat(C4ArmingState.getDots());
            graphics.drawCenteredString(font, Component.literal(arming), x, counterY - 11, 0xFF55FF55);
        }
        if (ticksVisible > 0) {
            graphics.drawCenteredString(font,
                    Component.literal(C4ActiveCountState.getActiveCount() + "/4 C4 active"),
                    x, counterY, 0xFFE0E0E0);
        }
    }
}
