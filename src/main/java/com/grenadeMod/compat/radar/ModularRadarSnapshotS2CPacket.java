package com.grenadeMod.compat.radar;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record ModularRadarSnapshotS2CPacket(ModularRadarSnapshot snapshot) {
    public static void encode(ModularRadarSnapshotS2CPacket msg, FriendlyByteBuf buf) {
        ModularRadarSnapshot.encode(msg.snapshot, buf);
    }

    public static ModularRadarSnapshotS2CPacket decode(FriendlyByteBuf buf) {
        return new ModularRadarSnapshotS2CPacket(ModularRadarSnapshot.decode(buf));
    }

    public static void handle(ModularRadarSnapshotS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ModularRadarMapClient.update(msg.snapshot)));
        context.setPacketHandled(true);
    }
}
