package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client->Server: update remote camera entity yaw/pitch so server teleports don't fight the client. */
public class RsCameraLookC2SPacket {
    private final float yaw;
    private final float pitch;

    public RsCameraLookC2SPacket(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static void encode(RsCameraLookC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.yaw);
        buf.writeFloat(msg.pitch);
    }

    public static RsCameraLookC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraLookC2SPacket(buf.readFloat(), buf.readFloat());
    }

    public static void handle(RsCameraLookC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            RsCameraViewState.Entry e = RsCameraViewState.get(sp);
            if (e == null) return;

            ServerLevel lvl = sp.server.getLevel(e.cameraDim());
            if (lvl == null) return;
            Entity camEnt = lvl.getEntity(e.cameraEntityId());
            if (camEnt instanceof RsRemoteCameraEntity rce) {
                rce.applyViewAngles(msg.yaw, msg.pitch);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
