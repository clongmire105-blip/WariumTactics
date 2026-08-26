package com.grenadeMod.compat.fuel;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public class FuelSummaryS2CPacket {

    private final long controlPosLong;
    private final Map<String, long[]> byFluid; // id -> [amount, capacity]
    private final long totalCapacityAll;

    // External (drop) tank aggregate
    private final String externalFluidId;
    private final long externalAmount;
    private final long externalCapacity;
    private final String transponderCode;

    public FuelSummaryS2CPacket(BlockPos controlPos, Map<String, long[]> byFluid, long totalCapacityAll,
                               String externalFluidId, long externalAmount, long externalCapacity,
                               String transponderCode) {
        this.controlPosLong = controlPos.asLong();
        this.byFluid = new LinkedHashMap<>(byFluid);
        this.totalCapacityAll = totalCapacityAll;
        this.externalFluidId = externalFluidId;
        this.externalAmount = externalAmount;
        this.externalCapacity = externalCapacity;
        this.transponderCode = transponderCode == null ? "" : transponderCode;
    }

    public static void encode(FuelSummaryS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPosLong);
        buf.writeLong(msg.totalCapacityAll);

        // External block
        buf.writeBoolean(msg.externalCapacity > 0);
        if (msg.externalCapacity > 0) {
            buf.writeUtf(msg.externalFluidId == null ? "empty" : msg.externalFluidId, 256);
            buf.writeLong(msg.externalAmount);
            buf.writeLong(msg.externalCapacity);
        }
        buf.writeUtf(msg.transponderCode, 64);

        buf.writeInt(msg.byFluid.size());
        for (Map.Entry<String, long[]> e : msg.byFluid.entrySet()) {
            buf.writeUtf(e.getKey(), 256);
            buf.writeLong(e.getValue()[0]);
            buf.writeLong(e.getValue()[1]);
        }
    }

    public static FuelSummaryS2CPacket decode(FriendlyByteBuf buf) {
        BlockPos controlPos = BlockPos.of(buf.readLong());
        long totalCapAll = buf.readLong();

        boolean hasExternal = buf.readBoolean();
        String extId = "empty";
        long extAmt = 0L;
        long extCap = 0L;
        if (hasExternal) {
            extId = buf.readUtf(256);
            extAmt = buf.readLong();
            extCap = buf.readLong();
        }
        String transponderCode = buf.readUtf(64);

        int n = buf.readInt();
        Map<String, long[]> map = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            String key = buf.readUtf(256);
            long amt = buf.readLong();
            long cap = buf.readLong();
            map.put(key, new long[]{amt, cap});
        }
        return new FuelSummaryS2CPacket(controlPos, map, totalCapAll, extId, extAmt, extCap, transponderCode);
    }

    public static void handle(FuelSummaryS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> {
                    FuelClientState.lastControlPos = BlockPos.of(msg.controlPosLong);
                    FuelClientState.lastSummary.clear();
                    FuelClientState.totalCapacityAll = msg.totalCapacityAll;

                    FuelClientState.externalFluidId = msg.externalFluidId;
                    FuelClientState.externalAmount = msg.externalAmount;
                    FuelClientState.externalCapacity = msg.externalCapacity;
                    FuelClientState.transponderCode = msg.transponderCode;

                    FuelClientState.lastSummary.putAll(msg.byFluid);

                    var mc = net.minecraft.client.Minecraft.getInstance();
                    if (mc.level != null) {
                        FuelClientState.lastUpdateGameTime = mc.level.getGameTime();
                    }
                }));
        ctx.get().setPacketHandled(true);
    }
}
