package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ModularRadarMapFeature {
    private ModularRadarMapFeature() {}

    private static final double MAX_OPEN_DISTANCE_SQR = 8.0D * 8.0D;

    /**
     * Shift-right-click a linked small radar to toggle only the WariumTactics NOSE RADAR HUD panel.
     * This does not change WariumVS radar detection logic; it only controls whether the pilot HUD
     * draws the non-blocking radar scope. The toggle is stored on the radar block entity itself,
     * so it works on VS shipyard-grid blocks and normal world blocks.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onShiftRightClickSmallRadar(PlayerInteractEvent.RightClickBlock event) {
        Level rawLevel = event.getLevel();
        if (rawLevel.isClientSide) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) return;
        if (!(rawLevel instanceof ServerLevel level)) return;

        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!ModularRadarSnapshotBuilder.isSmallRadar(state)) return;

        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!held.isEmpty() && !isLikelyRadarConfigureTool(held)) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        boolean nowEnabled = !ModularRadarSnapshotBuilder.isNoseRadarHudEnabled(be.getPersistentData());
        BlockPos controlPos = ModularRadarSnapshotBuilder.setNoseRadarHudEnabled(level, pos, nowEnabled);

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        if (!nowEnabled && player instanceof ServerPlayer serverPlayer && controlPos != null) {
            ModNetworking.sendToPlayer(serverPlayer, new SmallRadarHudSnapshotS2CPacket(controlPos, ModularRadarSnapshot.empty(controlPos)));
        }

        player.displayClientMessage(
                Component.literal(nowEnabled ? "NOSE RADAR HUD: ON" : "NOSE RADAR HUD: OFF"),
                true
        );
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickRadarCore(PlayerInteractEvent.RightClickBlock event) {
        Level rawLevel = event.getLevel();
        if (rawLevel.isClientSide) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Player player = event.getEntity();
        if (player.isShiftKeyDown()) return;
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (!(rawLevel instanceof ServerLevel level)) return;

        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!ModularRadarSnapshotBuilder.isModularRadarCore(state)) return;

        // Do not steal Warium/WariumVS linker/tool interactions. Empty hand opens the radar map reliably.
        if (isLikelyRadarLinkingTool(player.getItemInHand(InteractionHand.MAIN_HAND))) return;

        if (serverPlayer.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > MAX_OPEN_DISTANCE_SQR) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);

        ModularRadarSnapshot snapshot = ModularRadarSnapshotBuilder.build(level, pos);
        ModNetworking.sendToPlayer(serverPlayer, new OpenModularRadarMapS2CPacket(snapshot));
    }

    private static boolean isLikelyRadarConfigureTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return false;
        if (!"valkyrien_warium".equals(id.getNamespace()) && !"crusty_chunks".equals(id.getNamespace()) && !"wariumtactics".equals(id.getNamespace())) return false;
        String path = id.getPath();
        return path.contains("config") || path.contains("shifter") || path.contains("screwdriver") || path.contains("tool");
    }

    private static boolean isLikelyRadarLinkingTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return false;
        String namespace = id.getNamespace();
        String path = id.getPath();
        if (!"valkyrien_warium".equals(namespace) && !"crusty_chunks".equals(namespace) && !"wariumtactics".equals(namespace)) return false;
        return path.contains("linker")
                || path.contains("cable")
                || path.contains("screwdriver")
                || path.contains("shifter")
                || path.contains("multi")
                || path.contains("tool");
    }
}
