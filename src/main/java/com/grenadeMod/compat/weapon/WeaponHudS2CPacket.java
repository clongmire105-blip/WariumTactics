package com.grenadeMod.compat.weapon;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class WeaponHudS2CPacket {
    private final int channel;
    private final List<String> lines;

    public WeaponHudS2CPacket(int channel, List<String> lines) {
        this.channel = channel;
        this.lines = new ArrayList<>(lines);
    }

    public static void encode(WeaponHudS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.channel);
        buf.writeInt(msg.lines.size());
        for (String s : msg.lines) buf.writeUtf(s, 256);
    }

    public static WeaponHudS2CPacket decode(FriendlyByteBuf buf) {
        int ch = buf.readInt();
        int n = buf.readInt();
        List<String> lines = new ArrayList<>();
        for (int i=0;i<n;i++) lines.add(buf.readUtf(256));
        return new WeaponHudS2CPacket(ch, lines);
    }

    public static void handle(WeaponHudS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            WeaponClientState.channel = msg.channel;
            WeaponClientState.lines.clear();
            WeaponClientState.lines.addAll(msg.lines);
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level != null) WeaponClientState.lastUpdateTick = mc.level.getGameTime();
        });
        ctx.get().setPacketHandled(true);
    }
}
