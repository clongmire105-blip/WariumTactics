package com.grenadeMod.compat.camera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class StopViewingC2SPacket {
    public StopViewingC2SPacket() {}

    public static void encode(StopViewingC2SPacket msg, FriendlyByteBuf buf) {}
    public static StopViewingC2SPacket decode(FriendlyByteBuf buf) { return new StopViewingC2SPacket(); }

    public static void handle(StopViewingC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            int activeCamId = CameraViewState.getActiveCameraId(sp);
            if (activeCamId != -1) {
                Entity e = sp.serverLevel().getEntity(activeCamId);
                if (e instanceof CameraEntity cam) {
                    cam.discard();
                }
            }

            // Always reset only the POV target on the client; do not dismount/teleport the player.
            ModNetworking.sendCameraViewTo(sp, sp.getId());

            CameraViewState.setViewing(sp, false);
            CameraViewState.setRestoreOnExit(sp, false);
            CameraViewState.clearReturn(sp);
            CameraViewState.clearActiveCameraId(sp);
        });
        ctx.get().setPacketHandled(true);
    }
}
