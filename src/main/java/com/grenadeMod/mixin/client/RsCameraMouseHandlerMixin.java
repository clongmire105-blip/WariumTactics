package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tallyho-style input: redirect MouseHandler look deltas into the RS camera while viewing.
 *
 * This is the correct Forge 1.20.1 / Mojmap approach when refmaps are configured via the mixin gradle plugin.
 */
@Mixin(MouseHandler.class)
public class RsCameraMouseHandlerMixin {

    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rsCameraTurnPlayer(CallbackInfo ci) {
        if (!RsCameraClientState.isViewing() && !TvMissileClientState.isViewing()) return;

        // Consume accumulated mouse deltas so vanilla does not rotate the real player.
        final double dx = this.accumulatedDX; // horizontal
        final double dy = this.accumulatedDY; // vertical
        this.accumulatedDX = 0.0D;
        this.accumulatedDY = 0.0D;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            ci.cancel();
            return;
        }

        // Match vanilla sensitivity curve (MouseHandler#turnPlayer -> Player#turn scaling).
        final double sens = mc.options.sensitivity().get();
        final double f = sens * 0.6D + 0.2D;
        final double mult = f * f * f * 8.0D;

        double yawDeltaDeg = dx * mult * 0.15D;

        // Camera pitch convention (requested): mouse UP => +pitch, mouse DOWN => -pitch.
        // Mouse dy is typically negative when moving up, so we invert here.
        double pitchDeltaDeg = (-dy) * mult * 0.15D;

        // Zoom: tighter turn rate for the fixed RS camera only. TV missile mode always uses direct missile view authority.
        if (RsCameraClientState.isViewing() && RsCameraClientState.isZoomed()) {
            yawDeltaDeg *= (1.0D / 3.0D);
            pitchDeltaDeg *= (1.0D / 3.0D);
        }
        if (mc.options.invertYMouse().get()) pitchDeltaDeg = -pitchDeltaDeg;

        if (TvMissileClientState.isViewing()) {
            TvMissileClientState.applyMouseDelta((float) yawDeltaDeg, (float) pitchDeltaDeg);
        } else {
            RsCameraClientState.applyMouseDelta((float) yawDeltaDeg, (float) pitchDeltaDeg);
        }

        // Prevent vanilla from applying dx/dy to the player.
        ci.cancel();
    }
}
