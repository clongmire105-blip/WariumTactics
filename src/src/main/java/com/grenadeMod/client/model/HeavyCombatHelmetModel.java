package com.grenadeMod.client.model;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

public class HeavyCombatHelmetModel<T extends LivingEntity> extends HumanoidModel<T> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(new ResourceLocation(grenadeMod.MODID, "heavy_combat_helmet"), "main");
	private final ModelPart Head;

	public HeavyCombatHelmetModel(ModelPart root) {
		super(root);
		this.Head = root.getChild("Waist").getChild("Head");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition Waist = partdefinition.addOrReplaceChild("Waist", CubeListBuilder.create(), PartPose.offset(0.0F, 12.0F, 0.0F));

		PartDefinition Head = Waist.addOrReplaceChild("Head", CubeListBuilder.create().texOffs(0, 16).addBox(3.5F, -8.5F, -1.5F, 1.0F, 7.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(15, 16).addBox(3.5F, -8.5F, -4.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(14, 22).addBox(-3.5F, -8.5F, -5.5F, 7.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(40, 57).addBox(-4.5F, -7.0F, -6.5F, 9.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(37, 38).addBox(-4.5F, -6.0F, -7.5F, 9.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(42, 29).addBox(-4.5F, -3.0F, -7.5F, 9.0F, 1.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(50, 29).addBox(3.5F, -5.0F, -7.5F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(50, 29).addBox(-4.5F, -5.0F, -7.5F, 1.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(47, 44).addBox(4.5F, -6.5F, -5.5F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(40, 51).addBox(4.5F, -1.5F, -5.5F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(40, 41).addBox(4.5F, -5.5F, -5.5F, 1.0F, 4.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(40, 51).addBox(-5.5F, -1.5F, -5.5F, 1.0F, 1.0F, 5.0F, new CubeDeformation(0.0F))
		.texOffs(40, 41).addBox(-5.5F, -5.5F, -5.5F, 1.0F, 4.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(47, 44).addBox(-5.5F, -6.5F, -5.5F, 1.0F, 1.0F, 7.0F, new CubeDeformation(0.0F))
		.texOffs(40, 60).addBox(-4.5F, -2.0F, -6.5F, 9.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(15, 16).addBox(-4.5F, -8.5F, -4.5F, 1.0F, 3.0F, 3.0F, new CubeDeformation(0.0F))
		.texOffs(0, 16).addBox(-4.5F, -8.5F, -1.5F, 1.0F, 7.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(0, 29).addBox(-3.5F, -8.5F, 3.5F, 7.0F, 7.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 55).addBox(-3.5F, -9.0F, -4.5F, 7.0F, 1.0F, 8.0F, new CubeDeformation(0.0F))
		.texOffs(0, 18).addBox(-0.5F, -9.5F, -1.0F, 1.0F, 1.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -12.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int packedLight, int packedOverlay, float red, float green, float blue, float alpha) {
		Head.copyFrom(this.head);
		Head.render(poseStack, vertexConsumer, packedLight, packedOverlay, red, green, blue, alpha);
	}
}