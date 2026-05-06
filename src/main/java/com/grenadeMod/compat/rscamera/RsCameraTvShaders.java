package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client-side shader registration for the RS camera "TV" full-screen pass.
 *
 * We intentionally implement this as CORE shaders (shaders/core) and apply them manually (not PostChain),
 * because some shader/render pipelines override vanilla post-effects.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RsCameraTvShaders {

    private static final Logger LOGGER = LogManager.getLogger("wariumtactics-rs-tv");

    public static ShaderInstance RS_TV_SCREEN;
    public static ShaderInstance RS_BLIT;

    private RsCameraTvShaders() {}

    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        // NOTE: Even if shader files are missing or a renderer blocks them, we must NOT crash the game.
        // If registration fails, we log and the FX pass will simply no-op.
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(), new ResourceLocation(grenadeMod.MODID, "rs_camera_tv_screen"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    shader -> RS_TV_SCREEN = shader
            );
        } catch (Throwable t) {
            LOGGER.error("Failed to register RS camera TV shader (rs_camera_tv_screen)", t);
        }

        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(), new ResourceLocation(grenadeMod.MODID, "rs_camera_blit"),
                            com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX),
                    shader -> RS_BLIT = shader
            );
        } catch (Throwable t) {
            LOGGER.error("Failed to register RS camera blit shader (rs_camera_blit)", t);
        }
    }
}
