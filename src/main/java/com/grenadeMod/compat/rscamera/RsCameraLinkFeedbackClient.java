package com.grenadeMod.compat.rscamera;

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

/**
 * Client-side, short-lived overlay message used for RS camera linking.
 * We don't rely solely on actionbar because other mods/vehicle systems can overwrite it every frame.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraLinkFeedbackClient {

    private static Component message = null;
    private static int ticksLeft = 0;

    public static void show(Component msg, int ticks) {
        message = msg;
        ticksLeft = Math.max(1, ticks);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (ticksLeft > 0) ticksLeft--;
        if (ticksLeft <= 0) message = null;
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (message == null || ticksLeft <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.font == null) return;

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // Mimic vanilla actionbar placement (above hotbar).
        int x = sw / 2;
        int y = sh - 68;

        // Gold-ish color; message component may also contain style.
        int color = 0xFFFFAA00;

        // Draw centered with shadow.
        gg.drawCenteredString(font, message, x, y, color);
    }
}
