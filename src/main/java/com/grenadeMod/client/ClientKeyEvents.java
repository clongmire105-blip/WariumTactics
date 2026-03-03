package com.grenadeMod.client;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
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

    public static final KeyMapping AIM_TOGGLE_KEY = new KeyMapping(
            "key.wariumtactics.ks23_aim_toggle",
            GLFW.GLFW_KEY_NUM_LOCK,
            "key.categories.wariumtactics"
    );

    

@SubscribeEvent
public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
    event.register(RELOAD_KEY);
    event.register(AIM_TOGGLE_KEY);
    event.register(RS_CAMERA_ZOOM_KEY);
}

@SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;



// RS Camera zoom toggle (X) - only while viewing
while (RS_CAMERA_ZOOM_KEY.consumeClick()) {
    if (RsCameraClientState.isViewing()) {
        RsCameraClientState.toggleZoom();
    }
}

        // KS-23 Aim toggle (NumLock)
        while (AIM_TOGGLE_KEY.consumeClick()) {
            ItemStack main = mc.player.getMainHandItem();
            if (!(main.getItem() instanceof Ks23AnimatedItem)) continue;

            var tag = main.getOrCreateTag();
            boolean aiming = tag.getBoolean(Ks23AnimatedItem.NBT_AIMING);
            tag.putBoolean(Ks23AnimatedItem.NBT_AIMING, !aiming);

            ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23AimTogglePacket());
        }

        // KS-23 Reload / Unload (R)
        while (RELOAD_KEY.consumeClick()) {
            ItemStack main = mc.player.getMainHandItem();
            if (!(main.getItem() instanceof Ks23AnimatedItem)) continue;

            var tag = main.getOrCreateTag();
            int ammo = (int) Math.floor(tag.getDouble(Ks23AnimatedItem.NBT_AMMO));
            ItemStack off = mc.player.getOffhandItem();

            // Client-side anti-spam gate (MUST match server NBT keys)
            long now = mc.level != null ? mc.level.getGameTime() : 0L;
            long busyUntil = tag.getLong(Ks23AnimatedItem.NBT_BUSY_UNTIL);
            String pending = tag.getString(Ks23AnimatedItem.NBT_PENDING);
            String playing = tag.getString(Ks23AnimatedItem.NBT_GECKO_PLAYING);

            boolean hasPending = pending != null && !pending.isEmpty();
            boolean isPlaying = playing != null && !playing.isEmpty() && !"empty".equals(playing);

            if (now < busyUntil || hasPending || isPlaying) {
                continue;
            }

            // UNLOAD: offhand empty and ammo > 0
            if (off.isEmpty()) {
                if (ammo > 0) {
                    ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23ReloadPacket());
                }
                continue;
            }

            // LOAD: offhand has shells and tube not full
            if (ammo < Ks23AnimatedItem.CAPACITY) {
                ModNetworking.INSTANCE.sendToServer(new ModNetworking.Ks23ReloadPacket());
            }
        }
    }
}