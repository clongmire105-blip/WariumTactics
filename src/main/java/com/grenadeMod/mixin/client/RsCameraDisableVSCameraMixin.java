package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Disables Valkyrien Skies' ship-mounted camera adjustments while RS camera viewing is active.
 *
 * Why:
 * - VS injects into net.minecraft.client.Camera#tick and, when the LOCAL PLAYER is mounted/dragged by a ship,
 *   it adjusts the render camera based on that mount state. This can override camera possession and keep the POV
 *   stuck at the seat even if the camera entity is swapped to a remote camera entity.
 *
 * Implementation detail:
 * - The calls we redirect are added by VS's own Camera mixin. To ensure those calls exist when we scan the target
 *   method, we apply this mixin with a LOWER priority so it runs AFTER VS has injected its logic.
 * - We also set require=0 on redirects to avoid hard-crashing if VS changes its internals (better to no-op than crash).
 *
 * No reflection: references VS classes directly (VS is a compile-time dependency).
 */
@Mixin(value = Camera.class, priority = 50)
public abstract class RsCameraDisableVSCameraMixin {

    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lorg/valkyrienskies/mod/common/util/EntityDraggingInformation;isEntityBeingDraggedByAShip()Z",
            remap = false
        ),
        require = 0
    )
    private boolean rs$disableDraggedCamera(org.valkyrienskies.mod.common.util.EntityDraggingInformation info) {
        if (RsCameraClientState.isViewing() || TvMissileClientState.isViewing()) {
            return false;
        }
        return info.isEntityBeingDraggedByAShip();
    }

    @Redirect(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lorg/valkyrienskies/mod/common/VSGameUtilsKt;getShipMountedToData(Lnet/minecraft/world/entity/Entity;Ljava/lang/Float;)Lorg/valkyrienskies/mod/common/entity/ShipMountedToData;",
            remap = false
        ),
        require = 0
    )
    private org.valkyrienskies.mod.common.entity.ShipMountedToData rs$disableMountedShipData(net.minecraft.world.entity.Entity entity, java.lang.Float partialTick) {
        if (RsCameraClientState.isViewing() || TvMissileClientState.isViewing()) {
            return null;
        }
        return org.valkyrienskies.mod.common.VSGameUtilsKt.getShipMountedToData(entity, partialTick);
    }
}
