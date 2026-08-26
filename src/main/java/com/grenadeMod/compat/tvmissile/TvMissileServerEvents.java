package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.grenadeMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public final class TvMissileServerEvents {
    private TvMissileServerEvents() {}

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (event.player instanceof ServerPlayer player) {
            TvMissileViewState.validate(player);
            TvMissileViewState.processLocalChunkRestore(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TvMissileViewState.clearLocalChunkRestore(player);
            TvMissileViewState.stop(player, true, true);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            TvMissileViewState.clearLocalChunkRestore(player);
            TvMissileViewState.stop(player, true, true);
        }
    }
}
