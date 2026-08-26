package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.grenadeMod.compat.laserdesignator.SoflamHudClient;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps the RS camera post-process active without reloading the shader chain every frame.
 *
 * The old implementation called GameRenderer#loadEffect(...) on every invocation of
 * checkEntityPostEffect(...). That can be very expensive, especially when the player enters
 * camera view, because the post chain may be recreated every frame.
 *
 * New behavior:
 * - While RS camera viewing is active, we cancel vanilla's post-effect check so it cannot clear
 *   our effect out from under us.
 * - We only call loadEffect(...) when the desired effect actually changes (enter view / toggle NV).
 * - When camera view ends, we stop canceling so vanilla can resume normal effect handling.
 */
@Mixin(GameRenderer.class)
public abstract class RsCameraPostEffectMixin {

    /** Vanilla scan+pincushion (cheap). */
    private static final ResourceLocation SCAN_PINCUSHION = new ResourceLocation("minecraft", "shaders/post/scan_pincushion.json");

    /** Custom combined chain: scan_pincushion + creeper green/pixelation (night vision mode). */
    private static final ResourceLocation GREEN_TV = new ResourceLocation("wariumtactics", "shaders/post/rs_green_tv.json");

    /** TV missile chain: vanilla bits/8-bit effect stacked under scan_pincushion. */
    private static final ResourceLocation TV_MISSILE_BITS_PINCUSHION = new ResourceLocation("wariumtactics", "shaders/post/tv_missile_bits_pincushion.json");

    /** Procedural post-process TV static shown after TV ordnance impact. */
    private static final ResourceLocation TV_STATIC_PINCUSHION = new ResourceLocation("wariumtactics", "shaders/post/tv_static_pincushion.json");

    @Unique
    private static ResourceLocation rs$lastAppliedEffect;

    @Unique
    private static boolean rs$allowEffectShutdown;

    @Shadow
    public abstract void loadEffect(ResourceLocation shader);

    @Shadow
    public abstract void shutdownEffect();

    @Inject(method = "shutdownEffect()V", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rs$keepCameraPostFxAlive(CallbackInfo ci) {
        if (!rs$allowEffectShutdown && rs$isCameraPostFxActive()) {
            ci.cancel();
        }
    }

    @Inject(method = "checkEntityPostEffect(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rs$applyPostFxWhenViewing(Entity entity, CallbackInfo ci) {
        if (!rs$isCameraPostFxActive()) {
            if (rs$lastAppliedEffect != null) {
                try {
                    rs$allowEffectShutdown = true;
                    this.shutdownEffect();
                } catch (Throwable t) {
                    grenadeMod.LOGGER.warn("Failed to clear camera post shader {}", rs$lastAppliedEffect, t);
                } finally {
                    rs$allowEffectShutdown = false;
                }
            }
            rs$lastAppliedEffect = null;
            return;
        }

        boolean tvMissileStatic = TvMissileClientState.isDisconnectStaticActive();
        boolean tvMissileViewing = TvMissileClientState.isViewing();
        ResourceLocation desired = tvMissileStatic
                ? TV_STATIC_PINCUSHION
                : (tvMissileViewing
                        ? TV_MISSILE_BITS_PINCUSHION
                        : (RsCameraClientState.isNightVisionEnabled() ? GREEN_TV : SCAN_PINCUSHION));

        // Keep the current post effect alive without letting vanilla clear/reload it every frame.
        ci.cancel();

        if (desired.equals(rs$lastAppliedEffect)) {
            return;
        }

        try {
            rs$allowEffectShutdown = true;
            this.loadEffect(desired);
            rs$lastAppliedEffect = desired;
        } catch (Throwable t) {
            grenadeMod.LOGGER.warn("Failed to apply RS camera post shader {}", desired, t);
        } finally {
            rs$allowEffectShutdown = false;
        }
    }

    @Unique
    private static boolean rs$isCameraPostFxActive() {
        return RsCameraClientState.isViewing()
                || SoflamHudClient.isScoping()
                || TvMissileClientState.isViewing()
                || TvMissileClientState.isDisconnectStaticActive();
    }
}
