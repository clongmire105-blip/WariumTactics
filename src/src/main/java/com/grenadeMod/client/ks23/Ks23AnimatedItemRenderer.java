package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.compat.ks23.Ks23RenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.util.RenderUtils;

/**
 * Renderer intentionally mirrors Warium's PumpActionShotgunAnimatedItemRenderer:
 * - No custom first-person translation/scale here. Warium alignment comes from applyForgeHandTransform
 *   + the displaysettings/3dshotgun.item parent in the item model json.
 * - Only special behavior is hiding "Left"/"Right" bones and rendering player arms over them in first-person.
 */
public class Ks23AnimatedItemRenderer extends GeoItemRenderer<Ks23AnimatedItem> {

    protected MultiBufferSource currentBuffer;
    protected RenderType currentRenderType;
    public ItemDisplayContext transformType = ItemDisplayContext.NONE;

    public Ks23AnimatedItemRenderer() {
        super(new Ks23AnimatedItemModel());
    }

    @Override
    public RenderType getRenderType(Ks23AnimatedItem animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityCutoutNoCull(getTextureLocation(animatable));
    }

    @Override
    public void renderByItem(net.minecraft.world.item.ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        this.transformType = transformType;
        Ks23RenderState.enter(transformType.firstPerson());
        try {
            super.renderByItem(stack, transformType, poseStack, buffer, packedLight, packedOverlay);
        } finally {
            Ks23RenderState.exit();
        }
    }

    @Override
    public void actuallyRender(PoseStack poseStack, Ks23AnimatedItem animatable, BakedGeoModel model, RenderType renderType,
                               MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                               int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
        this.currentBuffer = bufferSource;
        this.currentRenderType = renderType;
        super.actuallyRender(poseStack, animatable, model, renderType, bufferSource, buffer, isReRender, partialTick,
                packedLight, packedOverlay, red, green, blue, alpha);
    }

    @Override
    public void renderRecursively(PoseStack poseStack, Ks23AnimatedItem animatable, GeoBone bone, RenderType renderType,
                                  MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender, float partialTick,
                                  int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {

        final String name = bone.getName();
        final boolean isLeft = name.equalsIgnoreCase("Left") || name.equalsIgnoreCase("LeftArm") || name.equalsIgnoreCase("L") || name.equalsIgnoreCase("left");
        final boolean isRight = name.equalsIgnoreCase("Right") || name.equalsIgnoreCase("RightArm") || name.equalsIgnoreCase("R") || name.equalsIgnoreCase("right");
        final boolean isHandBone = isLeft || isRight;

        if (isHandBone) {
            bone.setHidden(true);
        }

        if (transformType.firstPerson() && isHandBone) {
            Minecraft mc = Minecraft.getInstance();
            AbstractClientPlayer player = mc.player;
            if (player != null) {
                PlayerRenderer pr = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
                @SuppressWarnings("unchecked")
                PlayerModel<AbstractClientPlayer> playerModel = (PlayerModel<AbstractClientPlayer>) pr.getModel();

                poseStack.pushPose();
                try {
                    RenderUtils.translateMatrixToBone(poseStack, bone);
                    RenderUtils.translateToPivotPoint(poseStack, bone);
                    RenderUtils.rotateMatrixAroundBone(poseStack, bone);
                    RenderUtils.scaleMatrixForBone(poseStack, bone);
                    RenderUtils.translateAwayFromPivotPoint(poseStack, bone);

                    ResourceLocation skin = player.getSkinTextureLocation();
                    VertexConsumer skinSolid = currentBuffer.getBuffer(RenderType.entitySolid(skin));
                    VertexConsumer skinCutout = currentBuffer.getBuffer(RenderType.entityCutoutNoCull(skin));
                    float armAlpha = player.isSpectator() ? 0.15f : 1.0f;

                    if (isLeft) {
                        poseStack.translate(-0.0625f, 0.125f, 0.0f);
                        Ks23AnimUtils.renderPartOverBone(playerModel.leftArm, bone, poseStack, skinSolid, packedLight, OverlayTexture.NO_OVERLAY, armAlpha);
                        Ks23AnimUtils.renderPartOverBone(playerModel.leftSleeve, bone, poseStack, skinCutout, packedLight, OverlayTexture.NO_OVERLAY, armAlpha);
                    } else {
                        poseStack.translate(0.0625f, 0.125f, 0.0f);
                        Ks23AnimUtils.renderPartOverBone(playerModel.rightArm, bone, poseStack, skinSolid, packedLight, OverlayTexture.NO_OVERLAY, armAlpha);
                        Ks23AnimUtils.renderPartOverBone(playerModel.rightSleeve, bone, poseStack, skinCutout, packedLight, OverlayTexture.NO_OVERLAY, armAlpha);
                    }

                    currentBuffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(animatable)));
                } finally {
                    poseStack.popPose();
                }
            }
        }

        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer, isReRender, partialTick,
                packedLight, packedOverlay, red, green, blue, alpha);
    }
}