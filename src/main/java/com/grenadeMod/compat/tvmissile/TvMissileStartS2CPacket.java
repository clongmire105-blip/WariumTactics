package com.grenadeMod.compat.tvmissile;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class TvMissileStartS2CPacket {
    public final int missileEntityId;
    public final int cameraEntityId;
    public final float yaw;
    public final float pitch;
    public final boolean showsFuel;
    /**
     * When TV ordnance is launched while the controller is riding a VS ship/seat,
     * the real invisible camera entity can be transformed/tracked relative to the
     * seat ship instead of the missile. In that case the client must render from a
     * local pose-driven proxy using the server-authoritative missile camera pose.
     */
    public final boolean forceServerPoseCamera;

    public TvMissileStartS2CPacket(int missileEntityId, int cameraEntityId, float yaw, float pitch) {
        this(missileEntityId, cameraEntityId, yaw, pitch, false, true);
    }

    public TvMissileStartS2CPacket(int missileEntityId, int cameraEntityId, float yaw, float pitch, boolean forceServerPoseCamera) {
        this(missileEntityId, cameraEntityId, yaw, pitch, forceServerPoseCamera, true);
    }

    public TvMissileStartS2CPacket(int missileEntityId, int cameraEntityId, float yaw, float pitch,
                                   boolean forceServerPoseCamera, boolean showsFuel) {
        this.missileEntityId = missileEntityId;
        this.cameraEntityId = cameraEntityId;
        this.yaw = yaw;
        this.pitch = pitch;
        this.forceServerPoseCamera = forceServerPoseCamera;
        this.showsFuel = showsFuel;
    }

    public static void encode(TvMissileStartS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.missileEntityId);
        buf.writeInt(msg.cameraEntityId);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
        buf.writeBoolean(msg.forceServerPoseCamera);
        buf.writeBoolean(msg.showsFuel);
    }

    public static TvMissileStartS2CPacket decode(FriendlyByteBuf buf) {
        int missileEntityId = buf.readInt();
        int cameraEntityId = buf.readInt();
        float yaw = buf.readFloat();
        float pitch = buf.readFloat();
        boolean forceServerPoseCamera = buf.readBoolean();
        boolean showsFuel = buf.readBoolean();
        return new TvMissileStartS2CPacket(missileEntityId, cameraEntityId, yaw, pitch, forceServerPoseCamera, showsFuel);
    }

    public static void handle(TvMissileStartS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> TvMissileClientState.startViewing(msg.missileEntityId, msg.cameraEntityId, msg.yaw, msg.pitch,
                        msg.forceServerPoseCamera, msg.showsFuel)));
        ctx.get().setPacketHandled(true);
    }
}
