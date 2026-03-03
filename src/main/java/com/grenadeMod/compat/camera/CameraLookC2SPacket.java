package com.grenadeMod.compat.camera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CameraLookC2SPacket {
    private final int camId;
    private final float yaw;
    private final float pitch;

    public CameraLookC2SPacket(int camId, float yaw, float pitch) {
        this.camId = camId;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static void encode(CameraLookC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.camId);
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
    }

    public static CameraLookC2SPacket decode(FriendlyByteBuf buf) {
        return new CameraLookC2SPacket(buf.readInt(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(CameraLookC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            var e = sp.level().getEntity(msg.camId);
            int activeCamId = CameraViewState.getActiveCameraId(sp);
            if (e instanceof CameraEntity cam && activeCamId == cam.getId()) {
                cam.applyLook(msg.yaw, msg.pitch);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
