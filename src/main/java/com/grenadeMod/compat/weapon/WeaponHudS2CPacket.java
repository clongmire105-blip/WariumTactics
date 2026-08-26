package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.laserdesignator.LaserTargetHudSnapshot;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class WeaponHudS2CPacket {
    private final long controlPos;
    private final int channel;
    private final List<String> lines;
    private final int radarTargets;
    private final boolean laserStrikeCapable;
    private final List<LaserTargetHudSnapshot> laserTargets;
    private final float turretAngleDegrees;

    public WeaponHudS2CPacket(net.minecraft.core.BlockPos controlPos, int channel, int radarTargets, List<String> lines) {
        this(controlPos, channel, radarTargets, lines, false, List.of(), Float.NaN);
    }

    public WeaponHudS2CPacket(net.minecraft.core.BlockPos controlPos, int channel, int radarTargets, List<String> lines,
                             boolean laserStrikeCapable, List<LaserTargetHudSnapshot> laserTargets) {
        this(controlPos, channel, radarTargets, lines, laserStrikeCapable, laserTargets, Float.NaN);
    }

    public WeaponHudS2CPacket(net.minecraft.core.BlockPos controlPos, int channel, int radarTargets, List<String> lines,
                             boolean laserStrikeCapable, List<LaserTargetHudSnapshot> laserTargets,
                             float turretAngleDegrees) {
        this(controlPos == null ? 0L : controlPos.asLong(), channel, radarTargets, lines,
                laserStrikeCapable, laserTargets, turretAngleDegrees);
    }

    public WeaponHudS2CPacket(long controlPos, int channel, int radarTargets, List<String> lines) {
        this(controlPos, channel, radarTargets, lines, false, List.of(), Float.NaN);
    }

    public WeaponHudS2CPacket(long controlPos, int channel, int radarTargets, List<String> lines,
                             boolean laserStrikeCapable, List<LaserTargetHudSnapshot> laserTargets) {
        this(controlPos, channel, radarTargets, lines, laserStrikeCapable, laserTargets, Float.NaN);
    }

    public WeaponHudS2CPacket(long controlPos, int channel, int radarTargets, List<String> lines,
                             boolean laserStrikeCapable, List<LaserTargetHudSnapshot> laserTargets,
                             float turretAngleDegrees) {
        this.controlPos = controlPos;
        this.channel = channel;
        this.radarTargets = Math.max(0, radarTargets);
        this.lines = new ArrayList<>(lines == null ? List.of() : lines);
        this.laserStrikeCapable = laserStrikeCapable;
        this.laserTargets = new ArrayList<>(laserTargets == null ? List.of() : laserTargets);
        this.turretAngleDegrees = turretAngleDegrees;
    }

    public static void encode(WeaponHudS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPos);
        buf.writeInt(msg.channel);
        buf.writeInt(msg.radarTargets);
        buf.writeInt(msg.lines.size());
        for (String s : msg.lines) buf.writeUtf(s, 256);
        buf.writeBoolean(msg.laserStrikeCapable);
        int laserCount = Math.min(msg.laserTargets.size(), LaserTargetHudSnapshot.MAX_TARGETS);
        buf.writeVarInt(laserCount);
        for (int i = 0; i < laserCount; i++) {
            LaserTargetHudSnapshot.encode(msg.laserTargets.get(i), buf);
        }
        buf.writeFloat(msg.turretAngleDegrees);
    }

    public static WeaponHudS2CPacket decode(FriendlyByteBuf buf) {
        long controlPos = buf.readLong();
        int ch = buf.readInt();
        int radarTargets = buf.readInt();
        int n = buf.readInt();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) lines.add(buf.readUtf(256));
        boolean laserStrikeCapable = buf.readBoolean();
        int laserCount = Math.min(buf.readVarInt(), LaserTargetHudSnapshot.MAX_TARGETS);
        List<LaserTargetHudSnapshot> laserTargets = new ArrayList<>(laserCount);
        for (int i = 0; i < laserCount; i++) {
            laserTargets.add(LaserTargetHudSnapshot.decode(buf));
        }
        float turretAngleDegrees = buf.readFloat();
        return new WeaponHudS2CPacket(controlPos, ch, radarTargets, lines,
                laserStrikeCapable, laserTargets, turretAngleDegrees);
    }

    public static void handle(WeaponHudS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    WeaponClientState.controlPosLong = msg.controlPos;
                    WeaponClientState.channel = msg.channel;
                    WeaponClientState.radarTargets = Math.max(0, msg.radarTargets);
                    WeaponClientState.lines.clear();
                    WeaponClientState.lines.addAll(msg.lines);
                    WeaponClientState.laserStrikeCapable = msg.laserStrikeCapable;
                    WeaponClientState.laserTargets.clear();
                    WeaponClientState.laserTargets.addAll(msg.laserTargets);
                    WeaponClientState.turretAngleDegrees = msg.turretAngleDegrees;
                    var mc = net.minecraft.client.Minecraft.getInstance();
                    if (mc.level != null) WeaponClientState.lastUpdateTick = mc.level.getGameTime();
                }));
        ctx.get().setPacketHandled(true);
    }
}
