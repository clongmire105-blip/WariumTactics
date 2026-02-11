package com.grenadeMod.compat.camera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.tvmissile.TvMissileEntity;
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

            // Only restore if we are (or were) in camera viewing mode.
            boolean restorePosOnExit = CameraViewState.isViewing(sp);

            // If the player is sitting on our invisible seat, dismount and remove it.
            if (sp.getVehicle() instanceof CameraSeatEntity seat) {
                sp.stopRiding();
                seat.discard();
            }

            if (sp.getCamera() instanceof CameraEntity cam) {
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
                // Clean up the spawned camera entity if you want:
                cam.discard();

                // Restore original entry position and clear viewing state.
                if (restorePosOnExit) {
                    CameraViewState.restoreReturn(sp);
                    CameraViewState.clearReturn(sp);
                    CameraViewState.setViewing(sp, false);
                }
                return;
            }

            if (sp.getCamera() instanceof TvMissileEntity missile) {
                // Abort -> detonate
                missile.detonate();
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());

                if (restorePosOnExit) {
                    CameraViewState.restoreReturn(sp);
                    CameraViewState.clearReturn(sp);
                    CameraViewState.setViewing(sp, false);
                }
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
