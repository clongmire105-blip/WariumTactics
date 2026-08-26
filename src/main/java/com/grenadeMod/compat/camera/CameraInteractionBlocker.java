package com.grenadeMod.compat.camera;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.rscamera.CameraControlCardItem;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.tvmissile.TvMissileViewState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Server-side guardrail: while a player is viewing a camera POV, they should not be able to
 * break/place blocks or interact with the world.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CameraInteractionBlocker {
    private CameraInteractionBlocker() {}

    private static boolean viewing(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        return RsCameraViewState.isViewing(serverPlayer)
                || TvMissileViewState.get(serverPlayer) != null;
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem e) {
        // The control card's second use is the authoritative remote-camera exit path.
        // Do not let the general camera interaction guard swallow it.
        if (e.getEntity() instanceof ServerPlayer serverPlayer
                && RsCameraViewState.isViewing(serverPlayer)
                && e.getItemStack().getItem() instanceof CameraControlCardItem) {
            return;
        }
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract e) {
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific e) {
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent e) {
        if (viewing(e.getEntity())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (viewing(e.getPlayer())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        Entity ent = e.getEntity();
        if (ent instanceof Player p && viewing(p)) {
            e.setCanceled(true);
        }
    }
}
