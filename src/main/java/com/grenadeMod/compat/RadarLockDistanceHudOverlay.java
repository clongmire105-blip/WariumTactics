package com.grenadeMod.compat;

import com.grenadeMod.compat.fuel.FuelHudClient;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.mcreator.valkyrienwarium.entity.SeatEntityEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class RadarLockDistanceHudOverlay {
    private static volatile ProjectedDistance projectedDistance;

    private RadarLockDistanceHudOverlay() {}

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            projectedDistance = null;
            return;
        }

        Entity vehicle = minecraft.player.getVehicle();
        if (!(vehicle instanceof SeatEntityEntity seat)) {
            projectedDistance = null;
            return;
        }

        int selected = seat.getEntityData().get(SeatEntityEntity.DATA_SelectedTarget);
        int targets = seat.getEntityData().get(SeatEntityEntity.DATA_Targets);
        if (selected <= 0 || targets <= 0) {
            projectedDistance = null;
            return;
        }

        Vec3 target = new Vec3(
                seat.getEntityData().get(SeatEntityEntity.DATA_TargetX),
                seat.getEntityData().get(SeatEntityEntity.DATA_TargetY),
                seat.getEntityData().get(SeatEntityEntity.DATA_TargetZ));
        projectedDistance = project(event.getCamera(), event.getProjectionMatrix(), target,
                minecraft.player.position().distanceTo(target));
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() == null
                || !VanillaGuiOverlay.HOTBAR.id().equals(event.getOverlay().id())) {
            return;
        }

        ProjectedDistance marker = projectedDistance;
        if (marker == null) return;

        Minecraft minecraft = Minecraft.getInstance();
        GuiGraphics graphics = event.getGuiGraphics();
        Font font = minecraft.font;
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();
        int x = Math.round((marker.ndcX() * 0.5F + 0.5F) * width);
        int y = Math.round((0.5F - marker.ndcY() * 0.5F) * height) + 14;
        String text = Math.round(marker.distanceMeters()) + " m";
        graphics.drawString(font, text, x - font.width(text) / 2, y,
                FuelHudClient.currentHudColor(), false);
    }

    private static ProjectedDistance project(Camera camera,
                                             Matrix4f projection,
                                             Vec3 point,
                                             double distanceMeters) {
        Vec3 relative = point.subtract(camera.getPosition());
        Vector3f look = camera.getLookVector();
        Vector3f up = camera.getUpVector();
        Vector3f left = camera.getLeftVector();
        double depth = relative.x * look.x() + relative.y * look.y() + relative.z * look.z();
        if (depth < 0.05D) return null;

        float viewX = (float) -(relative.x * left.x() + relative.y * left.y() + relative.z * left.z());
        float viewY = (float) (relative.x * up.x() + relative.y * up.y() + relative.z * up.z());
        Vector4f clip = projection.transform(new Vector4f(viewX, viewY, (float) -depth, 1.0F));
        if (!Float.isFinite(clip.w) || clip.w <= 1.0E-5F) return null;

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY)
                || Math.abs(ndcX) > 1.2F || Math.abs(ndcY) > 1.2F) {
            return null;
        }
        return new ProjectedDistance(ndcX, ndcY, distanceMeters);
    }

    private record ProjectedDistance(float ndcX, float ndcY, double distanceMeters) {}
}
