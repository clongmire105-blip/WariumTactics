package com.grenadeMod.compat.camera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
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

            // Remote Sight must never dismount the player or teleport them.
            // Exiting view only resets the POV back to the player.

            if (sp.getCamera() instanceof CameraEntity cam) {
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
                // Clean up the spawned camera entity if you want:
                cam.discard();

                CameraViewState.setViewing(sp, false);
                CameraViewState.setRestoreOnExit(sp, false);
                CameraViewState.clearReturn(sp);
                return;
            }


        });
        ctx.get().setPacketHandled(true);
    }
}
