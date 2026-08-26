package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserDesignationHudClient;
import com.grenadeMod.compat.laserdesignator.LaserDesignationStatusS2CPacket;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> client: authoritative RS camera designation mode state. */
public class RsCameraDesignationModeS2CPacket {
    private final boolean enabled;
    private final int cooldownTicks;

    public RsCameraDesignationModeS2CPacket(boolean enabled, int cooldownTicks) {
        this.enabled = enabled;
        this.cooldownTicks = Math.max(0, cooldownTicks);
    }

    public static void encode(RsCameraDesignationModeS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.enabled);
        buf.writeInt(msg.cooldownTicks);
    }

    public static RsCameraDesignationModeS2CPacket decode(FriendlyByteBuf buf) {
        return new RsCameraDesignationModeS2CPacket(buf.readBoolean(), buf.readInt());
    }

    public static void handle(RsCameraDesignationModeS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> {
                    RsCameraClientState.setCameraDesignationMode(msg.enabled);
                    if (!msg.enabled && msg.cooldownTicks > 0) {
                        LaserDesignationHudClient.updateStatus(new LaserDesignationStatusS2CPacket(
                                LaserDesignationStatusS2CPacket.COOLDOWN, 0, 100, msg.cooldownTicks, ""));
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}
