package com.grenadeMod.compat.aws;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.mcreator.valkyrienwarium.entity.SeatEntityEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record RequestMissileWarningHudSnapshotC2SPacket(BlockPos controlPos) {
    public static void encode(RequestMissileWarningHudSnapshotC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.controlPos == null ? BlockPos.ZERO : msg.controlPos);
    }

    public static RequestMissileWarningHudSnapshotC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestMissileWarningHudSnapshotC2SPacket(buf.readBlockPos());
    }

    public static void handle(RequestMissileWarningHudSnapshotC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (!(player.level() instanceof ServerLevel level)) return;
            if (msg.controlPos == null || msg.controlPos.equals(BlockPos.ZERO)) return;
            if (!playerIsSeated(player)) return;

            MissileWarningHudSnapshot snapshot = MissileWarningHudService.buildForControl(level, msg.controlPos);
            ModNetworking.sendToPlayer(player, new MissileWarningHudSnapshotS2CPacket(msg.controlPos, snapshot));
        });
        context.setPacketHandled(true);
    }

    private static boolean playerIsSeated(ServerPlayer player) {
        Entity vehicle = player.getVehicle();
        return vehicle instanceof SeatEntityEntity;
    }
}
