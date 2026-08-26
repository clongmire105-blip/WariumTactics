package com.grenadeMod.compat.radar;

import com.grenadeMod.grenadeMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MountedRadarTrackingEvents {
    private MountedRadarTrackingEvents() {}

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level) {
            ModularRadarSnapshotBuilder.tickMountedRadarLocks(level);
        }
    }
}
