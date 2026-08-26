package com.grenadeMod.client;

import com.grenadeMod.ModMobEffects;
import com.grenadeMod.client.model.CigModel;
import com.grenadeMod.grenadeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public class CigRenderLayer extends RenderLayer<Player, PlayerModel<Player>> {
    private static final ResourceLocation TEXTURE = new ResourceLocation(grenadeMod.MODID, "textures/entity/cig.png");
    private final CigModel<Player> model;

    public CigRenderLayer(RenderLayerParent<Player, PlayerModel<Player>> parent, CigModel<Player> model) {
        super(parent);
        this.model = model;
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, Player player, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.hasEffect(ModMobEffects.SMOKING.get())) {
            poseStack.pushPose();
            this.getParentModel().getHead().translateAndRotate(poseStack);
            // Keep the cigarette anchored at the corner of the player's mouth.
            poseStack.translate(0.1D, -0.08D, -0.12D);
            
            VertexConsumer vertexConsumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            this.model.renderToBuffer(poseStack, vertexConsumer, packedLight, OverlayTexture.NO_OVERLAY, 1.0F, 1.0F, 1.0F, 1.0F);
            poseStack.popPose();
        }
    }
}
