package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.grenadeMod.compat.laserdesignator.SoflamHudClient;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Manual full-screen "TV/CRT" pass.
 *
 * Why this exists:
 * - Vanilla PostChain effects (GameRenderer#loadEffect) are frequently overridden/disabled by shader mods.
 * - This implementation performs an explicit full-screen pass using core shaders.
 *
 * IMPORTANT:
 * We run this during the GUI overlay phase (Pre for CROSSHAIR) so it executes LATE in the frame
 * and is less likely to be overwritten by alternate render pipelines.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class RsCameraTvFxPass {

    // Offscreen buffer used to avoid sampling from the same texture we're writing to.
    private static RenderTarget swap;

    // Keep an explicit full-screen TV pass active for RS cameras; vanilla post effects can be
    // skipped or replaced by alternate render pipelines, which makes the remote sight look shaderless.
    private static final boolean ENABLE_MANUAL_FX_FALLBACK = true;

    // If true, print a big on-screen debug label while viewing so you can confirm the code is running.
    private static final boolean DEBUG_LABEL = false;

    private RsCameraTvFxPass() {}

    /**
     * Apply the effect right before the crosshair overlay would render.
     * In RS camera view we cancel vanilla crosshair anyway, and draw our own HUD after.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onOverlayPre(RenderGuiOverlayEvent.Pre event) {
        if (!isFxActive()) return;

        // SOFLAM starts its HUD at the hotbar stage, so apply its pass there. Remote cameras and
        // TV ordnance retain the earlier crosshair stage that already works for those views.
        try {
            if (event.getOverlay() == null) return;
            ResourceLocation renderStage = SoflamHudClient.isScoping()
                    ? VanillaGuiOverlay.HOTBAR.id()
                    : VanillaGuiOverlay.CROSSHAIR.id();
            if (!event.getOverlay().id().equals(renderStage)) return;
        } catch (Throwable ignored) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;

        ShaderInstance tv = RsCameraTvShaders.RS_TV_SCREEN;
        ShaderInstance blit = RsCameraTvShaders.RS_BLIT;
        if (tv == null || blit == null) return; // shaders not ready

        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) return;

        ensureSwap(main.width, main.height);
        if (swap == null) return;

        // ---------- PASS 1: main -> swap (TV shader) ----------
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        swap.bindWrite(true);
        swap.clear(Minecraft.ON_OSX);

        RenderSystem.setShader(() -> tv);
        RenderSystem.setShaderTexture(0, main.getColorTextureId());

        // Drive uniforms (deliberately strong so you can't miss it).
        float timeSeconds = ((mc.level.getGameTime() % 24000L) + mc.getFrameTime()) / 20.0f;
        setUniform2f(tv, "InSize", (float) main.width, (float) main.height);
        setUniform1f(tv, "Time", timeSeconds);
        setUniform1f(tv, "distortion", 0.35f);
        setUniform1f(tv, "scanlineStrength", 1.0f);
        setUniform1f(tv, "noiseStrength", 0.65f);
        setUniform1f(tv, "chromaAberration", 0.012f);
        setUniform1f(tv, "vignetteStrength", 0.85f);

        drawFullscreenQuad();

        // ---------- PASS 2: swap -> main (simple blit) ----------
        main.bindWrite(true);

        RenderSystem.setShader(() -> blit);
        RenderSystem.setShaderTexture(0, swap.getColorTextureId());
        drawFullscreenQuad();

        // Restore state for downstream GUI rendering.
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    @SubscribeEvent
    public static void onOverlayPost(RenderGuiOverlayEvent.Post event) {
        if (!DEBUG_LABEL) return;
        if (!isFxActive()) return;

        // Draw over everything, but only on the crosshair overlay stage so we don't spam multiple times.
        try {
            if (event.getOverlay() == null) return;
            if (!event.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) return;
        } catch (Throwable ignored) {
            return;
        }

        String msg = (RsCameraTvShaders.RS_TV_SCREEN != null && RsCameraTvShaders.RS_BLIT != null)
                ? "RS TV FX ACTIVE"
                : "RS TV FX ACTIVE (SHADER NOT READY)";

        event.getGuiGraphics().drawString(
                Minecraft.getInstance().font,
                msg,
                6,
                6,
                0xFFFF4040,
                true
        );
    }

    private static boolean isFxActive() {
        if (!ENABLE_MANUAL_FX_FALLBACK) return false;
        try {
            if (RsCameraClientState.isViewing() || TvMissileClientState.isViewing() || SoflamHudClient.isScoping()) return true;
            Minecraft mc = Minecraft.getInstance();
            return mc != null && (mc.getCameraEntity() instanceof RsRemoteCameraEntity);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureSwap(int w, int h) {
        if (w <= 0 || h <= 0) return;
        if (swap == null || swap.width != w || swap.height != h) {
            swap = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        }
    }

    private static void setUniform1f(ShaderInstance shader, String name, float v) {
        try {
            var u = shader.getUniform(name);
            if (u != null) u.set(v);
        } catch (Throwable ignored) {}
    }

    private static void setUniform2f(ShaderInstance shader, String name, float a, float b) {
        try {
            var u = shader.getUniform(name);
            if (u != null) u.set(a, b);
        } catch (Throwable ignored) {}
    }

    /**
     * Full-screen quad in CLIP SPACE (-1..+1). No matrices required.
     */
    private static void drawFullscreenQuad() {
        BufferBuilder bb = Tesselator.getInstance().getBuilder();
        bb.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        bb.vertex(-1.0f,  1.0f, 0.0f).uv(0.0f, 1.0f).endVertex();
        bb.vertex( 1.0f,  1.0f, 0.0f).uv(1.0f, 1.0f).endVertex();
        bb.vertex( 1.0f, -1.0f, 0.0f).uv(1.0f, 0.0f).endVertex();
        bb.vertex(-1.0f, -1.0f, 0.0f).uv(0.0f, 0.0f).endVertex();
        BufferUploader.drawWithShader(bb.end());
    }
}
