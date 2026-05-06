package com.grenadeMod.client.render;

import com.grenadeMod.client.model.Hydra70RocketModel;
import com.grenadeMod.compat.HydraRocketProjectileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class HydraRocketProjectileRenderer extends EntityRenderer<HydraRocketProjectileEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("wariumtactics", "textures/entities/hydra70_he.png");

    private final Hydra70RocketModel<HydraRocketProjectileEntity> model;

    public HydraRocketProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new Hydra70RocketModel<>(context.bakeLayer(Hydra70RocketModel.LAYER_LOCATION));
    }

    @Override
    public void render(HydraRocketProjectileEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        VertexConsumer vertexConsumer = buffer.getBuffer(RenderType.entityCutout(TEXTURE));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F + Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(HydraRocketProjectileEntity entity) {
        return TEXTURE;
    }
}
