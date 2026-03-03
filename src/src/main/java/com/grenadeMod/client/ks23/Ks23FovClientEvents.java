package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class Ks23FovClientEvents {

    private static final float AIM_FOV_MULT = 0.75f; // 25% zoom (FOV reduced by 25%)

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (!mc.options.getCameraType().isFirstPerson()) return;

        ItemStack main = mc.player.getMainHandItem();
        if (!(main.getItem() instanceof Ks23AnimatedItem)) return;

        boolean aiming = main.hasTag() && main.getTag().getBoolean(Ks23AnimatedItem.NBT_AIMING);
        if (!aiming) return;

        event.setFOV(event.getFOV() * AIM_FOV_MULT);
    }
}