package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RsCameraStartS2CPacket {
    public final long anchorPos;

    public RsCameraStartS2CPacket(BlockPos pos) {
        this.anchorPos = pos == null ? 0L : pos.asLong();
    }

    public RsCameraStartS2CPacket(long anchorPos) {
        this.anchorPos = anchorPos;
    }

    public static void encode(RsCameraStartS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.anchorPos);
    }

    public static RsCameraStartS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraStartS2CPacket(buf.readLong());
    }

    public static void handle(RsCameraStartS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> RsCameraClientState.startViewing(BlockPos.of(msg.anchorPos)));
        });
        ctx.get().setPacketHandled(true);
    }
}
