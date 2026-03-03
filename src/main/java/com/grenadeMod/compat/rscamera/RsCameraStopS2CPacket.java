package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RsCameraStopS2CPacket {
    public RsCameraStopS2CPacket() {}

    public static void encode(RsCameraStopS2CPacket msg, FriendlyByteBuf buf) {}

    public static RsCameraStopS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraStopS2CPacket();
    }

    public static void handle(RsCameraStopS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> RsCameraClientState.stopViewing());
        });
        ctx.get().setPacketHandled(true);
    }
}
