package com.grenadeMod.client;

import com.grenadeMod.ModEntities;
import com.grenadeMod.client.particle.HydraWpSmokeScreenParticle;
import com.grenadeMod.client.render.HydraRocketProjectileRenderer;
import com.grenadeMod.client.render.HydraWhitePhosphorusRocketProjectileRenderer;
import com.grenadeMod.client.render.MineClusterRocketRenderer;
import com.grenadeMod.client.render.MineClusterBombRenderer;
import com.grenadeMod.client.render.MineClusterBombletRenderer;
import com.grenadeMod.client.render.StrikeOrdinanceRenderer;
import com.grenadeMod.compat.HydraRocketContent;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientRenderers {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(ModEntities.RS_REMOTE_CAMERA_ENTITY.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.RS_CAMERA_SEAT_ENTITY.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.LASER_DESIGNATOR_GLARE.get(), NoopRenderer::new);
        e.registerEntityRenderer(HydraRocketContent.HYDRA_ROCKET_PROJECTILE.get(), HydraRocketProjectileRenderer::new);
        e.registerEntityRenderer(HydraRocketContent.HYDRA_WP_ROCKET_PROJECTILE.get(), HydraWhitePhosphorusRocketProjectileRenderer::new);
        e.registerEntityRenderer(HydraRocketContent.HYDRA_WP_CLOUD.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModEntities.MINE_CLUSTER_ROCKET.get(), MineClusterRocketRenderer::new);
        e.registerEntityRenderer(ModEntities.MINE_CLUSTER_BOMB.get(), MineClusterBombRenderer::new);
        e.registerEntityRenderer(ModEntities.MINE_CLUSTER_BOMBLET.get(), MineClusterBombletRenderer::new);
        e.registerEntityRenderer(ModEntities.STRIKE_ORDINANCE_MISSILE.get(), StrikeOrdinanceRenderer::new);
    }

    @SubscribeEvent
    public static void registerParticleProviders(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(HydraRocketContent.HYDRA_WP_SMOKE_SCREEN.get(), HydraWpSmokeScreenParticle.Provider::new);
        e.registerSpriteSet(HydraRocketContent.HYDRA_WP_SMOKE_SCREEN_SMALL.get(), HydraWpSmokeScreenParticle.SmallProvider::new);
    }
}
