package com.grenadeMod.client;

import com.grenadeMod.grenadeMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Key mappings must be registered on Forge's MOD event bus.
 * ClientKeyEvents stays on the regular Forge event bus for client ticks/input handling.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientKeyMappingEvents {
    private ClientKeyMappingEvents() {}

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(ClientKeyEvents.RELOAD_KEY);
        event.register(ClientKeyEvents.AIM_TOGGLE_KEY);
        event.register(ClientKeyEvents.RS_CAMERA_ZOOM_KEY);
        event.register(ClientKeyEvents.RS_CAMERA_NIGHT_VISION_KEY);
        event.register(ClientKeyEvents.RS_CAMERA_DESIGNATE_KEY);
        event.register(ClientKeyEvents.RS_CAMERA_DESIGNATE_CONFIRM_KEY);
        event.register(ClientKeyEvents.RS_CAMERA_DESIGNATE_MODE_KEY);
        event.register(ClientKeyEvents.RADAR_SCREEN_TOGGLE_KEY);
    }
}
