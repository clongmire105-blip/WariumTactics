package com.grenadeMod.client;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.ModEntities;
import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.MineClusterBombContent;
import com.grenadeMod.compat.MineClusterWarheadContent;
import com.grenadeMod.compat.RadarSlugFilterClient;
import com.grenadeMod.compat.RadarSlugFilterFeature;
import com.grenadeMod.compat.RedstoneTimerBlock;
import com.grenadeMod.compat.RedstoneTimerScreen;
import com.grenadeMod.compat.rscamera.RsCameraUpgradeMenu;
import com.grenadeMod.compat.rscamera.RsCameraUpgradeScreen;
import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.compat.tvmissile.TvOrdinanceContent;

import com.grenadeMod.client.model.CigModel;
import com.grenadeMod.client.model.HeavyCombatHelmetModel;
import com.grenadeMod.client.model.Hydra70RocketModel;
import com.grenadeMod.client.model.SoflamModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {

    private ClientModEvents() {}

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.FLASHBANG_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.FLASHBANG_SHELL_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.GAS_GRENADE_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.INCENDIARY_GRENADE_SHELL_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.GAS_GRENADE_SHELL_ENTITY.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.TV_ORDINANCE_MISSILE.get(), com.grenadeMod.client.render.TvOrdinanceMissileRenderer::new);
        event.registerEntityRenderer(ModEntities.TV_ORDINANCE_BOMB.get(), com.grenadeMod.client.render.TvOrdinanceBombRenderer::new);
        event.registerEntityRenderer(ModEntities.TV_MISSILE_CAMERA.get(), com.grenadeMod.client.render.InvisibleTvMissileCameraRenderer::new);
        event.registerEntityRenderer(ModEntities.ILLUMINATION_FLARE_PROJECTILE.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.ILLUMINATION_MORTAR_SHELL_PROJECTILE.get(), ThrownItemRenderer::new);
        event.registerEntityRenderer(ModEntities.ILLUMINATION_ARTILLERY_SHELL_PROJECTILE.get(), ThrownItemRenderer::new);
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            LivingEntityRenderer<Player, PlayerModel<Player>> renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new CigRenderLayer(renderer, new CigModel<>(event.getContext().bakeLayer(CigModel.LAYER_LOCATION))));
            }
        }
    }

    @SubscribeEvent
    public static void onRegisterLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HeavyCombatHelmetModel.LAYER_LOCATION, HeavyCombatHelmetModel::createBodyLayer);
        event.registerLayerDefinition(CigModel.LAYER_LOCATION, CigModel::createBodyLayer);
        event.registerLayerDefinition(Hydra70RocketModel.LAYER_LOCATION, Hydra70RocketModel::createBodyLayer);
        event.registerLayerDefinition(SoflamModel.LAYER_LOCATION, SoflamModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemBlockRenderTypes.setRenderLayer(StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(TvOrdinanceContent.TV_ORDINANCE_NOSE_WARHEAD_BLOCK.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(MineClusterBombContent.CLUSTER_OF_MINES_BLOCK.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(RedstoneTimerBlock.REDSTONE_TIMER.get(), RenderType.cutout());
            ItemBlockRenderTypes.setRenderLayer(ModBlocks.AIR_RAID_SIREN.get(), RenderType.cutout());

            MenuScreens.register(
                    RedstoneTimerBlock.REDSTONE_TIMER_MENU.get(),
                    RedstoneTimerScreen::new
            );

            // IMPORTANT: your radar GUI class name is Screen (as in your current code), not RadarScreen
            MenuScreens.register(
                    RadarSlugFilterFeature.RADAR_MENU.get(),
                    RadarSlugFilterClient.Screen::new
            );

            MenuScreens.register(
                    com.grenadeMod.compat.RadarTransponderFeature.TRANSPONDER_MENU.get(),
                    com.grenadeMod.compat.RadarTransponderClient.Screen::new
            );

            MenuScreens.register(
                    com.grenadeMod.compat.turret.TurretGravityFeature.GRAVITY_MENU.get(),
                    com.grenadeMod.compat.turret.TurretGravityClient.Screen::new
            );

            MenuScreens.register(
                    RsCameraUpgradeMenu.RS_CAMERA_UPGRADE_MENU.get(),
                    RsCameraUpgradeScreen::new
            );
        });
    }
}
