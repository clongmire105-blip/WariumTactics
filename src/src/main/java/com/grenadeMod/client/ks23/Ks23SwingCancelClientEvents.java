package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Visual-only: prevent vanilla arm swing from playing in third person when using the KS-23.
 * This keeps the pump/reload/fire one-shots from looking like they "snap".
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public final class Ks23SwingCancelClientEvents {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Only matters in third person.
        if (mc.options.getCameraType().isFirstPerson()) return;

        ItemStack main = mc.player.getMainHandItem();
        if (!(main.getItem() instanceof Ks23AnimatedItem)) return;

        // If player is trying to attack/use, kill the vanilla swing animation.
        boolean clicking = mc.options.keyAttack.isDown() || mc.options.keyUse.isDown();
        if (!clicking) return;

        mc.player.swinging = false;
        mc.player.swingTime = 0;
        mc.player.attackAnim = 0;
    }
}
