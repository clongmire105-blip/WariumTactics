package com.grenadeMod.compat.fuel;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.RadarTransponderFeature;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

public class RequestFuelSummaryC2SPacket {

    private final long controlPosLong;

    public RequestFuelSummaryC2SPacket(BlockPos controlPos) {
        this.controlPosLong = controlPos.asLong();
    }

    public static void encode(RequestFuelSummaryC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPosLong);
    }

    public static RequestFuelSummaryC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestFuelSummaryC2SPacket(BlockPos.of(buf.readLong()));
    }

    public static void handle(RequestFuelSummaryC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;

            ServerLevel level = player.serverLevel();
            BlockPos controlPos = BlockPos.of(msg.controlPosLong);

            FuelTankLinkSavedData data = FuelTankLinkSavedData.get(level);
            data.pruneInvalidFor(level, controlPos);

            Map<String, long[]> byFluid = new HashMap<>();
            long totalCapacityAll = 0L;

            for (BlockPos tankPos : data.getLinkedTanks(controlPos)) {
                if (!level.hasChunkAt(tankPos)) continue;
                BlockEntity be = level.getBlockEntity(tankPos);
                if (be == null) continue;

                var opt = be.getCapability(ForgeCapabilities.FLUID_HANDLER);
                if (!opt.isPresent()) continue;

                var handler = opt.orElse(null);
                if (handler == null) continue;

                int tanks = handler.getTanks();
                for (int i = 0; i < tanks; i++) {
                    totalCapacityAll += handler.getTankCapacity(i);

                    FluidStack fs = handler.getFluidInTank(i);
                    if (fs.isEmpty()) continue;

                    var id = ForgeRegistries.FLUIDS.getKey(fs.getFluid());
                    String key = (id != null) ? id.toString() : fs.getDisplayName().getString();

                    long[] pair = byFluid.computeIfAbsent(key, k -> new long[]{0L, 0L});
                    pair[0] += fs.getAmount();
                    pair[1] += handler.getTankCapacity(i);
                }
            }

            // Empty linked tanks still belong to the active reservoir and must remain in its HUD capacity.
            // Keep per-fluid capacities separate only when the control node genuinely has mixed fuels linked.
            if (byFluid.size() == 1) {
                byFluid.values().iterator().next()[1] = totalCapacityAll;
            }

            String transponderCode = RadarTransponderFeature.findLocalTransponderCode(level, controlPos);
            FuelSummaryS2CPacket reply = new FuelSummaryS2CPacket(
                    controlPos, byFluid, totalCapacityAll, null, 0L, 0L, transponderCode);
            ModNetworking.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), reply);
        });

        ctx.get().setPacketHandled(true);
    }
}
