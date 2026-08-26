package com.grenadeMod.client.render;

import com.grenadeMod.compat.tvmissile.TvMissileCameraEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

public class InvisibleTvMissileCameraRenderer extends EntityRenderer<TvMissileCameraEntity> {
    public InvisibleTvMissileCameraRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(TvMissileCameraEntity entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        // Intentionally invisible. The entity exists only as a stable first-person camera anchor.
    }

    @Override
    public ResourceLocation getTextureLocation(TvMissileCameraEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
