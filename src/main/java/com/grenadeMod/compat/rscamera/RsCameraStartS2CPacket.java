package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> Client: begin RS camera viewing, providing the remote camera entity id, anchor block pos, and linked control node pos. */
public class RsCameraStartS2CPacket {
    public final int cameraEntityId;
    public final long anchorPos;
    public final long controlPos;
    public final int hudColorArgb;
    public final boolean hudEnabled;
    public final boolean nightVision;
    public final boolean laserDesignator;
    public final int laserFrequency;

    public RsCameraStartS2CPacket(int cameraEntityId, BlockPos anchorPos, BlockPos controlPos, int hudColorArgb, boolean hudEnabled, boolean nightVision,
                                  boolean laserDesignator, int laserFrequency) {
        this.cameraEntityId = cameraEntityId;
        this.anchorPos = anchorPos == null ? 0L : anchorPos.asLong();
        this.controlPos = controlPos == null ? 0L : controlPos.asLong();
        this.hudColorArgb = hudColorArgb;
        this.hudEnabled = hudEnabled;
        this.nightVision = nightVision;
        this.laserDesignator = laserDesignator;
        this.laserFrequency = laserFrequency;
    }

    public RsCameraStartS2CPacket(int cameraEntityId, long anchorPos, long controlPos, int hudColorArgb, boolean hudEnabled, boolean nightVision,
                                  boolean laserDesignator, int laserFrequency) {
        this.cameraEntityId = cameraEntityId;
        this.anchorPos = anchorPos;
        this.controlPos = controlPos;
        this.hudColorArgb = hudColorArgb;
        this.hudEnabled = hudEnabled;
        this.nightVision = nightVision;
        this.laserDesignator = laserDesignator;
        this.laserFrequency = laserFrequency;
    }

    public static void encode(RsCameraStartS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.cameraEntityId);
        buf.writeLong(msg.anchorPos);
        buf.writeLong(msg.controlPos);
        buf.writeInt(msg.hudColorArgb);
        buf.writeBoolean(msg.hudEnabled);
        buf.writeBoolean(msg.nightVision);
        buf.writeBoolean(msg.laserDesignator);
        buf.writeVarInt(msg.laserFrequency);
    }

    public static RsCameraStartS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraStartS2CPacket(
                buf.readInt(),
                buf.readLong(),
                buf.readLong(),
                buf.readInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt()
        );
    }

    public static void handle(RsCameraStartS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    com.grenadeMod.compat.weapon.WeaponClientState.clear();
                    RsCameraClientState.startViewing(
                            BlockPos.of(msg.anchorPos),
                            msg.cameraEntityId,
                            BlockPos.of(msg.controlPos),
                            msg.hudColorArgb,
                            msg.hudEnabled,
                            msg.nightVision,
                            msg.laserDesignator,
                            msg.laserFrequency
                    );
                }));
        ctx.get().setPacketHandled(true);
    }
}
