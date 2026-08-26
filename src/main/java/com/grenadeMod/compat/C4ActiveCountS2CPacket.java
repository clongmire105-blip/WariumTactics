package com.grenadeMod.compat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server-authoritative active C4 count for the owner's HUD and detonator tooltip. */
public record C4ActiveCountS2CPacket(int activeCount, boolean announce) {
    public C4ActiveCountS2CPacket {
        activeCount = Math.max(0, Math.min(4, activeCount));
    }

    public C4ActiveCountS2CPacket(int activeCount) {
        this(activeCount, true);
    }

    public static void encode(C4ActiveCountS2CPacket message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.activeCount);
        buffer.writeBoolean(message.announce);
    }

    public static C4ActiveCountS2CPacket decode(FriendlyByteBuf buffer) {
        return new C4ActiveCountS2CPacket(buffer.readVarInt(), buffer.readBoolean());
    }

    public static void handle(C4ActiveCountS2CPacket message, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    C4ActiveCountState.update(message.activeCount);
                    if (message.announce) {
                        C4ActiveCountClient.show();
                    }
                }));
        context.get().setPacketHandled(true);
    }
}
