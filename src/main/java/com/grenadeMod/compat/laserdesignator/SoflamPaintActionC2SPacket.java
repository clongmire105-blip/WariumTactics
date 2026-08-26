package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: confirm or abort the SOFLAM point currently under the reticle. */
public final class SoflamPaintActionC2SPacket {
    public static void encode(SoflamPaintActionC2SPacket message, FriendlyByteBuf buffer) {
    }

    public static SoflamPaintActionC2SPacket decode(FriendlyByteBuf buffer) {
        return new SoflamPaintActionC2SPacket();
    }

    public static void handle(SoflamPaintActionC2SPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player != null) LaserDesignationServerEvents.confirmSoflamPointDesignation(player);
        });
        context.setPacketHandled(true);
    }
}
