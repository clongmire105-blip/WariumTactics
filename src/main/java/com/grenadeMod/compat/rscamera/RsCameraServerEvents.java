package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side guardrails: keep player seated and block dismount while viewing. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class RsCameraServerEvents {

    private static int getNoDismountTicks(ServerPlayer sp) {
        return sp.getPersistentData().getInt(RsCameraViewState.NBT_NO_DISMOUNT_TICKS);
    }

    private static void setNoDismountTicks(ServerPlayer sp, int ticks) {
        if (ticks <= 0) sp.getPersistentData().remove(RsCameraViewState.NBT_NO_DISMOUNT_TICKS);
        else sp.getPersistentData().putInt(RsCameraViewState.NBT_NO_DISMOUNT_TICKS, ticks);
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent e) {
        if (!(e.getEntityMounting() instanceof ServerPlayer sp)) return;
        if (!e.isDismounting()) return;
        // Hard block dismount while viewing OR during post-exit grace window.
        if (RsCameraViewState.isViewing(sp) || getNoDismountTicks(sp) > 0) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (!(e.player instanceof ServerPlayer sp)) return;

        // Tick down grace window.
        int nd = getNoDismountTicks(sp);
        if (nd > 0) setNoDismountTicks(sp, nd - 1);

        if (!RsCameraViewState.isViewing(sp)) return;

        RsCameraViewState.Entry entry = RsCameraViewState.get(sp);
        if (entry == null) return;

        // If the player got dismounted anyway (desync or other mods), remount.
        Entity vehicle = sp.level().getEntity(entry.vehicleId());
        if (vehicle != null && sp.getVehicle() == null) {
            sp.startRiding(vehicle, true);
        }

        // If vehicle vanished, stop viewing.
        if (vehicle == null) {
            RsCameraViewState.stopViewing(sp);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        RsCameraViewState.stopViewingSilently(sp);
        setNoDismountTicks(sp, 0);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        RsCameraViewState.stopViewingSilently(sp);
        setNoDismountTicks(sp, 0);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        RsCameraViewState.stopViewingSilently(sp);
        setNoDismountTicks(sp, 0);
    }

    @SubscribeEvent
    public static void onLogout(PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        RsCameraViewState.stopViewingSilently(sp);
        setNoDismountTicks(sp, 0);
    }

    @SubscribeEvent
    public static void onDimChange(PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        RsCameraViewState.stopViewingSilently(sp);
        setNoDismountTicks(sp, 0);
    }
}
