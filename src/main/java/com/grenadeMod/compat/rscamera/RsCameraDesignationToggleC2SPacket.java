package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: request RS camera laser designation mode on/off. */
public class RsCameraDesignationToggleC2SPacket {
    private final boolean enabled;

    public RsCameraDesignationToggleC2SPacket(boolean enabled) {
        this.enabled = enabled;
    }

    public static void encode(RsCameraDesignationToggleC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.enabled);
    }

    public static RsCameraDesignationToggleC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraDesignationToggleC2SPacket(buf.readBoolean());
    }

    public static void handle(RsCameraDesignationToggleC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            LaserDesignationServerEvents.setCameraDesignationMode(player, msg.enabled);
        });
        context.setPacketHandled(true);
    }
}
