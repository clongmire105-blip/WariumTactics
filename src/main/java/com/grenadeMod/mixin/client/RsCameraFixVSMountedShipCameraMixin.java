package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Fix for Valkyrien Skies 2.4.x: when the LOCAL PLAYER is mounted to a ship, VS applies a special
 * "mounted ship camera" path every frame, even if the active camera entity is something else.
 *
 * Symptom in RS Camera mode:
 * - If the player is seated on a VS ship, the POV stays stuck at the seat and faces the wrong way,
 *   because VS uses the player's mount position (in ship space) instead of the remote camera entity.
 *
 * Root cause (VS change between 2.3.x -> 2.4.x):
 * - VS moved the mounted-ship detection in its GameRenderer wrap-operation from
 *   Minecraft#getCameraEntity() to Minecraft#player.
 *
 * What we do here:
 * - Redirect the getShipMountedToData(...) call inside VS's GameRenderer wrapper so it uses the
 *   CURRENT camera entity when RS Camera viewing is active.
 * - This restores the 2.3.x behavior and makes remote POV work while the player remains seated.
 *
 * This targets the VS mixin directly so the redirect is applied while its wrapper is
 * being merged into GameRenderer. Targeting the already-transformed GameRenderer is
 * too late and silently misses the synthetic wrapper method on VS 2.4.x.
 */
@Pseudo
@Mixin(targets = "org.valkyrienskies.mod.mixin.client.renderer.MixinGameRenderer", remap = false, priority = 50)
public abstract class RsCameraFixVSMountedShipCameraMixin {

    @Redirect(
        method = "setupCameraWithMountedShip(Lnet/minecraft/client/renderer/LevelRenderer;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/phys/Vec3;Lorg/joml/Matrix4f;Lcom/llamalad7/mixinextras/injector/wrapoperation/Operation;FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At(
            value = "INVOKE",
            target = "Lorg/valkyrienskies/mod/common/VSGameUtilsKt;getShipMountedToData(Lnet/minecraft/world/entity/Entity;Ljava/lang/Float;)Lorg/valkyrienskies/mod/common/entity/ShipMountedToData;",
            remap = false
        ),
        require = 0
    )
    private org.valkyrienskies.mod.common.entity.ShipMountedToData rs$useCameraEntityForMountedShipData(Entity entity, Float partialTick) {
        // Default VS behavior (2.4.x): entity == Minecraft#player.
        // While RS camera viewing, we want the mount-data to be computed from the camera entity instead.
        if (RsCameraClientState.isViewing()) {
            Minecraft mc = Minecraft.getInstance();
            Entity cam = (mc == null) ? null : mc.getCameraEntity();

            // If we're viewing through a different camera entity, use it.
            if (cam != null && cam != entity) {
                return org.valkyrienskies.mod.common.VSGameUtilsKt.getShipMountedToData(cam, partialTick);
            }

            // If we can't resolve the camera entity, disable the mounted-ship camera path.
            return null;
        }

        return org.valkyrienskies.mod.common.VSGameUtilsKt.getShipMountedToData(entity, partialTick);
    }
}
