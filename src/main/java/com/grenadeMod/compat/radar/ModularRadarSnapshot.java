package com.grenadeMod.compat.radar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record ModularRadarSnapshot(
        BlockPos radarPos,
        boolean validRadar,
        boolean functional,
        int size,
        double range,
        double radarWorldX,
        double radarWorldY,
        double radarWorldZ,
        double forwardX,
        double forwardZ,
        List<RadarTargetSnapshot> targets
) {
    public ModularRadarSnapshot {
        targets = targets == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(targets));
    }

    public static ModularRadarSnapshot empty(BlockPos radarPos) {
        return new ModularRadarSnapshot(
                radarPos == null ? BlockPos.ZERO : radarPos,
                false,
                false,
                0,
                0.0D,
                0.0D,
                0.0D,
                0.0D,
                0.0D,
                -1.0D,
                List.of()
        );
    }

    public static void encode(ModularRadarSnapshot snapshot, FriendlyByteBuf buf) {
        buf.writeBlockPos(snapshot.radarPos);
        buf.writeBoolean(snapshot.validRadar);
        buf.writeBoolean(snapshot.functional);
        buf.writeInt(snapshot.size);
        buf.writeDouble(snapshot.range);
        buf.writeDouble(snapshot.radarWorldX);
        buf.writeDouble(snapshot.radarWorldY);
        buf.writeDouble(snapshot.radarWorldZ);
        buf.writeDouble(snapshot.forwardX);
        buf.writeDouble(snapshot.forwardZ);

        int count = Math.min(snapshot.targets.size(), RadarTargetSnapshot.MAX_TARGETS);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            RadarTargetSnapshot.encode(snapshot.targets.get(i), buf);
        }
    }

    public static ModularRadarSnapshot decode(FriendlyByteBuf buf) {
        BlockPos radarPos = buf.readBlockPos();
        boolean validRadar = buf.readBoolean();
        boolean functional = buf.readBoolean();
        int size = buf.readInt();
        double range = buf.readDouble();
        double radarWorldX = buf.readDouble();
        double radarWorldY = buf.readDouble();
        double radarWorldZ = buf.readDouble();
        double forwardX = buf.readDouble();
        double forwardZ = buf.readDouble();

        int count = Math.min(buf.readVarInt(), RadarTargetSnapshot.MAX_TARGETS);
        List<RadarTargetSnapshot> targets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            targets.add(RadarTargetSnapshot.decode(buf));
        }

        return new ModularRadarSnapshot(
                radarPos, validRadar, functional, size, range,
                radarWorldX, radarWorldY, radarWorldZ,
                forwardX, forwardZ,
                targets
        );
    }
}
