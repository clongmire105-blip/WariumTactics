package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record RequestSmallRadarHudSnapshotC2SPacket(BlockPos controlPos) {
    public static void encode(RequestSmallRadarHudSnapshotC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.controlPos == null ? BlockPos.ZERO : msg.controlPos);
    }

    public static RequestSmallRadarHudSnapshotC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestSmallRadarHudSnapshotC2SPacket(buf.readBlockPos());
    }

    public static void handle(RequestSmallRadarHudSnapshotC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            if (msg.controlPos == null || msg.controlPos.equals(BlockPos.ZERO)) return;

            // The client only sends this request while the normal WariumVS pilot HUD is active.
            // Do not require the seat entity to duplicate the exact ControlX/Y/Z NBT here: some
            // WariumVS seats expose the active control node to the client HUD path but not through
            // server-side persistent data in the same way. Requiring that exact seat NBT made the
            // minimap silently fail even when the player was correctly seated and the radar was linked.
            if (!playerIsSeated(player)) return;

            int selectedSlot = readSelectedTarget(player.getVehicle());
            ModularRadarSnapshot snapshot = ModularRadarSnapshotBuilder.buildSmallRadarForControl(level, msg.controlPos, selectedSlot, player);
            ModNetworking.sendToPlayer(player, new SmallRadarHudSnapshotS2CPacket(msg.controlPos, snapshot));
        });
        context.setPacketHandled(true);
    }

    private static boolean playerIsSeated(ServerPlayer player) {
        Entity vehicle = player.getVehicle();
        if (vehicle == null) return false;
        String name = vehicle.getClass().getName();
        return name.endsWith("SeatEntityEntity") || name.contains("valkyrienwarium") && name.toLowerCase(java.util.Locale.ROOT).contains("seat");
    }

    private static int readSelectedTarget(Entity vehicle) {
        if (vehicle == null) return 0;
        try {
            Class<?> seatClass = Class.forName("net.mcreator.valkyrienwarium.entity.SeatEntityEntity");
            Object accessor = seatClass.getField("DATA_SelectedTarget").get(null);
            if (accessor instanceof net.minecraft.network.syncher.EntityDataAccessor<?> dataAccessor) {
                @SuppressWarnings("unchecked")
                net.minecraft.network.syncher.EntityDataAccessor<Integer> intAccessor = (net.minecraft.network.syncher.EntityDataAccessor<Integer>) dataAccessor;
                return Math.max(0, vehicle.getEntityData().get(intAccessor));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
