package com.grenadeMod.compat.radar;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record SetSmallRadarActiveC2SPacket(boolean active) {
    public static void encode(SetSmallRadarActiveC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.active);
    }

    public static SetSmallRadarActiveC2SPacket decode(FriendlyByteBuf buf) {
        return new SetSmallRadarActiveC2SPacket(buf.readBoolean());
    }

    public static void handle(SetSmallRadarActiveC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            setForPlayer(player, msg.active);
        });
        context.setPacketHandled(true);
    }

    public static void setForPlayer(ServerPlayer player, boolean active) {
        // No-op by design. WariumVS owns radar power/cycle behavior.
    }
}
