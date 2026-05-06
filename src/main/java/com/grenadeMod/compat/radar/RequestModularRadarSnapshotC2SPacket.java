package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.mcreator.valkyrienwarium.entity.SeatEntityEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record RequestModularRadarSnapshotC2SPacket(BlockPos radarPos) {
    private static final double MAX_UPDATE_DISTANCE_SQR = 48.0D * 48.0D;

    public static void encode(RequestModularRadarSnapshotC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.radarPos);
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
            if (msg.radarPos == null || !level.isLoaded(msg.radarPos)) return;
            if (player.distanceToSqr(msg.radarPos.getX() + 0.5D, msg.radarPos.getY() + 0.5D, msg.radarPos.getZ() + 0.5D) > MAX_UPDATE_DISTANCE_SQR) {
                return;
            }

            int selectedSlot = readSelectedTarget(player.getVehicle());
            var snapshot = ModularRadarSnapshotBuilder.build(level, msg.radarPos, selectedSlot);
            ModNetworking.sendToPlayer(player, new ModularRadarSnapshotS2CPacket(snapshot));
        });
        context.setPacketHandled(true);
    }

    private static int readSelectedTarget(Entity vehicle) {
        if (!(vehicle instanceof SeatEntityEntity seat)) return 0;
        try {
            return Math.max(0, seat.getEntityData().get(SeatEntityEntity.DATA_SelectedTarget));
        } catch (Throwable ignored) {
            return 0;
        }
    }
}

