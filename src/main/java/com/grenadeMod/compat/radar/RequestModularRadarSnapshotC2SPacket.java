package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record RequestModularRadarSnapshotC2SPacket(BlockPos radarPos) {
    private static final double MAX_UPDATE_DISTANCE_SQR = 48.0D * 48.0D;

    public static void encode(RequestModularRadarSnapshotC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.radarPos == null ? BlockPos.ZERO : msg.radarPos);
    }

    public static RequestModularRadarSnapshotC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestModularRadarSnapshotC2SPacket(buf.readBlockPos());
    }

    public static void handle(RequestModularRadarSnapshotC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            if (msg.radarPos == null || msg.radarPos.equals(BlockPos.ZERO) || !level.isLoaded(msg.radarPos)) return;

            int selectedSlot = readSelectedTarget(player.getVehicle());
            BlockPos controlPos = RequestOpenModularRadarMapC2SPacket.resolveLinkedControlPos(player);
            boolean linkedSeatedRadar = controlPos != null
                    && ModularRadarSnapshotBuilder.isCachedModularRadarForControl(level, controlPos, msg.radarPos);

            // Modular radar cores on VS ships may be in shipyard coordinates while the
            // seated player is in world coordinates. Direct distance checks can fail
            // there, so skip them only when this radar is the player's linked seated radar.
            if (!linkedSeatedRadar
                    && player.distanceToSqr(msg.radarPos.getX() + 0.5D, msg.radarPos.getY() + 0.5D, msg.radarPos.getZ() + 0.5D) > MAX_UPDATE_DISTANCE_SQR) {
                return;
            }

            var snapshot = ModularRadarSnapshotBuilder.build(level, msg.radarPos, selectedSlot);
            ModNetworking.sendToPlayer(player, new ModularRadarSnapshotS2CPacket(snapshot));
        });
        context.setPacketHandled(true);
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
