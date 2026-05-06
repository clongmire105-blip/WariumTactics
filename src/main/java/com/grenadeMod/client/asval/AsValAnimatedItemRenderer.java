package com.grenadeMod.client.asval;

import com.grenadeMod.compat.asval.AsValAnimatedItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.core.state.BoneSnapshot;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class AsValAnimatedItemRenderer extends GeoItemRenderer<AsValAnimatedItem> {
    private ItemStack currentStack = ItemStack.EMPTY;
    public ItemDisplayContext transformType = ItemDisplayContext.NONE;

    public AsValAnimatedItemRenderer() {
        super(new AsValAnimatedItemModel());
    }

    @Override
    public RenderType getRenderType(AsValAnimatedItem animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(getTextureLocation(animatable));
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        this.currentStack = stack;
        this.transformType = transformType;
        super.renderByItem(stack, transformType, poseStack, buffer, packedLight, packedOverlay);
        this.currentStack = ItemStack.EMPTY;
    }

    @Override
    public void actuallyRender(PoseStack poseStack, AsValAnimatedItem animatable, BakedGeoModel model, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                               int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick,
                packedLight, packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void renderRecursively(PoseStack poseStack, AsValAnimatedItem animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                                  int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        final String name = bone.getName();
        final boolean isLeft = name.equalsIgnoreCase("Left") || name.equalsIgnoreCase("LeftArm") || name.equalsIgnoreCase("L") || name.equalsIgnoreCase("left");
        final boolean isRight = name.equalsIgnoreCase("Right") || name.equalsIgnoreCase("RightArm") || name.equalsIgnoreCase("R") || name.equalsIgnoreCase("right");
        final boolean isHandBone = isLeft || isRight;
        final boolean firstPerson = transformType.firstPerson();

        if (isHandBone) {
            bone.setHidden(!firstPerson);
        }

        if (!firstPerson) {
            BoneSnapshot snapshot = bone.getInitialSnapshot();
            if (snapshot != null) {
                bone.setPosX(snapshot.getOffsetX());
                bone.setPosY(snapshot.getOffsetY());
                bone.setPosZ(snapshot.getOffsetZ());
                bone.setRotX(snapshot.getRotX());
                bone.setRotY(snapshot.getRotY());
                bone.setRotZ(snapshot.getRotZ());
                bone.setScaleX(snapshot.getScaleX());
                bone.setScaleY(snapshot.getScaleY());
                bone.setScaleZ(snapshot.getScaleZ());
            }
        }

        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick,
                packedLight, packedOverlay, red, green, blue, alpha);
    }
}
