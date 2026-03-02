package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client->Server: set gravity value for the ship managing a rotor shaft pos. */
public class GravitySetC2SPacket {
    public final BlockPos shaftPos;
    public final double gravity;

    public GravitySetC2SPacket(BlockPos shaftPos, double gravity) {
        this.shaftPos = shaftPos;
        this.gravity = gravity;
    }

    public static void encode(GravitySetC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.shaftPos);
        buf.writeDouble(msg.gravity);
    }

    public static GravitySetC2SPacket decode(FriendlyByteBuf buf) {
        return new GravitySetC2SPacket(buf.readBlockPos(), buf.readDouble());
    }

    public static void handle(GravitySetC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            if (!ModList.get().isLoaded("valkyrienskies")) return;
            if (!ModList.get().isLoaded("valkyrien_warium")) return;

            if (!GravityConfigFeature.isHoldingConfigureTool(player)) return;

            GravityShipApi.setShipGravityIfPossible(player.level(), msg.shaftPos, msg.gravity);
            double g = GravityShipApi.getShipGravityIfPossible(player.level(), msg.shaftPos);
            ModNetworking.sendToPlayer(player, new GravitySyncS2CPacket(msg.shaftPos, g));
        });
        ctx.get().setPacketHandled(true);
    }
}
