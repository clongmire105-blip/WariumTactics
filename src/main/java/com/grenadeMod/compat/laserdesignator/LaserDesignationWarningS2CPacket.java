package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LaserDesignationWarningS2CPacket(int state, int displayTicks, String sourceName) {
    public static final int CLEAR = 0;
    public static final int BEING_PAINTED = 1;
    public static final int PAINT_LOCKED = 2;
    public static final int LOST = 3;

    public static void encode(LaserDesignationWarningS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.state);
        buf.writeInt(msg.displayTicks);
        buf.writeUtf(msg.sourceName == null ? "" : msg.sourceName, 96);
    }

    public static LaserDesignationWarningS2CPacket decode(FriendlyByteBuf buf) {
        return new LaserDesignationWarningS2CPacket(buf.readInt(), buf.readInt(), buf.readUtf(96));
    }

    public static void handle(LaserDesignationWarningS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> LaserDesignationHudClient.updateWarning(msg)));
        ctx.get().setPacketHandled(true);
    }
}
