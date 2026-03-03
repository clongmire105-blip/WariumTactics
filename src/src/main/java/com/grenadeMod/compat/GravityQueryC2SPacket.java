package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client->Server: request current gravity value for the ship managing a rotor shaft pos. */
public class GravityQueryC2SPacket {
    public final BlockPos shaftPos;

    public GravityQueryC2SPacket(BlockPos shaftPos) {
        this.shaftPos = shaftPos;
    }

    public static void encode(GravityQueryC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.shaftPos);
    }

    public static GravityQueryC2SPacket decode(FriendlyByteBuf buf) {
        return new GravityQueryC2SPacket(buf.readBlockPos());
    }

    public static void handle(GravityQueryC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            double g = GravityShipApi.getShipGravityIfPossible(player.level(), msg.shaftPos);
            ModNetworking.sendToPlayer(player, new GravitySyncS2CPacket(msg.shaftPos, g));
        });
        ctx.get().setPacketHandled(true);
    }
}
