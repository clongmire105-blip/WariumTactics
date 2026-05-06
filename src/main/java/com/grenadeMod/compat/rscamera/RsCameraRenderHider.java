package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Extra safety: hide hands (and local player model) while in RS camera view.
 *
 * We already cancel ItemInHandRenderer via mixin, but some render pipelines/shader mods can bypass that path.
 * Canceling RenderHandEvent makes the "hands visible in camera view" bug much harder to regress.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RsCameraRenderHider {

    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && RsCameraClientState.isViewing();
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (active()) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre e) {
        if (!active()) return;
        Player p = e.getEntity();
        // If the user switches to third-person while viewing, hide the local player model to avoid weirdness.
        if (p == Minecraft.getInstance().player) {
            e.setCanceled(true);
        }
    }
}
