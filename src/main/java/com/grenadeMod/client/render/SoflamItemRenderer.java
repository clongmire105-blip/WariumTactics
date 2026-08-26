package com.grenadeMod.client.render;

import com.grenadeMod.client.model.SoflamModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class SoflamItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "wariumtactics", "textures/item/soflam.png");
    private static final double MODEL_CENTER_Y = 19.25D / 16.0D;
    private static final double MODEL_CENTER_Z = -0.75D / 16.0D;
    private SoflamModel<?> model;

    public SoflamItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (model == null) {
            model = new SoflamModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(SoflamModel.LAYER_LOCATION));
        }

        poseStack.pushPose();
        poseStack.translate(0.5D, 0.5D, 0.5D);
        float scale;
        float modelYaw = 180.0F;
        switch (context) {
            case GUI -> {
                poseStack.mulPose(Axis.XP.rotationDegrees(25.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
                modelYaw = 0.0F;
                scale = 1.45F;
            }
            case GROUND -> scale = 0.85F;
            case FIXED -> {
                poseStack.mulPose(Axis.YP.rotationDegrees(45.0F));
                scale = 1.15F;
            }
            case FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> scale = 1.2F;
            case THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND -> {
                poseStack.translate(0.0D, 0.08D, -0.20D);
                poseStack.mulPose(Axis.XP.rotationDegrees(15.0F));
                scale = 1.1F;
            }
            case HEAD -> scale = 1.0F;
            default -> scale = 1.0F;
        }
        poseStack.mulPose(Axis.YP.rotationDegrees(modelYaw));
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0F));
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0.0D, -MODEL_CENTER_Y, -MODEL_CENTER_Z);
        VertexConsumer consumer = buffers.getBuffer(model.renderType(TEXTURE));
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY,
                1.0F, 1.0F, 1.0F, 1.0F);
        poseStack.popPose();
    }
}
