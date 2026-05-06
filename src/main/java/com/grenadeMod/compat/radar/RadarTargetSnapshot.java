package com.grenadeMod.compat.radar;

import net.minecraft.network.FriendlyByteBuf;

public record RadarTargetSnapshot(
        int slot,
        double worldX,
        double worldY,
        double worldZ,
        double relX,
        double relY,
        double relZ,
        double distance,
        double relativeSpeed,
        double closingSpeed,
        double confirmation,
        boolean selected
) {
    public static final int MAX_TARGETS = 64;

    public static void encode(RadarTargetSnapshot target, FriendlyByteBuf buf) {
        buf.writeInt(target.slot);
        buf.writeDouble(target.worldX);
        buf.writeDouble(target.worldY);
        buf.writeDouble(target.worldZ);
        buf.writeDouble(target.relX);
        buf.writeDouble(target.relY);
        buf.writeDouble(target.relZ);
        buf.writeDouble(target.distance);
        buf.writeDouble(target.relativeSpeed);
        buf.writeDouble(target.closingSpeed);
        buf.writeDouble(target.confirmation);
        buf.writeBoolean(target.selected);
    }

    public static RadarTargetSnapshot decode(FriendlyByteBuf buf) {
        return new RadarTargetSnapshot(
                buf.readInt(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readBoolean()
        );
    }
}
