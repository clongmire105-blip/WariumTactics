package com.grenadeMod.compat.radar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record SmallRadarHudSnapshotS2CPacket(BlockPos controlPos, ModularRadarSnapshot snapshot) {
    public static void encode(SmallRadarHudSnapshotS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.controlPos == null ? BlockPos.ZERO : msg.controlPos);
        ModularRadarSnapshot.encode(msg.snapshot == null ? ModularRadarSnapshot.empty(null) : msg.snapshot, buf);
    }

    public static SmallRadarHudSnapshotS2CPacket decode(FriendlyByteBuf buf) {
        return new SmallRadarHudSnapshotS2CPacket(buf.readBlockPos(), ModularRadarSnapshot.decode(buf));
    }

    public static void handle(SmallRadarHudSnapshotS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> SmallRadarHudClient.update(msg.controlPos, msg.snapshot)));
        context.setPacketHandled(true);
    }
}
