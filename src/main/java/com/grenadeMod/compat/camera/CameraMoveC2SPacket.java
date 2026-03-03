package com.grenadeMod.compat.camera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client -> Server movement input for a possessed CameraEntity.
 *
 * The client sends a small motion vector in camera-local space.
 * The server applies it as a position delta to keep multiplayer authoritative.
 */
public class CameraMoveC2SPacket {
    private final int camId;
    private final float dx;
    private final float dy;
    private final float dz;

    public CameraMoveC2SPacket(int camId, float dx, float dy, float dz) {
        this.camId = camId;
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public static void encode(CameraMoveC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.camId);
        buf.writeFloat(msg.dx);
        buf.writeFloat(msg.dy);
        buf.writeFloat(msg.dz);
    }

    public static CameraMoveC2SPacket decode(FriendlyByteBuf buf) {
        return new CameraMoveC2SPacket(buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    public static void handle(CameraMoveC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            var e = sp.level().getEntity(msg.camId);
            if (!(e instanceof CameraEntity cam)) return;
            int activeCamId = CameraViewState.getActiveCameraId(sp);
            if (activeCamId != cam.getId()) return;

            // Apply small world-space position delta
            Vec3 delta = new Vec3(msg.dx, msg.dy, msg.dz);
            cam.setPos(cam.getX() + delta.x, cam.getY() + delta.y, cam.getZ() + delta.z);
        });
        ctx.get().setPacketHandled(true);
    }
}
