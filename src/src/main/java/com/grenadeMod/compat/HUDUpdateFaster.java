package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class HUDUpdateFaster {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Player player = mc.player;
        if (player == null) return;

        // Only run when it matters (examples — adjust to your mod’s conditions):
        // - player is seated in the linked seat
        // - flight_hud_block is active / HUD is enabled
        // - player is holding the relevant weapon / using the aiming system
        //
        // CALL your “recompute aiming/hud” entry point here.
        //
        // Example patterns (you will replace with your actual call):
        // WariumHooks.updateFlightHudClient(mc.level, player);
        // WariumHooks.updateAimingSolutionClient(mc.level, player);

        // If you don’t have a direct entry point, the best approach is:
        // - store computed values in player persistent data/capability every tick
        // - have your HUD overlay read and draw them
    }
}
