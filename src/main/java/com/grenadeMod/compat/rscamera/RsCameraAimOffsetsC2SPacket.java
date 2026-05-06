package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> Server: send camera yaw/pitch OFFSETS (avionics convention) for driving camera-aim-linked weapons. */
public class RsCameraAimOffsetsC2SPacket {

    private final float yawOffset;
    private final float pitchOffset;

    public RsCameraAimOffsetsC2SPacket(float yawOffset, float pitchOffset) {
        this.yawOffset = yawOffset;
        this.pitchOffset = pitchOffset;
    }

    public static void encode(RsCameraAimOffsetsC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.yawOffset);
        buf.writeFloat(msg.pitchOffset);
    }

    public static RsCameraAimOffsetsC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraAimOffsetsC2SPacket(buf.readFloat(), buf.readFloat());
    }

    public static void handle(RsCameraAimOffsetsC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            if (!RsCameraViewState.isViewing(sp)) return;

            // Update server-side aim offsets.
            RsCameraAimState.setOffsets(sp.getUUID(), msg.yawOffset, msg.pitchOffset);

            // IMPORTANT: Apply immediately to all camera-linked weapons for this camera.
            // This eliminates a 1-tick window where a weapon could fire using stale (often zero)
            // aim values if its fire script runs before our end-of-tick bridge update.
            RsCameraViewState.Entry entry = RsCameraViewState.get(sp);
            if (entry == null) return;
            try {
                if (sp.server == null) return;
                net.minecraft.server.level.ServerLevel sl = sp.server.getLevel(entry.cameraDim());
                if (sl != null) {
                    RsCameraWeaponAimBridge.applyAim(sl, entry.cameraPos(), msg.yawOffset, msg.pitchOffset);
                }
            } catch (Throwable ignored) {
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
