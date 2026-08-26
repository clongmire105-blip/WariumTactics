package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class TvMissileStopS2CPacket {
    private final boolean disconnected;

    public TvMissileStopS2CPacket() {
        this(false);
    }

    public TvMissileStopS2CPacket(boolean disconnected) {
        this.disconnected = disconnected;
    }

    public static void encode(TvMissileStopS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.disconnected);
    }

    public static TvMissileStopS2CPacket decode(FriendlyByteBuf buf) {
        return new TvMissileStopS2CPacket(buf.readBoolean());
    }

    public static void handle(TvMissileStopS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    TvMissileClientState.stopViewing();
                    // The TV camera moves the client's chunk-cache center away from
                    // the player. Rebuild section render state after returning home so
                    // stale far-view sections cannot keep the local world invisible.
                    net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
                    if (minecraft.levelRenderer != null) {
                        minecraft.levelRenderer.allChanged();
                    }
                    if (msg.disconnected) {
                        TvMissileClientState.playDisconnectStatic();
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}
