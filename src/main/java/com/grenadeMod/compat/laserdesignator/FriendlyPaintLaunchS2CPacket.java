package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.UUID;
import java.util.function.Supplier;

/** Server -> firing camera operator: rapidly blink the SLAVE lock icon after launch. */
public record FriendlyPaintLaunchS2CPacket(UUID designator) {
    public static void encode(FriendlyPaintLaunchS2CPacket message, FriendlyByteBuf buffer) {
        buffer.writeUUID(message.designator);
    }

    public static FriendlyPaintLaunchS2CPacket decode(FriendlyByteBuf buffer) {
        return new FriendlyPaintLaunchS2CPacket(buffer.readUUID());
    }

    public static void handle(FriendlyPaintLaunchS2CPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> FriendlyPaintClientState.triggerLaunchBlink(message.designator)));
        context.setPacketHandled(true);
    }
}
