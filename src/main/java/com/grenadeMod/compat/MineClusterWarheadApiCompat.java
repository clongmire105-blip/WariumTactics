
package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import com.wariumapi.WariumApi;
import com.wariumapi.event.WariumApiReadyEvent;
import com.wariumapi.munitions.MunitionKind;
import com.wariumapi.munitions.WarheadFlag;
import com.wariumapi.munitions.profile.MunitionProfile;
import com.wariumapi.munitions.profile.WarheadProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumSet;
import java.util.Map;

/**
 * Hard compile-time Warium API registration for the custom mine-cluster ordinance head.
 * This intentionally avoids reflection.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MineClusterWarheadApiCompat {

    public static final ResourceLocation MINE_CLUSTER_WARHEAD_ID =
            new ResourceLocation(grenadeMod.MODID, "mine_cluster_warhead");

    public static final ResourceLocation MINE_CLUSTER_MUNITION_ID =
            new ResourceLocation(grenadeMod.MODID, "mine_cluster_submunition");

    private static boolean registered;

    private MineClusterWarheadApiCompat() {}

    @SubscribeEvent
    public static void onWariumApiReady(WariumApiReadyEvent event) {
        if (registered) return;
        registered = true;

        WariumApi.get().munitions().ifPresent(service -> {
            service.registerWarhead(
                    MINE_CLUSTER_WARHEAD_ID,
                    new WarheadProfile(
                            1.0D,
                            0.0D,
                            0.0D,
                            EnumSet.of(WarheadFlag.CLUSTER),
                            Map.of("submunitions", 4.0D, "places_mines", 1.0D)
                    )
            );

            service.registerMunition(
                    MINE_CLUSTER_MUNITION_ID,
                    new MunitionProfile(
                            MunitionKind.BOMB,
                            1.0D,
                            0.01D,
                            MINE_CLUSTER_WARHEAD_ID,
                            java.util.EnumSet.noneOf(com.wariumapi.munitions.MunitionFlag.class),
                            Map.of("split_time_ticks", 30.0D, "submunitions", 4.0D)
                    )
            );

            service.bindMunition(MINE_CLUSTER_MUNITION_ID, MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_ITEM.get());
        });
    }
}
