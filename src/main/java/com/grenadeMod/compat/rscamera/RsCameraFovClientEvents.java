package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Applies RS camera zoom by reducing FOV while viewing. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraFovClientEvents {

    private static final float TV_MISSILE_FOV_MULT = 0.82f; // slight push-in while flying TV ordinance

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;

        if (TvMissileClientState.isViewing()) {
            event.setFOV(event.getFOV() * TV_MISSILE_FOV_MULT);
            return;
        }

        if (RsCameraClientState.isViewing() && RsCameraClientState.canUseZoom() && RsCameraClientState.isZoomed()) {
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            double zoom = RsCameraHudClient.zoomFramelineMagnification(sw, sh);
            event.setFOV(event.getFOV() / Math.max(1.0D, zoom));
        }
    }
}
