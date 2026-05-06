package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.client.ValkyrienSkiesClientHelper;
import com.grenadeMod.mixin.client.accessor.CameraAccessor;
import com.grenadeMod.mixin.client.accessor.CameraInvoker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraftforge.fml.ModList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional hard override to force render POV to the RS remote camera while viewing.
 *
 * IMPORTANT (VS ship-mounted viewer):
 * When the LOCAL VIEWER is mounted on a Valkyrien Skies ship, VS uses Camera#setupWithShipMounted
 * to build a ship-rolled camera quaternion. If we call Camera#setRotation here, we overwrite that
 * quaternion with vanilla (no-roll) rotation, which causes exactly the "weird angle" / asymmetric
 * yaw limits the user reported on rolled ships.
 *
 * Therefore: when the viewer is ship-mounted, this mixin does NOTHING and we rely on:
 * - Minecraft#setCameraEntity(remote)
 * - our RsCameraForceVSShipMountedPositionMixin (position override)
 * - VS's own setupWithShipMounted rotation.
 */
@Mixin(GameRenderer.class)
public abstract class RsCameraForceRenderCameraMixin {

    @Shadow private Camera mainCamera;

    @Inject(
        method = "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/world/phys/Vec3;)V",
            shift = At.Shift.BEFORE
        ),
        require = 0
    )
    private void rs$forceCameraBeforeRender(float partialTick, long nanos, PoseStack poseStack, CallbackInfo ci) {
        if (!RsCameraClientState.isViewing()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;

        // If the local viewer is ship-mounted, DO NOT overwrite VS's rolled camera quaternion.
        try {
            if (net.minecraftforge.fml.ModList.get().isLoaded("valkyrienskies")) {
                if (mc.player != null && com.grenadeMod.compat.ValkyrienSkiesHelper.getShipMountedToData(mc.player, null) != null) {
                    return;
                }
            }
        } catch (Throwable ignored) {}

        int id = RsCameraClientState.getCameraEntityId();
        if (id < 0) return;

        Entity remote = mc.level.getEntity(id);
        if (remote == null) return;

        Vec3 eyeSY = remote.getEyePosition(partialTick);
        Vec3 eye = eyeSY;
        try {
            if (ModList.get().isLoaded("valkyrienskies")) {
                eye = ValkyrienSkiesClientHelper.toWorldRenderCoordinates(mc.level, eyeSY);
            }
        } catch (Throwable ignored) {}

        CameraAccessor ca = (CameraAccessor) (Object) this.mainCamera;
        ca.rs$setEntity(remote);
        ca.rs$setPosition(eye);
        ca.rs$setYRot(remote.getYRot());
        ca.rs$setXRot(remote.getXRot());

        // Camera#setRotation is protected; invoke via Mixin @Invoker.
        ((CameraInvoker) (Object) this.mainCamera).rs$invokeSetRotation(remote.getYRot(), remote.getXRot());
    }
}
