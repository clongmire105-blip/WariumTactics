package com.grenadeMod.client;

import com.grenadeMod.compat.AttachedC4VisualEntity;
import com.grenadeMod.compat.C4Block;
import com.grenadeMod.compat.C4Content;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.Direction;

public final class AttachedC4VisualRenderer extends EntityRenderer<AttachedC4VisualEntity> {
    private final BlockRenderDispatcher blockRenderer;

    public AttachedC4VisualRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderer = context.getBlockRenderDispatcher();
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(AttachedC4VisualEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(0.55F, 0.55F, 0.55F);
        poseStack.translate(-0.5D, -0.5D, -0.5D);
        blockRenderer.renderSingleBlock(
                C4Content.c4Block().defaultBlockState().setValue(C4Block.FACING, Direction.SOUTH),
                poseStack, buffers, packedLight, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(AttachedC4VisualEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
