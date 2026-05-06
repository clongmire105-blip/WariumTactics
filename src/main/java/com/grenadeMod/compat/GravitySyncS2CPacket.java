package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server->Client: send current gravity value for a rotor shaft's managing ship. */
public class GravitySyncS2CPacket {
    public final BlockPos shaftPos;
    public final double gravity;

    public GravitySyncS2CPacket(BlockPos shaftPos, double gravity) {
        this.shaftPos = shaftPos;
        this.gravity = gravity;
    }

    public static void encode(GravitySyncS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.shaftPos);
        buf.writeDouble(msg.gravity);
    }

    public static GravitySyncS2CPacket decode(FriendlyByteBuf buf) {
        return new GravitySyncS2CPacket(buf.readBlockPos(), buf.readDouble());
    }

    public static void handle(GravitySyncS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    if (net.minecraft.client.Minecraft.getInstance() == null) return;
                    GravityConfigClient.onServerGravity(msg.shaftPos, msg.gravity);
                }));
        ctx.get().setPacketHandled(true);
    }
}
