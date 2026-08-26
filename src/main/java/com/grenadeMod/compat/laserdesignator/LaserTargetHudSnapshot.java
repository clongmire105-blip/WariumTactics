package com.grenadeMod.compat.laserdesignator;

import net.minecraft.network.FriendlyByteBuf;

public record LaserTargetHudSnapshot(
        int slot,
        long shipId,
        double worldX,
        double worldY,
        double worldZ,
        double relX,
        double relY,
        double relZ,
        double distance,
        boolean selected
) {
    public static final int MAX_TARGETS = 32;

    public static void encode(LaserTargetHudSnapshot target, FriendlyByteBuf buf) {
        buf.writeInt(target.slot);
        buf.writeLong(target.shipId);
        buf.writeDouble(target.worldX);
        buf.writeDouble(target.worldY);
        buf.writeDouble(target.worldZ);
        buf.writeDouble(target.relX);
        buf.writeDouble(target.relY);
        buf.writeDouble(target.relZ);
        buf.writeDouble(target.distance);
        buf.writeBoolean(target.selected);
    }

    public static LaserTargetHudSnapshot decode(FriendlyByteBuf buf) {
        return new LaserTargetHudSnapshot(
                buf.readInt(),
                buf.readLong(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean()
        );
    }
}
