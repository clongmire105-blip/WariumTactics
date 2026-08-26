package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserFrequency;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: update a laser-equipped RS camera's FM receiver. */
public record SetRsCameraLaserFrequencyC2SPacket(BlockPos cameraPos, int frequency) {
    public static void encode(SetRsCameraLaserFrequencyC2SPacket message, FriendlyByteBuf buffer) {
        buffer.writeBlockPos(message.cameraPos);
        buffer.writeVarInt(LaserFrequency.sanitize(message.frequency));
    }

    public static SetRsCameraLaserFrequencyC2SPacket decode(FriendlyByteBuf buffer) {
        return new SetRsCameraLaserFrequencyC2SPacket(buffer.readBlockPos(), buffer.readVarInt());
    }

    public static void handle(SetRsCameraLaserFrequencyC2SPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null || !(player.containerMenu instanceof RsCameraUpgradeMenu menu)) return;
            if (!menu.getBlockPos().equals(message.cameraPos)) return;
            if (!(player.level().getBlockEntity(message.cameraPos) instanceof RsCameraBlockEntity camera)) return;
            if (!camera.hasLaserDesignatorUpgrade()) return;
            camera.setLaserFrequency(message.frequency);
            camera.setChangedAndSync();
            if (player.level() instanceof net.minecraft.server.level.ServerLevel level) {
                RsCameraViewState.pushResolvedHudConfigUpdate(level, message.cameraPos);
            }
        });
        context.setPacketHandled(true);
    }
}
