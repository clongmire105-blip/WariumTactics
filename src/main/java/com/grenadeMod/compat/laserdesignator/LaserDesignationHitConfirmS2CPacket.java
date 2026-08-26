package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class LaserDesignationHitConfirmS2CPacket {
    public LaserDesignationHitConfirmS2CPacket() {
    }

    public static void encode(LaserDesignationHitConfirmS2CPacket msg, FriendlyByteBuf buf) {
    }

    public static LaserDesignationHitConfirmS2CPacket decode(FriendlyByteBuf buf) {
        return new LaserDesignationHitConfirmS2CPacket();
    }

    public static void handle(LaserDesignationHitConfirmS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> LaserDesignationHudClient::triggerHitConfirm));
        ctx.get().setPacketHandled(true);
    }
}
