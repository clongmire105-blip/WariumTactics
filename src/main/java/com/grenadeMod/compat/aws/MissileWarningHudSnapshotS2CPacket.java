package com.grenadeMod.compat.aws;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record MissileWarningHudSnapshotS2CPacket(BlockPos controlPos, MissileWarningHudSnapshot snapshot) {
    public static void encode(MissileWarningHudSnapshotS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.controlPos == null ? BlockPos.ZERO : msg.controlPos);
        MissileWarningHudSnapshot s = msg.snapshot == null ? MissileWarningHudSnapshot.none() : msg.snapshot;
        buf.writeInt(s.urgency());
        buf.writeDouble(s.distance());
        buf.writeUtf(s.label() == null ? "" : s.label(), 64);
        buf.writeLong(s.lastSeenTick());
    }

    public static MissileWarningHudSnapshotS2CPacket decode(FriendlyByteBuf buf) {
        BlockPos controlPos = buf.readBlockPos();
        MissileWarningHudSnapshot snapshot = new MissileWarningHudSnapshot(
                buf.readInt(),
                buf.readDouble(),
                buf.readUtf(64),
                buf.readLong()
        );
        return new MissileWarningHudSnapshotS2CPacket(controlPos, snapshot);
    }

    public static void handle(MissileWarningHudSnapshotS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> MissileWarningHudClient.update(msg.controlPos, msg.snapshot)));
        ctx.get().setPacketHandled(true);
    }
}
