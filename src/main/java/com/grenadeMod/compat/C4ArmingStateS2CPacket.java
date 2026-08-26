package com.grenadeMod.compat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record C4ArmingStateS2CPacket(boolean active, int dots) {
    public static void encode(C4ArmingStateS2CPacket message, FriendlyByteBuf buffer) {
        buffer.writeBoolean(message.active);
        buffer.writeByte(message.dots);
    }

    public static C4ArmingStateS2CPacket decode(FriendlyByteBuf buffer) {
        return new C4ArmingStateS2CPacket(buffer.readBoolean(), buffer.readByte());
    }

    public static void handle(C4ArmingStateS2CPacket message, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> C4ArmingState.update(message.active, message.dots)));
        context.get().setPacketHandled(true);
    }
}
