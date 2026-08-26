package com.grenadeMod.client.render;

import com.grenadeMod.compat.StrikeOrdinanceMissileEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.mcreator.crustychunks.client.model.ModelLargeRocket;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Renders the owned strike missile with Warium's incendiary-ordinance rocket geometry. */
public final class StrikeOrdinanceRenderer extends EntityRenderer<StrikeOrdinanceMissileEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(
            "wariumtactics", "textures/entities/ordinance_strike_missile.png");

    private final ModelLargeRocket<StrikeOrdinanceMissileEntity> model;

    public StrikeOrdinanceRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new ModelLargeRocket<>(context.bakeLayer(ModelLargeRocket.LAYER_LOCATION));
    }

    @Override
    public void render(StrikeOrdinanceMissileEntity entity, float yaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F + Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutout(TEXTURE));
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        poseStack.popPose();
        super.render(entity, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(StrikeOrdinanceMissileEntity entity) {
        return TEXTURE;
    }
}
