package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * RS camera / Valkyrien Skies camera-frame fix.
 *
 * VS 2.4.x's GameRenderer mounted-camera wrapper asks for ship-mounted data from the
 * LOCAL PLAYER. That is correct for ordinary seated gameplay, but wrong while the player
 * is possessing an RS camera on a different ship: the camera yaw/pitch then get interpreted
 * in the player's ship frame instead of the RS camera ship frame.
 *
 * While RS camera viewing is active, make local-player mounted-data queries resolve through
 * the active remote camera entity instead. This makes VS call Camera#setupWithShipMounted
 * with the camera ship and camera mount position, so the RS camera's block-facing yaw basis
 * is transformed by the camera's ship, not by the player's ship.
 *
 * This is client-only, uses direct VS references, and uses no reflection.
 */
@Mixin(value = org.valkyrienskies.mod.common.VSGameUtilsKt.class, remap = false)
public abstract class RsCameraVSGameUtilsMountedShipDataMixin {

    @Inject(
        method = "getShipMountedToData(Lnet/minecraft/world/entity/Entity;Ljava/lang/Float;)Lorg/valkyrienskies/mod/common/entity/ShipMountedToData;",
        at = @At("HEAD"),
        cancellable = true,
        require = 0
    )
    private static void wariumtactics$rsCameraUseRemoteCameraMountedData(
        Entity entity,
        Float partialTick,
        CallbackInfoReturnable<org.valkyrienskies.mod.common.entity.ShipMountedToData> cir
    ) {
        boolean rsViewing = RsCameraClientState.isViewing();
        boolean tvViewing = TvMissileClientState.isViewing();
        if (!rsViewing && !tvViewing) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;

        // Only replace queries for the local player. Queries for the remote camera entity
        // itself must be allowed to fall through to VS normally.
        if (entity != mc.player) return;

        Entity remoteCamera;
        if (tvViewing) {
            // TV ordnance can use a local pose proxy that is not in the level entity
            // list. Use the active camera entity rather than resolving by id. If this
            // proxy has no VS mounted data, returning null intentionally disables the
            // local-player mounted camera path.
            remoteCamera = mc.getCameraEntity();
        } else {
            int cameraId = RsCameraClientState.getCameraEntityId();
            if (cameraId < 0) return;
            remoteCamera = mc.level.getEntity(cameraId);
        }
        if (remoteCamera == null || remoteCamera == mc.player) return;

        // This second call re-enters this injected method, but entity != mc.player,
        // so it falls through to VS's real implementation and returns the camera seat's
        // ShipMountedToData when the remote camera is on a ship, or null when it is not.
        cir.setReturnValue(org.valkyrienskies.mod.common.VSGameUtilsKt.getShipMountedToData(remoteCamera, partialTick));
    }
}
