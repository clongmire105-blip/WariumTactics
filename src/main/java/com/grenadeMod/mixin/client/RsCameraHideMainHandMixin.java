package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.laserdesignator.SoflamHudClient;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hide the player's hands (main + offhand) while in RS camera view.
 * This prevents held items/arms from obstructing the remote camera HUD.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class RsCameraHideMainHandMixin {

    @Inject(
            // Mojmap 1.20.1 signature:
            // renderArmWithItem(AbstractClientPlayer, float, float, InteractionHand, float, ItemStack, float, PoseStack, MultiBufferSource, int)
            method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void rs$hideHands(AbstractClientPlayer player,
                              float partialTicks,
                              float pitch,
                              InteractionHand hand,
                              float swingProgress,
                              ItemStack stack,
                              float equippedProgress,
                              PoseStack poseStack,
                              MultiBufferSource buffer,
                              int packedLight,
                              CallbackInfo ci) {
        if (RsCameraClientState.isViewing() || TvMissileClientState.isViewing() || SoflamHudClient.isScoping()) {
            ci.cancel();
        }
    }
}
