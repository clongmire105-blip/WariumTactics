package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class MissileControlC2SPacket {
    private final int missileId;
    private final float yaw;
    private final float pitch;
    private final boolean detonate;
    private final float fov;

    public MissileControlC2SPacket(int missileId, float yaw, float pitch, boolean detonate, float fov) {
        this.missileId = missileId;
        this.yaw = yaw;
        this.pitch = pitch;
        this.detonate = detonate;
        this.fov = fov;
    }

    public static void encode(MissileControlC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.missileId);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeBoolean(msg.detonate);
        buf.writeFloat(msg.fov);
    }

    public static MissileControlC2SPacket decode(FriendlyByteBuf buf) {
        return new MissileControlC2SPacket(buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readFloat());
    }

    public static void handle(MissileControlC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            var e = sp.level().getEntity(msg.missileId);
            if (!(e instanceof TvMissileEntity missile)) return;

            if (sp.getCamera() != missile) return;

            missile.applyLook(msg.yaw, msg.pitch);
            missile.setMissileFov(msg.fov);

            if (msg.detonate) missile.detonate();
        });
        ctx.get().setPacketHandled(true);
    }
}
