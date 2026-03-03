package com.grenadeMod.compat.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SetCameraViewS2CPacket {
    private final int entityId;

    public SetCameraViewS2CPacket(int entityId) {
        this.entityId = entityId;
    }

    public static void encode(SetCameraViewS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
    }

    public static SetCameraViewS2CPacket decode(FriendlyByteBuf buf) {
        return new SetCameraViewS2CPacket(buf.readInt());
    }

    public static void handle(SetCameraViewS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            if (level == null) return;
            var e = level.getEntity(msg.entityId);
            if (e != null) mc.setCameraEntity(e);
        });
        ctx.get().setPacketHandled(true);
    }
}
