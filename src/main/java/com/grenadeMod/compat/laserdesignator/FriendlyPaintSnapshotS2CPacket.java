package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Server -> RS camera viewer: same-frequency infantry paints and current SLAVE selection. */
public record FriendlyPaintSnapshotS2CPacket(List<Paint> paints, UUID lockedDesignator) {
    public static final int MAX_PAINTS = 16;

    public record Paint(UUID designator, Vec3 point) {
    }

    public FriendlyPaintSnapshotS2CPacket {
        paints = paints == null ? List.of() : List.copyOf(paints.subList(0, Math.min(MAX_PAINTS, paints.size())));
    }

    public static void encode(FriendlyPaintSnapshotS2CPacket message, FriendlyByteBuf buffer) {
        buffer.writeVarInt(message.paints.size());
        for (Paint paint : message.paints) {
            buffer.writeUUID(paint.designator);
            buffer.writeDouble(paint.point.x);
            buffer.writeDouble(paint.point.y);
            buffer.writeDouble(paint.point.z);
        }
        buffer.writeBoolean(message.lockedDesignator != null);
        if (message.lockedDesignator != null) buffer.writeUUID(message.lockedDesignator);
    }

    public static FriendlyPaintSnapshotS2CPacket decode(FriendlyByteBuf buffer) {
        int count = Math.min(MAX_PAINTS, Math.max(0, buffer.readVarInt()));
        List<Paint> paints = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            paints.add(new Paint(buffer.readUUID(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())));
        }
        UUID locked = buffer.readBoolean() ? buffer.readUUID() : null;
        return new FriendlyPaintSnapshotS2CPacket(paints, locked);
    }

    public static void handle(FriendlyPaintSnapshotS2CPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> FriendlyPaintClientState.updateRemote(message.paints, message.lockedDesignator)));
        context.setPacketHandled(true);
    }
}
