package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server -> SOFLAM operator: private painted/lost world marker state. */
public record SoflamPaintMarkerS2CPacket(int state, double x, double y, double z) {
    public static final int CLEAR = 0;
    public static final int PAINTED = 1;
    public static final int LOST = 2;

    public static void encode(SoflamPaintMarkerS2CPacket message, FriendlyByteBuf buffer) {
        buffer.writeByte(message.state);
        buffer.writeDouble(message.x);
        buffer.writeDouble(message.y);
        buffer.writeDouble(message.z);
    }

    public static SoflamPaintMarkerS2CPacket decode(FriendlyByteBuf buffer) {
        return new SoflamPaintMarkerS2CPacket(buffer.readUnsignedByte(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    public static void handle(SoflamPaintMarkerS2CPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                FriendlyPaintClientState.updateOwn(message.state, new Vec3(message.x, message.y, message.z))));
        context.setPacketHandled(true);
    }
}
