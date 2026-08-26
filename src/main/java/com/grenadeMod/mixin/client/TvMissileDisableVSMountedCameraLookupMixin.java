package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps TV ordnance possession in a world-space camera frame.
 *
 * VS 2.4.x asks for the local player's mounted ship while preparing every rendered frame.
 * That is correct for an ordinary seated view, but TV camera yaw/pitch already describe the
 * ordnance boresight in world space. Applying the seat ship transform again leaves the view
 * at a fixed sideways angle for the entire flight.
 */
@Mixin(value = org.valkyrienskies.mod.common.VSGameUtilsKt.class, remap = false)
public abstract class TvMissileDisableVSMountedCameraLookupMixin {

    @Inject(
            method = "getShipMountedToData(Lnet/minecraft/world/entity/Entity;Ljava/lang/Float;)Lorg/valkyrienskies/mod/common/entity/ShipMountedToData;",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void wariumtactics$disableMountedFrameForTvView(
            Entity entity,
            Float partialTick,
            CallbackInfoReturnable<org.valkyrienskies.mod.common.entity.ShipMountedToData> cir
    ) {
        if (!TvMissileClientState.isViewing()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc != null && entity == mc.player) {
            cir.setReturnValue(null);
        }
    }
}
