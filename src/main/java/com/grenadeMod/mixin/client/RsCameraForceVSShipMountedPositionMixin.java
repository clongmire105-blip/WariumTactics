package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.client.ValkyrienSkiesClientHelper;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HARD FIX for the "camera pins to seat" issue when the viewer is mounted on a VS ship.
 *
 * What's happening (VS 2.4.x):
 * - VS wraps GameRenderer and, when the LOCAL PLAYER is mounted, it calls
 *   IVSCamera#setupWithShipMounted(..., mountPosInShip=SEAT_POS).
 * - That method overwrites Camera.position to the SEAT mount position every frame.
 * - Even if we swap Minecraft#getCameraEntity() to our remote camera entity, the POV position
 *   still gets forced to the seat.
 *
 * Fix:
 * - Inject at the TAIL of IVSCamera#setupWithShipMounted (a method injected into Camera by VS).
 * - If RS camera viewing is active, overwrite Camera.position to the remote camera entity eye position.
 *
 * Result:
 * - Rotation stays whatever VS computed (which you've confirmed is correct now).
 * - Position becomes the remote camera's world eye position, not the seat.
 */
@Mixin(value = Camera.class, priority = 50)
public abstract class RsCameraForceVSShipMountedPositionMixin {

    @Shadow private Vec3 position;

    @Unique
    private static Entity rs$getRemoteCamEntity() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return null;
        int id = RsCameraClientState.getCameraEntityId();
        if (id < 0) return null;
        return mc.level.getEntity(id);
    }

    @Inject(
        method = "setupWithShipMounted(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZFLorg/valkyrienskies/core/api/ships/ClientShip;Lorg/joml/Vector3dc;)V",
        at = @At("TAIL"),
        remap = false,
        require = 0
    )
    private void rs$forceMountedShipPosition(
        BlockGetter level,
        Entity cameraEntity,
        boolean detached,
        boolean thirdPersonReverse,
        float partialTick,
        @Coerce Object mountedShip,
        @Coerce Object mountPosInShip,
        CallbackInfo ci
    ) {
        if (!RsCameraClientState.isViewing()) return;

        Entity remote = rs$getRemoteCamEntity();
        if (remote == null) return;

        // Override only POSITION. Leave rotation alone (VS has already applied ship transforms).
        Vec3 eyeSY = remote.getEyePosition(partialTick);
        Vec3 eyeW = eyeSY;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.level != null && ModList.get().isLoaded("valkyrienskies")) {
                eyeW = ValkyrienSkiesClientHelper.toWorldRenderCoordinates(mc.level, eyeSY);
            }
        } catch (Throwable ignored) {}
        this.position = eyeW;
}
}
