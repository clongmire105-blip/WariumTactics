package com.grenadeMod.compat.weapon;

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

    public WeaponHudS2CPacket(net.minecraft.core.BlockPos controlPos, int channel, int radarTargets, List<String> lines) {
        this.controlPos = controlPos == null ? 0L : controlPos.asLong();
        this.channel = channel;
        this.radarTargets = Math.max(0, radarTargets);
        this.lines = new ArrayList<>(lines);
    }

    public WeaponHudS2CPacket(long controlPos, int channel, int radarTargets, List<String> lines) {
        this.controlPos = controlPos;
        this.channel = channel;
        this.radarTargets = Math.max(0, radarTargets);
        this.lines = new ArrayList<>(lines);
    }

    public static void encode(WeaponHudS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPos);
        buf.writeInt(msg.channel);
        buf.writeInt(msg.radarTargets);
        buf.writeInt(msg.lines.size());
        for (String s : msg.lines) buf.writeUtf(s, 256);
    }

    public static WeaponHudS2CPacket decode(FriendlyByteBuf buf) {
        long controlPos = buf.readLong();
        int ch = buf.readInt();
        int radarTargets = buf.readInt();
        int n = buf.readInt();
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < n; i++) lines.add(buf.readUtf(256));
        return new WeaponHudS2CPacket(controlPos, ch, radarTargets, lines);
    }

    public static void handle(WeaponHudS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    WeaponClientState.controlPosLong = msg.controlPos;
                    WeaponClientState.channel = msg.channel;
                    WeaponClientState.radarTargets = Math.max(0, msg.radarTargets);
                    WeaponClientState.lines.clear();
                    WeaponClientState.lines.addAll(msg.lines);
                    var mc = net.minecraft.client.Minecraft.getInstance();
                    if (mc.level != null) WeaponClientState.lastUpdateTick = mc.level.getGameTime();
                }));
        ctx.get().setPacketHandled(true);
    }
}
