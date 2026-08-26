package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> server: save a positive FM frequency to the held SOFLAM. */
public record SetSoflamFrequencyC2SPacket(InteractionHand hand, int frequency) {
    public static void encode(SetSoflamFrequencyC2SPacket message, FriendlyByteBuf buffer) {
        buffer.writeEnum(message.hand);
        buffer.writeVarInt(LaserFrequency.sanitize(message.frequency));
    }

    public static SetSoflamFrequencyC2SPacket decode(FriendlyByteBuf buffer) {
        return new SetSoflamFrequencyC2SPacket(buffer.readEnum(InteractionHand.class), buffer.readVarInt());
    }

    public static void handle(SetSoflamFrequencyC2SPacket message, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            ItemStack stack = player.getItemInHand(message.hand);
            if (!stack.is(ModItems.LASER_DESIGNATOR_SCOPE.get())) return;
            LaserFrequency.set(stack, message.frequency);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        });
        context.setPacketHandled(true);
    }
}
