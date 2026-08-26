package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client->Server: request to stop viewing (used when right-click item use is swallowed while camera entity is active). */
public class RsCameraStopC2SPacket {

    public RsCameraStopC2SPacket() {}

    public static void encode(RsCameraStopC2SPacket msg, FriendlyByteBuf buf) {}

    public static RsCameraStopC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraStopC2SPacket();
    }

    public static void handle(RsCameraStopC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            RsCameraViewState.Entry entry = RsCameraViewState.get(sp);
            if (entry != null) {
                com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents.forceCameraDesignationLost(sp, true);

                // Reset any camera-linked weapons back to neutral when the viewer exits.
                try {
                    var lvl = sp.server.getLevel(entry.cameraDim());
                    if (lvl != null) {
                        RsCameraWeaponAimBridge.applyNeutral(lvl, entry.cameraPos());
                    }
                } catch (Throwable ignored) {}

                // Reset server-side stored offsets.
                RsCameraAimState.clear(sp.getUUID());

                // Reset the remote camera entity angles so next entry starts centered.
                try {
                    var lvl = sp.server.getLevel(entry.cameraDim());
                    if (lvl != null) {
                        var camEnt = lvl.getEntity(entry.cameraEntityId());
                        if (camEnt instanceof RsRemoteCameraEntity rce) {
                            // Base yaw = camera block facing in shipyard coords; pitch = 0.
                            float baseYaw = 0.0f;
                            try {
                                var st = lvl.getBlockState(entry.cameraPos());
                                if (st != null && st.hasProperty(RsCameraBlock.FACING)) {
                                    baseYaw = st.getValue(RsCameraBlock.FACING).toYRot();
                                }
                            } catch (Throwable ignored2) {}
                            rce.applyViewAngles(baseYaw, 0.0f);
                        }
                    }
                } catch (Throwable ignored) {}
            }

            if (RsCameraViewState.isViewing(sp)) RsCameraViewState.stopViewing(sp);
        });
        ctx.get().setPacketHandled(true);
    }
}
