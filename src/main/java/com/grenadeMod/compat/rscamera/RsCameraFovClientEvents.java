package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Applies RS camera zoom (3x) by reducing FOV while viewing. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraFovClientEvents {

    private static final float ZOOM_MULT = 1.0f / 3.0f; // 3x zoom

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;

        if (RsCameraClientState.isViewing() && RsCameraClientState.canUseZoom() && RsCameraClientState.isZoomed()) {
            event.setFOV(event.getFOV() * ZOOM_MULT);
        }
    }
}
