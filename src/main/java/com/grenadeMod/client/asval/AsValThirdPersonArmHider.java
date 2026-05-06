package com.grenadeMod.client.asval;

import com.grenadeMod.grenadeMod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Intentionally left as a no-op.
 *
 * Earlier AS VAL patches tried to suppress the vanilla player arms in third person so the
 * item's fake arm cubes could be shown. That is not how Warium's normal gun pipeline behaves,
 * and it produces broken third-person visuals for this weapon.
 *
 * Keeping the subscriber class here lets users safely overwrite any previous version of this
 * file without having to manually delete it from their project.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AsValThirdPersonArmHider {
    private AsValThirdPersonArmHider() {}

    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        // no-op on purpose
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        // no-op on purpose
    }
}
