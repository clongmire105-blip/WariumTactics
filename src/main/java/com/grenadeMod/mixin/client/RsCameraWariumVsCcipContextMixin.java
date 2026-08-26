package com.grenadeMod.mixin.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.fuel.FuelHudClient;
import com.grenadeMod.compat.hud.HudFeatureConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.RadarHUDProcedure", remap = false)
public abstract class RsCameraWariumVsCcipContextMixin {
    private static final String EXECUTE_DESCRIPTOR =
            "execute(Lnet/minecraftforge/eventbus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V";
    private static boolean wariumtactics$renderCameraMarker;

    @ModifyVariable(
            method = EXECUTE_DESCRIPTOR,
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0,
            require = 0
    )
    private static Entity wariumtactics$useSeatedPlayerForCameraCcip(Entity renderEntity) {
        Minecraft minecraft = Minecraft.getInstance();
        if (RsCameraClientState.isViewing() && minecraft.player != null) {
            return minecraft.player;
        }
        return renderEntity;
    }

    @Inject(method = EXECUTE_DESCRIPTOR, at = @At("HEAD"), require = 0)
    private static void wariumtactics$beginCameraMarkerPass(Event event, LevelAccessor world,
                                                            double x, double y, double z,
                                                            Entity entity, CallbackInfo ci) {
        wariumtactics$renderCameraMarker = false;
    }

    @Redirect(
            method = EXECUTE_DESCRIPTOR,
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderTexture(ILnet/minecraft/resources/ResourceLocation;)V"
            ),
            require = 0
    )
    private static void wariumtactics$selectCameraMarkerTexture(int slot, ResourceLocation texture) {
        wariumtactics$renderCameraMarker = texture != null
                && "valkyrien_warium".equals(texture.getNamespace())
                && "textures/ccip.png".equals(texture.getPath());
        RenderSystem.setShaderTexture(slot, texture);
    }

    @Inject(
            method = "renderShape(Lcom/mojang/blaze3d/vertex/VertexBuffer;DDDFFFFFFI)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0
    )
    private static void wariumtactics$keepOnlyCcipInRemoteCamera(
            VertexBuffer vertexBuffer, double x, double y, double z,
            float yaw, float pitch, float roll,
            float xScale, float yScale, float zScale, int color,
            CallbackInfo ci) {
        if (RsCameraClientState.isViewing() && !wariumtactics$renderCameraMarker) {
            ci.cancel();
        } else if (RsCameraClientState.isViewing() && wariumtactics$renderCameraMarker
                && FuelHudClient.isHudActive()
                && !FuelHudClient.isFeatureEnabled(HudFeatureConfig.RETICLE)) {
            ci.cancel();
        }
    }
}
