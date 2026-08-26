package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record LaserDesignationStatusS2CPacket(int state, int progressTicks, int requiredTicks, int cooldownTicks, String shipName) {
    public static final int CLEAR = 0;
    public static final int SEARCHING = 1;
    public static final int PAINTING = 2;
    public static final int PAINTED = 3;
    public static final int LOST = 4;
    public static final int COOLDOWN = 5;

    public static void encode(LaserDesignationStatusS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.state);
        buf.writeInt(msg.progressTicks);
        buf.writeInt(msg.requiredTicks);
        buf.writeInt(msg.cooldownTicks);
        buf.writeUtf(msg.shipName == null ? "" : msg.shipName, 96);
    }

    public static LaserDesignationStatusS2CPacket decode(FriendlyByteBuf buf) {
        return new LaserDesignationStatusS2CPacket(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(96));
    }

    public static void handle(LaserDesignationStatusS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> LaserDesignationHudClient.updateStatus(msg)));
        ctx.get().setPacketHandled(true);
    }
}
