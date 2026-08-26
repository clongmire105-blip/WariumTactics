package com.grenadeMod.client.render;

import com.grenadeMod.compat.MineClusterBombEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.mcreator.crustychunks.client.model.Modelheavybomb;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class MineClusterBombRenderer extends EntityRenderer<MineClusterBombEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("wariumtactics", "textures/entities/ordinance_cluster_mine_bomb.png");
    private final Modelheavybomb<MineClusterBombEntity> model;

    public MineClusterBombRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new Modelheavybomb<>(context.bakeLayer(Modelheavybomb.LAYER_LOCATION));
    }

    @Override public void render(MineClusterBombEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTicks, entity.yRotO, entity.getYRot()) - 90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(90.0F + Mth.lerp(partialTicks, entity.xRotO, entity.getXRot())));
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutout(TEXTURE));
        model.renderToBuffer(pose, consumer, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        pose.popPose();
        super.render(entity, yaw, partialTicks, pose, buffer, light);
    }

    @Override public ResourceLocation getTextureLocation(MineClusterBombEntity entity) { return TEXTURE; }
}
