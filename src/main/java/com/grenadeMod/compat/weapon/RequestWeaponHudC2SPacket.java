package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

public class RequestWeaponHudC2SPacket {
    private final long controlPos;
    private final int channel;

    public RequestWeaponHudC2SPacket(BlockPos controlPos, int channel) {
        this.controlPos = controlPos.asLong();
        this.channel = channel;
    }

    public static void encode(RequestWeaponHudC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPos);
        buf.writeInt(msg.channel);
    }

    public static RequestWeaponHudC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestWeaponHudC2SPacket(BlockPos.of(buf.readLong()), buf.readInt());
    }

    public static void handle(RequestWeaponHudC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            ServerLevel level = sp.serverLevel();
            BlockPos control = BlockPos.of(msg.controlPos);

            int radarTargets = WeaponHudService.readRadarTargetCount(level, control);
            List<String> lines = WeaponHudService.buildWeaponLines(level, control, msg.channel);
            ModNetworking.sendToPlayer(sp, new WeaponHudS2CPacket(control, msg.channel, radarTargets, lines));
        });
        ctx.get().setPacketHandled(true);
    }
}
