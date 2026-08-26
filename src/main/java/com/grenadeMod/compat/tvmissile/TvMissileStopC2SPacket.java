package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class TvMissileStopC2SPacket {
    private final boolean abort;

    public TvMissileStopC2SPacket() {
        this(false);
    }

    public TvMissileStopC2SPacket(boolean abort) {
        this.abort = abort;
    }

    public static void encode(TvMissileStopC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.abort);
    }

    public static TvMissileStopC2SPacket decode(FriendlyByteBuf buf) {
        return new TvMissileStopC2SPacket(buf.readBoolean());
    }

    public static void handle(TvMissileStopC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            if (msg.abort) {
                TvMissileViewState.abort(player);
            } else {
                TvMissileViewState.stop(player, true, false);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
