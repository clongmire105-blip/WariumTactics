package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Prevents Valkyrien Skies' seated-ship render transform from rotating a TV camera.
 *
 * The TV camera proxy is already posed in world space from the ordnance boresight. VS wraps
 * prepareCullFrustum when the local player is seated and multiplies the render pose by the
 * chair ship's inverse rotation. That leaves the camera at the missile but looking sideways.
 *
 * This wrapper is deliberately applied before VS, making it the outer operation after wrappers
 * are chained. During TV view it calls LevelRenderer directly, bypassing the inner mounted-ship
 * wrapper. Every non-TV frame delegates through the operation chain unchanged.
 */
@Mixin(value = GameRenderer.class, priority = 2000)
public abstract class TvMissileBypassVSMountedRenderMixin {

    @WrapOperation(
        method = "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;prepareCullFrustum(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;Lorg/joml/Matrix4f;)V"
        ),
        require = 0
    )
    private void wariumtactics$bypassMountedShipRenderForTv(
        LevelRenderer levelRenderer,
        PoseStack poseStack,
        Vec3 cameraPosition,
        Matrix4f projectionMatrix,
        Operation<Void> original
    ) {
        if (TvMissileClientState.isViewing()) {
            levelRenderer.prepareCullFrustum(poseStack, cameraPosition, projectionMatrix);
            return;
        }

        original.call(levelRenderer, poseStack, cameraPosition, projectionMatrix);
    }
}
