package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "wariumtactics", value = Dist.CLIENT)
public class Ks23HudClientEvents {

    // Corners-only shotgun reticle. Drawn as 4 L-shaped corners.
    @SubscribeEvent
    public static void onRenderCrosshair(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Only in first person
        if (!mc.options.getCameraType().isFirstPerson()) return;

        // Only when holding KS-23
        if (!(mc.player.getMainHandItem().getItem() instanceof Ks23AnimatedItem)) return;

        // Only replace the vanilla crosshair overlay
        if (!event.getOverlay().id().equals(new ResourceLocation("minecraft", "crosshair"))) return;

        event.setCanceled(true);

        GuiGraphics gg = event.getGuiGraphics();
        int w = gg.guiWidth();
        int h = gg.guiHeight();

        int cx = w / 2;
        int cy = h / 2;

        // Corner square size and thickness tuned to match Warium shotgun reticle.
        int half = 7;      // half-size of square
        int corner = 3;    // length of the little corner legs
        int t = 1;         // thickness

        int left = cx - half;
        int right = cx + half;
        int top = cy - half;
        int bottom = cy + half;

        int color = 0xFFFFFFFF; // white

        // Top-left corner
        gg.fill(left, top, left + corner, top + t, color);
        gg.fill(left, top, left + t, top + corner, color);

        // Top-right corner
        gg.fill(right - corner, top, right, top + t, color);
        gg.fill(right - t, top, right, top + corner, color);

        // Bottom-left corner
        gg.fill(left, bottom - t, left + corner, bottom, color);
        gg.fill(left, bottom - corner, left + t, bottom, color);

        // Bottom-right corner
        gg.fill(right - corner, bottom - t, right, bottom, color);
        gg.fill(right - t, bottom - corner, right, bottom, color);
    }
}
