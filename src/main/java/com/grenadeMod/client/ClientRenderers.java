package com.grenadeMod.client;

import com.grenadeMod.ModEntities;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientRenderers {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.CAMERA_ENTITY.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.CAMERA_SEAT_ENTITY.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.TV_MISSILE_ENTITY.get(), ThrownItemRenderer::new);
    }
}
