package com.grenadeMod.compat.camera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CameraFovC2SPacket {
    private final int camId;
    private final float fov;

    public CameraFovC2SPacket(int camId, float fov) {
        this.camId = camId;
        this.fov = fov;
    }

    public static void encode(CameraFovC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.camId);
        buf.writeFloat(msg.fov);
    }

    public static CameraFovC2SPacket decode(FriendlyByteBuf buf) {
        return new CameraFovC2SPacket(buf.readInt(), buf.readFloat());
    }

    public static void handle(CameraFovC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            var e = sp.level().getEntity(msg.camId);
            int activeCamId = CameraViewState.getActiveCameraId(sp);
            if (e instanceof CameraEntity cam && activeCamId == cam.getId()) {
                cam.setCamFov(msg.fov);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
