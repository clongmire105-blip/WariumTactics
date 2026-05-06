package com.grenadeMod.compat.radar;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record OpenModularRadarMapS2CPacket(ModularRadarSnapshot snapshot) {
    public static void encode(OpenModularRadarMapS2CPacket msg, FriendlyByteBuf buf) {
        ModularRadarSnapshot.encode(msg.snapshot, buf);
    }

    public static OpenModularRadarMapS2CPacket decode(FriendlyByteBuf buf) {
        return new OpenModularRadarMapS2CPacket(ModularRadarSnapshot.decode(buf));
    }

    public static void handle(OpenModularRadarMapS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ModularRadarMapClient.open(msg.snapshot)));
        context.setPacketHandled(true);
    }
}
