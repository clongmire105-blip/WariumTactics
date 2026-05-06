package com.grenadeMod.client.model;

import com.grenadeMod.grenadeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Simple 3D Hydra rocket projectile model based on the uploaded Blockbench geometry.
 */
public class Hydra70RocketModel<T extends Entity> extends EntityModel<T> {
    public static final ModelLayerLocation LAYER_LOCATION =
            new ModelLayerLocation(new ResourceLocation(grenadeMod.MODID, "hydra70_rocket"), "main");

    private final ModelPart rocket;

    public Hydra70RocketModel(ModelPart root) {
        this.rocket = root.getChild("rocket");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("rocket", CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-0.5F, -0.5F, -7.0F, 1.0F, 1.0F, 16.0F, CubeDeformation.NONE)
                        .texOffs(0, 17).addBox(-0.45F, -0.45F, -8.5F, 0.9F, 0.9F, 1.5F, CubeDeformation.NONE)
                        .texOffs(5, 17).addBox(-0.25F, -0.25F, -9.5F, 0.5F, 0.5F, 1.0F, CubeDeformation.NONE)
                        .texOffs(0, 20).addBox(-2.0F, 0.0F, 7.0F, 4.0F, 0.0F, 2.0F, CubeDeformation.NONE)
                        .texOffs(0, 22).addBox(0.0F, -2.0F, 7.0F, 0.0F, 4.0F, 2.0F, CubeDeformation.NONE),
                PartPose.ZERO);

        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Projectile model is rigid.
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay,
                               float red, float green, float blue, float alpha) {
        rocket.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}
