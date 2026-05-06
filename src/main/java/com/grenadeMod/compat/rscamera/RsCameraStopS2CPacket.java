package com.grenadeMod.compat.rscamera;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class RsCameraStopS2CPacket {
    private final boolean disconnected;

    public RsCameraStopS2CPacket() {
        this(false);
    }

    public RsCameraStopS2CPacket(boolean disconnected) {
        this.disconnected = disconnected;
    }

    public static void encode(RsCameraStopS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.disconnected);
    }

    public static RsCameraStopS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraStopS2CPacket(buf.readBoolean());
    }

    public static void handle(RsCameraStopS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> {
                        com.grenadeMod.compat.weapon.WeaponClientState.clear();
                        RsCameraClientState.stopViewing();

                        if (msg.disconnected) {
                            var mc = net.minecraft.client.Minecraft.getInstance();
                            if (mc != null && mc.player != null) {
                                mc.player.displayClientMessage(
                                        Component.literal("DISCONNECTED!").withStyle(ChatFormatting.RED),
                                        true
                                );
                            }
                        }
                    });
        });
        ctx.get().setPacketHandled(true);
    }
}
