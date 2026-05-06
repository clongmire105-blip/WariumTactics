package com.grenadeMod.client.asval;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;

/**
 * AS VAL-specific helper for first-person hand rendering.
 *
 * The GeckoLib bone transform is already on the PoseStack when these methods are called,
 * so the vanilla ModelPart must be rendered at the bone origin with only a local calibration
 * offset that compensates for the difference between:
 * - the Blockbench arm cube pivot, and
 * - the vanilla player arm ModelPart pivot.
 */
public final class AsValAnimUtils {
    private static final float PIXEL = 1.0f / 16.0f;

    // The AS VAL Blockbench arm cubes are centered around the bone pivot.
    // Vanilla player arms are not: their cube is offset from the ModelPart pivot.
    // These offsets move the vanilla arm mesh so it sits on top of the authored AS VAL arm bones.
    private static final float ARM_Y_OFFSET = -4.0f * PIXEL;
    private static final float LEFT_ARM_X_OFFSET = -1.0f * PIXEL;
    private static final float RIGHT_ARM_X_OFFSET = 1.0f * PIXEL;

    private AsValAnimUtils() {}

    public static void renderArmPart(ModelPart part,
                                     PoseStack poseStack,
                                     VertexConsumer consumer,
                                     int packedLight,
                                     int packedOverlay,
                                     float alpha,
                                     boolean leftArm) {
        setupModelPart(part);

        poseStack.pushPose();
        try {
            poseStack.translate(leftArm ? LEFT_ARM_X_OFFSET : RIGHT_ARM_X_OFFSET, ARM_Y_OFFSET, 0.0f);
            part.render(poseStack, consumer, packedLight, packedOverlay, 1.0f, 1.0f, 1.0f, alpha);
        } finally {
            poseStack.popPose();
        }
    }

    private static void setupModelPart(ModelPart part) {
        // The PoseStack already contains the animated GeckoLib arm-bone transform.
        // Do not copy the bone pivot into the ModelPart again or the arms get translated twice.
        part.setPos(0.0f, 0.0f, 0.0f);
        part.xRot = 0.0f;
        part.yRot = 0.0f;
        part.zRot = 0.0f;
    }
}
