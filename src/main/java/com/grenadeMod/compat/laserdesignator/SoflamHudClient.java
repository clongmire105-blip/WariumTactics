package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.compat.rscamera.RsCameraHudDefaults;
import com.grenadeMod.ModItems;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.config.WariumTacticsClientConfig;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import org.valkyrienskies.mod.common.world.RaycastUtilsKt;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** SOFLAM rangefinder plus player-private, world-anchored designation icons. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class SoflamHudClient {
    private static final ResourceLocation INFANTRY_PAINTED = texture("infantry_paint_successful");
    private static final ResourceLocation INFANTRY_LOST = texture("infantry_paint_lost");
    private static final ResourceLocation VEHICLE_SELECTED = texture("vehicle_paint_selected");
    private static final ResourceLocation VEHICLE_LOCK = texture("vehicle_paint_lock");
    private static final int HUD_COLOR = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
    private static final int MARKER_GUI_PIXELS = 64;
    private static final float MARKER_OPACITY = 0.75F;
    private static List<ProjectedMarker> projectedMarkers = List.of();
    private static boolean wasScoping;
    private static boolean attackWasDown;
    private static boolean toggleScoped;

    private SoflamHudClient() {
    }

    public static boolean isScoping() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player != null
                && minecraft.player.isUsingItem()
                && minecraft.player.getUseItem().is(ModItems.LASER_DESIGNATOR_SCOPE.get());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        hideOwnGlare(minecraft);
        maintainToggleState(minecraft);
        boolean scoping = isScoping();
        boolean attackDown = minecraft.options.keyAttack.isDown();

        if (scoping && attackDown && !attackWasDown) {
            ModNetworking.INSTANCE.sendToServer(new SoflamPaintActionC2SPacket());
        }
        attackWasDown = attackDown;

        if (scoping == wasScoping) return;
        wasScoping = scoping;
        try {
            minecraft.gameRenderer.checkEntityPostEffect(minecraft.getCameraEntity());
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseButton(InputEvent.MouseButton.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (!WariumTacticsClientConfig.SOFLAM_TOGGLE_USE.get()
                || minecraft.player == null
                || minecraft.screen != null
                || minecraft.player.isShiftKeyDown()
                || !isHoldingSoflam(minecraft)) {
            return;
        }

        if (event.getAction() == GLFW.GLFW_RELEASE && toggleScoped) {
            // Keep vanilla's use key down so the existing item-use state stays authoritative.
            event.setCanceled(true);
            return;
        }

        if (event.getAction() != GLFW.GLFW_PRESS) return;
        if (!toggleScoped) {
            toggleScoped = true;
            return;
        }

        toggleScoped = false;
        event.setCanceled(true);
        releaseSoflam(minecraft);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || !isScoping()) return;
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() == null || !event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int height = minecraft.getWindow().getGuiScaledHeight();

        renderProjectedMarkers(graphics, width, height);
        if (isScoping()) renderRangefinder(graphics, minecraft.font, minecraft, width, height);
    }

    private static void renderRangefinder(GuiGraphics graphics, Font font, Minecraft minecraft, int width, int height) {
        BlockHitResult hit = currentSightHit(minecraft, 1800.0D);
        int centerX = width / 2;
        int centerY = height / 2;
        if (hit == null || hit.getType() == HitResult.Type.MISS) {
            graphics.drawCenteredString(font, "---", centerX, centerY + 30, HUD_COLOR);
            graphics.drawCenteredString(font, "--- m", centerX, centerY + 42, HUD_COLOR);
            return;
        }

        Vec3 point = hit.getLocation();
        Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        String coordinates = String.format(Locale.ROOT, "X %.0f  Y %.0f  Z %.0f", point.x, point.y, point.z);
        String distance = String.format(Locale.ROOT, "%.0f m", point.distanceTo(eye));
        graphics.drawCenteredString(font, coordinates, centerX, centerY + 30, HUD_COLOR);
        graphics.drawCenteredString(font, distance, centerX, centerY + 42, HUD_COLOR);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            projectedMarkers = List.of();
            return;
        }

        Camera camera = event.getCamera();
        Matrix4f projection = event.getProjectionMatrix();
        long now = minecraft.level.getGameTime();
        List<ProjectedMarker> nextMarkers = new ArrayList<>();
        Vec3 own = FriendlyPaintClientState.ownPaint();
        addProjectedMarker(nextMarkers, camera, projection, own, INFANTRY_PAINTED);

        FriendlyPaintClientState.LostMarker ownLost = FriendlyPaintClientState.ownLost();
        if (ownLost != null && shouldBlinkLost(now, ownLost.startedTick())) {
            addProjectedMarker(nextMarkers, camera, projection, ownLost.point(), INFANTRY_LOST);
        }

        if (RsCameraClientState.isViewing()) {
            for (Map.Entry<UUID, Vec3> paint : FriendlyPaintClientState.remotePaints().entrySet()) {
                ResourceLocation texture = paint.getKey().equals(FriendlyPaintClientState.lockedDesignator())
                        ? VEHICLE_LOCK
                        : VEHICLE_SELECTED;
                if (texture == VEHICLE_LOCK && !FriendlyPaintClientState.shouldRenderLocked(paint.getKey())) continue;
                addProjectedMarker(nextMarkers, camera, projection, paint.getValue(), texture);
            }
            for (FriendlyPaintClientState.LostMarker lost : FriendlyPaintClientState.remoteLost().values()) {
                if (shouldBlinkLost(now, lost.startedTick())) {
                    addProjectedMarker(nextMarkers, camera, projection, lost.point(), INFANTRY_LOST);
                }
            }
        }
        projectedMarkers = List.copyOf(nextMarkers);
    }

    private static boolean shouldBlinkLost(long now, long started) {
        long age = Math.max(0L, now - started);
        if (age >= 40L) return false;

        // Three visible flashes over two seconds, with an even-length final pause.
        return age < 7L || (age >= 13L && age < 20L) || (age >= 26L && age < 33L);
    }

    private static void addProjectedMarker(List<ProjectedMarker> markers, Camera camera, Matrix4f projection,
                                           Vec3 point, ResourceLocation texture) {
        if (point == null || texture == null) return;
        Vec3 cameraPosition = camera.getPosition();
        Vec3 relative = point.subtract(cameraPosition);
        Vector3f look = camera.getLookVector();
        Vector3f up = camera.getUpVector();
        Vector3f left = camera.getLeftVector();
        double depth = relative.x * look.x() + relative.y * look.y() + relative.z * look.z();
        if (depth < 0.05D || relative.lengthSqr() > 4_000_000.0D) return;

        float viewX = (float) -(relative.x * left.x() + relative.y * left.y() + relative.z * left.z());
        float viewY = (float) (relative.x * up.x() + relative.y * up.y() + relative.z * up.z());
        Vector4f clip = projection.transform(new Vector4f(viewX, viewY, (float) -depth, 1.0F));
        if (!Float.isFinite(clip.w) || clip.w <= 1.0E-5F) return;

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;
        if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY)) return;
        markers.add(new ProjectedMarker(ndcX, ndcY, texture));
    }

    private static void renderProjectedMarkers(GuiGraphics graphics, int width, int height) {
        if (projectedMarkers.isEmpty()) return;
        int halfSize = MARKER_GUI_PIXELS / 2;
        graphics.setColor(1.0F, 1.0F, 1.0F, MARKER_OPACITY);
        for (ProjectedMarker marker : projectedMarkers) {
            int centerX = Math.round((marker.ndcX() * 0.5F + 0.5F) * width);
            int centerY = Math.round((0.5F - marker.ndcY() * 0.5F) * height);
            if (centerX + halfSize < 0 || centerX - halfSize > width
                    || centerY + halfSize < 0 || centerY - halfSize > height) {
                continue;
            }
            graphics.blit(marker.texture(), centerX - halfSize, centerY - halfSize,
                    0.0F, 0.0F, MARKER_GUI_PIXELS, MARKER_GUI_PIXELS, 64, 64);
        }
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static BlockHitResult currentSightHit(Minecraft minecraft, double range) {
        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vec3 from = camera.getPosition();
        Vec3 look = Vec3.directionFromRotation(camera.getXRot(), camera.getYRot()).normalize();
        Vec3 to = from.add(look.scale(range));
        ClipContext context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, minecraft.player);
        try {
            return RaycastUtilsKt.clipIncludeShips(minecraft.level, context, false, null);
        } catch (Throwable ignored) {
            return minecraft.level.clip(context);
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID,
                "textures/gui/laser_designation/" + name + ".png");
    }

    private static boolean isHoldingSoflam(Minecraft minecraft) {
        return minecraft.player != null
                && (minecraft.player.getMainHandItem().is(ModItems.LASER_DESIGNATOR_SCOPE.get())
                || minecraft.player.getOffhandItem().is(ModItems.LASER_DESIGNATOR_SCOPE.get()));
    }

    private static void maintainToggleState(Minecraft minecraft) {
        if (!toggleScoped) return;
        if (!WariumTacticsClientConfig.SOFLAM_TOGGLE_USE.get()
                || minecraft.player == null
                || minecraft.level == null
                || minecraft.screen != null
                || !isHoldingSoflam(minecraft)
                || !isScoping()) {
            toggleScoped = false;
            releaseSoflam(minecraft);
        }
    }

    private static void releaseSoflam(Minecraft minecraft) {
        if (minecraft.options != null) minecraft.options.keyUse.setDown(false);
        if (minecraft.gameMode != null && minecraft.player != null && minecraft.player.isUsingItem()) {
            minecraft.gameMode.releaseUsingItem(minecraft.player);
        }
    }

    private static void hideOwnGlare(Minecraft minecraft) {
        if (minecraft.level == null || minecraft.player == null) return;
        UUID localPlayerId = minecraft.player.getUUID();
        for (LaserDesignatorGlareEntity glare : minecraft.level.getEntitiesOfClass(
                LaserDesignatorGlareEntity.class, minecraft.player.getBoundingBox().inflate(8.0D))) {
            if (localPlayerId.equals(glare.getOwnerUuid())) glare.discard();
        }
    }

    private record ProjectedMarker(float ndcX, float ndcY, ResourceLocation texture) {
    }

}
