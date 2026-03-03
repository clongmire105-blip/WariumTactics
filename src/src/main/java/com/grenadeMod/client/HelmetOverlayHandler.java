package com.grenadeMod.client;

import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class HelmetOverlayHandler {
    private static final ResourceLocation VISOR_OVERLAY = ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "textures/misc/heavy_helmet_visor.png");

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Render before the crosshair or hotbar to stay behind most HUD elements.
        // Forge allows checking the overlay ID. "hotbar" is a common one to render before.
        if (event.getOverlay() == null || !event.getOverlay().id().getPath().equals("hotbar")) return;

        ItemStack helmet = mc.player.getItemBySlot(EquipmentSlot.HEAD);
        if (!helmet.isEmpty() && helmet.getItem() == ModItems.HEAVY_COMBAT_HELMET.get()) {
            int width = event.getWindow().getGuiScaledWidth();
            int height = event.getWindow().getGuiScaledHeight();

            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

            // Calculate dimensions to maintain aspect ratio and prevent stretching.
            // We want to cover the entire screen, but potentially clip the texture instead of stretching it.
            // Or if it's a fixed size visor, center it.
            // Common visor textures are designed for a specific aspect ratio (often 16:9).
            
            float screenAspect = (float) width / (float) height;
            float textureAspect = 16.0F / 9.0F; // Assume 16:9 if unknown, or adjust to match typical textures.

            int drawWidth = width;
            int drawHeight = height;
            int xOffset = 0;
            int yOffset = 0;

            if (screenAspect > textureAspect) {
                // Screen is wider than texture - scale by width
                drawHeight = (int) (width / textureAspect);
                yOffset = (height - drawHeight) / 2;
            } else {
                // Screen is taller than texture - scale by height
                drawWidth = (int) (height * textureAspect);
                xOffset = (width - drawWidth) / 2;
            }

            event.getGuiGraphics().blit(VISOR_OVERLAY, xOffset, yOffset, 0, 0, drawWidth, drawHeight, drawWidth, drawHeight);
            
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        }
    }
}
