package com.grenadeMod.client;

import com.grenadeMod.IglaItem;
import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.ModNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class ClientKeyEvents {
    public static final KeyMapping RELOAD_KEY = new KeyMapping(
            "key.wariumtactics.reload",
            GLFW.GLFW_KEY_R,
            "key.categories.wariumtactics"
    );

    @Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(RELOAD_KEY);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            while (RELOAD_KEY.consumeClick()) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.player.getMainHandItem().getItem() instanceof IglaItem) {
                    ModNetworking.INSTANCE.sendToServer(new ModNetworking.IglaReloadPacket());
                }
            }
        }
    }
}
