package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server-authoritative TV camera pose. This keeps TV view alive even when the
 * invisible camera entity is chunkloaded server-side but no longer tracked by
 * the controlling client due vanilla entity tracking range.
 */
public class TvMissilePoseS2CPacket {
    public final int missileEntityId;
    public final int cameraEntityId;
    public final double x;
    public final double y;
    public final double z;
    public final float yaw;
    public final float pitch;
    public final int fuelPercent;

    public TvMissilePoseS2CPacket(int missileEntityId, int cameraEntityId, double x, double y, double z, float yaw, float pitch, int fuelPercent) {
        this.missileEntityId = missileEntityId;
        this.cameraEntityId = cameraEntityId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.fuelPercent = fuelPercent;
    }

    public static void encode(TvMissilePoseS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.missileEntityId);
        buf.writeInt(msg.cameraEntityId);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeVarInt(msg.fuelPercent);
    }

    public static TvMissilePoseS2CPacket decode(FriendlyByteBuf buf) {
        return new TvMissilePoseS2CPacket(
                buf.readInt(),
                buf.readInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt()
        );
    }

    public static void handle(TvMissilePoseS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> TvMissileClientState.applyServerPose(
                        msg.missileEntityId,
                        msg.cameraEntityId,
                        msg.x,
                        msg.y,
                        msg.z,
                        msg.yaw,
                        msg.pitch,
                        msg.fuelPercent
                )));
        ctx.get().setPacketHandled(true);
    }
}
