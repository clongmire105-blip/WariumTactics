package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> Client: update HUD config for the currently-viewed RS camera (ship-safe). */
public class RsCameraHudUpdateS2CPacket {
    public final int hudColorArgb;
    public final boolean hudEnabled;
    public final boolean nightVision;

    public RsCameraHudUpdateS2CPacket(int hudColorArgb, boolean hudEnabled, boolean nightVision) {
        this.hudColorArgb = hudColorArgb;
        this.hudEnabled = hudEnabled;
        this.nightVision = nightVision;
    }

    public static void encode(RsCameraHudUpdateS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.hudColorArgb);
        buf.writeBoolean(msg.hudEnabled);
        buf.writeBoolean(msg.nightVision);
    }

    public static RsCameraHudUpdateS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraHudUpdateS2CPacket(buf.readInt(), buf.readBoolean(), buf.readBoolean());
    }

    public static void handle(RsCameraHudUpdateS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    if (RsCameraClientState.isViewing()) {
                        RsCameraClientState.setHudConfig(msg.hudColorArgb, msg.hudEnabled);
                        RsCameraClientState.setNightVisionEnabled(msg.nightVision);
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}
