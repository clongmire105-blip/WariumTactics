package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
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

    @Unique
    private static ResourceLocation rs$lastAppliedEffect;

    @Shadow
    public abstract void loadEffect(ResourceLocation shader);

    @Inject(method = "checkEntityPostEffect(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rs$applyPostFxWhenViewing(Entity entity, CallbackInfo ci) {
        if (!RsCameraClientState.isViewing()) {
            rs$lastAppliedEffect = null;
            return;
        }

        ResourceLocation desired = RsCameraClientState.isNightVisionEnabled() ? GREEN_TV : SCAN_PINCUSHION;

        // Keep the current post effect alive without letting vanilla clear/reload it every frame.
        ci.cancel();

        if (desired.equals(rs$lastAppliedEffect)) {
            return;
        }

        try {
            this.loadEffect(desired);
            rs$lastAppliedEffect = desired;
        } catch (Throwable t) {
            grenadeMod.LOGGER.warn("Failed to apply RS camera post shader {}", desired, t);
        }
    }
}
