package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> Client: show a short-lived on-screen link feedback message (ship-safe, not actionbar-dependent). */
public class RsCameraLinkFeedbackS2CPacket {

    public final Component message;
    public final int ticks;

    public RsCameraLinkFeedbackS2CPacket(Component message, int ticks) {
        this.message = message == null ? Component.empty() : message;
        this.ticks = Math.max(1, ticks);
    }

    public static void encode(RsCameraLinkFeedbackS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeComponent(msg.message);
        buf.writeVarInt(msg.ticks);
    }

    public static RsCameraLinkFeedbackS2CPacket decode(FriendlyByteBuf buf) {
        Component c = buf.readComponent();
        int t = buf.readVarInt();
        return new RsCameraLinkFeedbackS2CPacket(c, t);
    }

    public static void handle(RsCameraLinkFeedbackS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> RsCameraLinkFeedbackClient.show(msg.message, msg.ticks));
        });
        ctx.get().setPacketHandled(true);
    }
}
