package com.grenadeMod.compat.camera;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-only: hide the local player's model and hands while viewing a remote camera.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RemoteSightRenderHider {

    private static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null
                && RemoteSightClientState.active
                && mc.getCameraEntity() != null
                && mc.getCameraEntity() != mc.player;
    }

    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre e) {
        if (!active()) return;
        Player p = e.getEntity();
        if (p == Minecraft.getInstance().player) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent e) {
        if (active()) {
            e.setCanceled(true);
        }
    }
}
