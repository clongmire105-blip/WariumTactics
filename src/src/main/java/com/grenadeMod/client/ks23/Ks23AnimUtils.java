package com.grenadeMod.client.ks23;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Minimal helper to render vanilla player model parts aligned to GeckoLib bones,
 * similar to crusty_chunks' AnimUtils.
 */
public final class Ks23AnimUtils {
    private Ks23AnimUtils() {}

    public static void renderPartOverBone(ModelPart part, GeoBone bone, PoseStack poseStack, VertexConsumer consumer,
                                         int packedLight, int packedOverlay, float alpha) {
        setupModelFromBone(part, bone);
        part.render(poseStack, consumer, packedLight, packedOverlay, 1.0f, 1.0f, 1.0f, alpha);
    }

    public static void setupModelFromBone(ModelPart part, GeoBone bone) {
        part.setPos(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ());
        part.xRot = 0;
        part.yRot = 0;
        part.zRot = 0;
    }
}
