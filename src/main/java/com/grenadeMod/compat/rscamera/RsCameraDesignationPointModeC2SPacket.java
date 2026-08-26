package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: switch the experimental RS camera designation point mode. */
public class RsCameraDesignationPointModeC2SPacket {
    public RsCameraDesignationPointModeC2SPacket() {
    }

    public static void encode(RsCameraDesignationPointModeC2SPacket msg, FriendlyByteBuf buf) {
    }

    public static RsCameraDesignationPointModeC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraDesignationPointModeC2SPacket();
    }

    public static void handle(RsCameraDesignationPointModeC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                LaserDesignationServerEvents.cycleCameraPointDesignationMode(player);
            }
        });
        context.setPacketHandled(true);
    }
}
