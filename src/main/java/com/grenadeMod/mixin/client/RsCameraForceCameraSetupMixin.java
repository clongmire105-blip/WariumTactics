package com.grenadeMod.mixin.client;

import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.grenadeMod.compat.client.ValkyrienSkiesClientHelper;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forces the render Camera to use the RS remote camera entity while viewing.
 *
 * Why this exists:
 * - When the player is seated on a Valkyrien Skies ship, seat/VS camera code can set up the
 *   render camera based on the mounted player context even if we set Minecraft#setCameraEntity().
 * - TallyHo effectively pins the camera at the "camera setup" stage. We do the same here by
 *   overriding Camera fields at the end of Camera#setup.
 *
 * Scope:
 * - Only active while RsCameraClientState.isViewing() is true.
 */
@Mixin(Camera.class)
public abstract class RsCameraForceCameraSetupMixin {

    // Fields that Camera#setup writes.
    @Shadow private Entity entity;
    @Shadow private Vec3 position;
    @Shadow private float xRot;
    @Shadow private float yRot;

    // Updates internal direction vectors; exists on 1.20.1 Mojmap.
    @Shadow public abstract void setRotation(float yRot, float xRot);

    @Unique
    private static Entity rs$getRemoteCamEntity() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return null;
        if (TvMissileClientState.isViewing()) {
            return TvMissileClientState.getOrCreateCameraEntity(mc);
        }
        int id = RsCameraClientState.getCameraEntityId();
        if (id < 0) return null;
        return mc.level.getEntity(id);
    }

    @Inject(
        method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V",
        at = @At("TAIL")
    )
    private void rs$forceSetup(BlockGetter level, Entity ignored, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        if (!RsCameraClientState.isViewing() && !TvMissileClientState.isViewing()) return;

        Entity remote = rs$getRemoteCamEntity();
        if (remote == null) return;

        // Force camera to remote entity.
        this.entity = remote;

        // Force position to remote eye position (convert shipyard -> world render for VS).
        Vec3 eyeSY = remote.getEyePosition(partialTick);
        Vec3 eyeW = eyeSY;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.level != null && ModList.get().isLoaded("valkyrienskies") && !TvMissileClientState.isViewing()) {
                eyeW = ValkyrienSkiesClientHelper.toWorldRenderCoordinates(mc.level, eyeSY);
            }
        } catch (Throwable t) {}
        this.position = eyeW;

        // Force rotation to remote yaw/pitch.
        float yaw = remote.getYRot();
        float pitch = remote.getXRot();
        this.yRot = yaw;
        this.xRot = pitch;

        // Update camera vectors/quaternion.
        this.setRotation(yaw, pitch);
    }
}
