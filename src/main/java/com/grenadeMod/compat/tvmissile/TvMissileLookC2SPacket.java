package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class TvMissileLookC2SPacket {
    private final float yaw;
    private final float pitch;

    public TvMissileLookC2SPacket(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static void encode(TvMissileLookC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
    }

    public static TvMissileLookC2SPacket decode(FriendlyByteBuf buf) {
        return new TvMissileLookC2SPacket(buf.readFloat(), buf.readFloat());
    }

    public static void handle(TvMissileLookC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            TvMissileViewState.Entry entry = TvMissileViewState.get(player);
            if (entry == null) return;
            ServerLevel level = player.server.getLevel(entry.dimension());
            if (level == null) return;
            Entity entity = level.getEntity(entry.missileEntityId());
            if (entity instanceof TvGuidedOrdnanceEntity ordnance) {
                ordnance.setDesiredView(msg.yaw, msg.pitch);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
