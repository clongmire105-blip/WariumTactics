package com.grenadeMod.client.render;

import com.grenadeMod.compat.tvmissile.TvOrdinanceBombEntity;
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
import net.mcreator.crustychunks.client.model.Modelheavybomb;

public class TvOrdinanceBombRenderer extends EntityRenderer<TvOrdinanceBombEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("wariumtactics", "textures/entities/ordinance_tv_bomb.png");

    private final Modelheavybomb model;

    public TvOrdinanceBombRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new Modelheavybomb(context.bakeLayer(Modelheavybomb.LAYER_LOCATION));
    }

    @Override
    public void render(TvOrdinanceBombEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        VertexConsumer vertexConsumer = buffer.getBuffer(RenderType.entityCutout(TEXTURE));
        poseStack.pushPose();
        float yaw = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F + pitch));
        this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(TvOrdinanceBombEntity entity) {
        return TEXTURE;
    }
}
