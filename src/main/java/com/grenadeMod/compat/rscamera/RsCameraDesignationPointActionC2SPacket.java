package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: confirm or abort the experimental RS camera point designation. */
public class RsCameraDesignationPointActionC2SPacket {
    public RsCameraDesignationPointActionC2SPacket() {
    }

    public static void encode(RsCameraDesignationPointActionC2SPacket msg, FriendlyByteBuf buf) {
    }

    public static RsCameraDesignationPointActionC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraDesignationPointActionC2SPacket();
    }

    public static void handle(RsCameraDesignationPointActionC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) {
                LaserDesignationServerEvents.confirmCameraPointDesignation(player);
            }
        });
        context.setPacketHandled(true);
    }
}
