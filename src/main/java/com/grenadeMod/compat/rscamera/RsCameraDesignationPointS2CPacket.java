package com.grenadeMod.compat.rscamera;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: experimental camera designation mode/point HUD state. */
public class RsCameraDesignationPointS2CPacket {
    private final String mode;
    private final boolean active;
    private final double x;
    private final double y;
    private final double z;

    public RsCameraDesignationPointS2CPacket(String mode, boolean active, double x, double y, double z) {
        this.mode = mode == null || mode.isBlank() ? "ANCHOR" : mode;
        this.active = active;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static void encode(RsCameraDesignationPointS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.mode, 16);
        buf.writeBoolean(msg.active);
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
    }

    public static RsCameraDesignationPointS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraDesignationPointS2CPacket(
                buf.readUtf(16),
                buf.readBoolean(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
        );
    }

    public static void handle(RsCameraDesignationPointS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> RsCameraClientState.setCameraDesignationPointState(
                        msg.mode,
                        msg.active,
                        msg.active ? new Vec3(msg.x, msg.y, msg.z) : Vec3.ZERO)));
        ctx.get().setPacketHandled(true);
    }
}
