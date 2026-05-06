package com.grenadeMod.client;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.asval.AsValAnimatedItem;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.rscamera.RsCameraNightVisionToggleC2SPacket;
import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.init.CrustyChunksModKeyMappings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class ClientKeyEvents {

    public static final KeyMapping RELOAD_KEY = new KeyMapping(
            "key.wariumtactics.reload",
            GLFW.GLFW_KEY_R,
            "key.categories.wariumtactics"
    );

    public static final KeyMapping RS_CAMERA_ZOOM_KEY = new KeyMapping(
            "key.wariumtactics.rs_camera_zoom",
            GLFW.GLFW_KEY_X,
            "key.categories.wariumtactics"
    );

    public static final KeyMapping RS_CAMERA_NIGHT_VISION_KEY = new KeyMapping(
            "key.wariumtactics.rs_camera_night_vision",
            GLFW.GLFW_KEY_I,
            "key.categories.wariumtactics"
    );

    public static final KeyMapping AIM_TOGGLE_KEY = new KeyMapping(
            "key.wariumtactics.ks23_aim_toggle",
            GLFW.GLFW_KEY_NUM_LOCK,
            "key.categories.wariumtactics"
    );

    private static boolean asValAdsKeyWasDown = false;
    private static boolean asValReloadKeyWasDown = false;

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(RELOAD_KEY);
        event.register(AIM_TOGGLE_KEY);
        event.register(RS_CAMERA_ZOOM_KEY);
        event.register(RS_CAMERA_NIGHT_VISION_KEY);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        while (RS_CAMERA_ZOOM_KEY.consumeClick()) {
            if (RsCameraClientState.isViewing()) {
                if (RsCameraClientState.hasZoomCapability()) {
                    RsCameraClientState.toggleZoom();
                } else {
                    mc.player.displayClientMessage(Component.literal("Zoom Lens Upgrade required."), true);
                }
            }
        }

        while (RS_CAMERA_NIGHT_VISION_KEY.consumeClick()) {
            if (!RsCameraClientState.isViewing()) continue;
            if (!RsCameraClientState.hasNightVisionCapability()) {
                mc.player.displayClientMessage(Component.literal("NV Photocell required."), true);
                continue;
            }

            boolean newEnabled = !RsCameraClientState.isNightVisionEnabled();
            RsCameraClientState.setNightVisionEnabled(newEnabled);

            BlockPos anchor = RsCameraClientState.getAnchorPos();
            if (anchor != null) {
                ModNetworking.INSTANCE.sendToServer(new RsCameraNightVisionToggleC2SPacket(anchor, newEnabled));
            }
        }

        boolean adsDown = CrustyChunksModKeyMappings.ADS.isDown();
        if (adsDown && !asValAdsKeyWasDown) {
            ItemStack main = mc.player.getMainHandItem();
            if (main.getItem() instanceof AsValAnimatedItem) {
                var tag = main.getOrCreateTag();
                long now = mc.level != null ? mc.level.getGameTime() : 0L;

                if (!AsValAnimatedItem.isActionBusy(main, now)) {
                    boolean newAiming = !tag.getBoolean(AsValAnimatedItem.NBT_AIMING);
                    long seq = AsValAnimatedItem.nextAnimSeq(tag);
                    String animKey = newAiming ? "ADS" : "UnADS";

                    tag.putBoolean(AsValAnimatedItem.NBT_AIMING, newAiming);
                    AsValAnimatedItem.primeClientOneShot(main, animKey, seq, now);
                    ModNetworking.INSTANCE.sendToServer(new ModNetworking.AsValAimTogglePacket(newAiming, seq));
                }
            }
        }
        asValAdsKeyWasDown = adsDown;

        boolean reloadDown = CrustyChunksModKeyMappings.RELOAD.isDown();
        if (reloadDown && !asValReloadKeyWasDown) {
            ItemStack main = mc.player.getMainHandItem();
            if (main.getItem() instanceof AsValAnimatedItem) {
                ItemStack off = mc.player.getOffhandItem();
                long now = mc.level != null ? mc.level.getGameTime() : 0L;

                if (!AsValAnimatedItem.isActionBusy(main, now)) {
                    ModNetworking.INSTANCE.sendToServer(new ModNetworking.AsValReloadPacket());
                }
            }
        }
        asValReloadKeyWasDown = reloadDown;


        ItemStack asValMain = mc.player.getMainHandItem();
        if (asValMain.getItem() instanceof AsValAnimatedItem) {
            long now = mc.level != null ? mc.level.getGameTime() : 0L;
            if (mc.options.keyUse.isDown() && !AsValAnimatedItem.isActionBusy(asValMain, now)) {
                ModNetworking.INSTANCE.sendToServer(new ModNetworking.AsValFirePacket());
            }
        }

        while (AIM_TOGGLE_KEY.consumeClick()) {
            ItemStack main = mc.player.getMainHandItem();
            if (!(main.getItem() instanceof Ks23AnimatedItem)) continue;

            var tag = main.getOrCreateTag();
            boolean aiming = tag.getBoolean(Ks23AnimatedItem.NBT_AIMING);
            tag.putBoolean(Ks23AnimatedItem.NBT_AIMING, !aiming);

            ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23AimTogglePacket());
        }

        while (RELOAD_KEY.consumeClick()) {
            ItemStack main = mc.player.getMainHandItem();
            if (!(main.getItem() instanceof Ks23AnimatedItem)) continue;

            var tag = main.getOrCreateTag();
            int ammo = (int) Math.floor(tag.getDouble(Ks23AnimatedItem.NBT_AMMO));
            ItemStack off = mc.player.getOffhandItem();

            long now = mc.level != null ? mc.level.getGameTime() : 0L;
            long busyUntil = tag.getLong(Ks23AnimatedItem.NBT_BUSY_UNTIL);
            String pending = tag.getString(Ks23AnimatedItem.NBT_PENDING);
            String playing = tag.getString(Ks23AnimatedItem.NBT_GECKO_PLAYING);

            boolean hasPending = pending != null && !pending.isEmpty();
            boolean isPlaying = playing != null && !playing.isEmpty() && !"empty".equals(playing);

            if (now < busyUntil || hasPending || isPlaying) {
                continue;
            }

            if (off.isEmpty()) {
                if (ammo > 0) {
                    ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23ReloadPacket());
                }
                continue;
            }

            if (ammo < Ks23AnimatedItem.CAPACITY) {
                ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23ReloadPacket());
            }
        }
    }
}
