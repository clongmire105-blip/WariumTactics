package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public final class C4ServerEvents {
    private C4ServerEvents() {
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            C4Tracker.syncCount(player.serverLevel(), player.getUUID(), false);
        }
    }

    @SubscribeEvent
    public static void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            C4Tracker.destroyAll(player.serverLevel(), player.getUUID());
        }
        net.minecraft.world.entity.LivingEntity living = event.getEntity();
        if (living.level() instanceof net.minecraft.server.level.ServerLevel level) {
            C4Tracker.removeAttachedTo(level, living);
        }
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof net.minecraft.world.entity.LivingEntity living
                && event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            C4Tracker.registerAttachedEntity(level, living);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onC4EntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!event.getItemStack().is(C4Content.c4Item())
                || !(event.getTarget() instanceof net.minecraft.world.entity.LivingEntity target)
                || !C4ArmingManager.canAttachTo(target)) {
            return;
        }

        event.getEntity().startUsingItem(event.getHand());
        if (event.getEntity() instanceof ServerPlayer player) {
            C4ArmingManager.startEntity(player, target);
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }
}
