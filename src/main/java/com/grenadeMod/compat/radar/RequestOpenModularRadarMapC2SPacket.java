package com.grenadeMod.compat.radar;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Client->server request sent only by the radar screen keybind. The client may
 * send BlockPos.ZERO to mean "resolve my linked modular radar from my current
 * seated vehicle/control node".
 */
public record RequestOpenModularRadarMapC2SPacket(BlockPos radarPos) {

    public static void encode(RequestOpenModularRadarMapC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.radarPos == null ? BlockPos.ZERO : msg.radarPos);
    }

    public static RequestOpenModularRadarMapC2SPacket decode(FriendlyByteBuf buf) {
        return new RequestOpenModularRadarMapC2SPacket(buf.readBlockPos());
    }

    public static void handle(RequestOpenModularRadarMapC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (!(player.level() instanceof ServerLevel level)) return;

            int selectedSlot = readSelectedTarget(player.getVehicle());
            ModularRadarSnapshot snapshot = ModularRadarSnapshot.empty(msg.radarPos);

            // Preferred pilot path: no crosshair requirement. Resolve the linked
            // modular radar from the seat's linked vehicle control node.
            BlockPos controlPos = resolveLinkedControlPos(player);
            if (controlPos != null) {
                snapshot = ModularRadarSnapshotBuilder.buildModularRadarForControl(level, controlPos, selectedSlot);
            }

            // No standing/crosshair open path: the large radar screen is a seated-pilot screen.
            // Always respond so the client consumes the one-shot open permit even on invalid targets.
            ModNetworking.sendToPlayer(player, new OpenModularRadarMapS2CPacket(snapshot));
        });
        context.setPacketHandled(true);
    }

    static BlockPos resolveLinkedControlPos(ServerPlayer player) {
        if (player == null) return null;
        Entity vehicle = player.getVehicle();
        if (!isSeatEntity(vehicle)) return null;

        BlockPos fromSeatData = readControlPos(vehicle.getPersistentData());
        if (fromSeatData != null) return fromSeatData;

        BlockEntity seatBe = player.level().getBlockEntity(vehicle.blockPosition());
        if (seatBe != null) {
            return readControlPos(seatBe.getPersistentData());
        }
        return null;
    }

    private static boolean isSeatEntity(Entity entity) {
        if (entity == null) return false;
        String name = entity.getClass().getName();
        return name.endsWith("SeatEntityEntity") || name.contains("valkyrienwarium") && name.toLowerCase(java.util.Locale.ROOT).contains("seat");
    }

    private static BlockPos readControlPos(CompoundTag tag) {
        if (tag == null) return null;
        if (!tag.contains("ControlX") || !tag.contains("ControlY") || !tag.contains("ControlZ")) return null;
        int x = (int) Math.floor(tag.getDouble("ControlX"));
        int y = (int) Math.floor(tag.getDouble("ControlY"));
        int z = (int) Math.floor(tag.getDouble("ControlZ"));
        return new BlockPos(x, y, z);
    }

    private static int readSelectedTarget(Entity vehicle) {
        if (vehicle == null) return 0;
        try {
            Class<?> seatClass = Class.forName("net.mcreator.valkyrienwarium.entity.SeatEntityEntity");
            Object accessor = seatClass.getField("DATA_SelectedTarget").get(null);
            if (accessor instanceof net.minecraft.network.syncher.EntityDataAccessor<?> dataAccessor) {
                @SuppressWarnings("unchecked")
                net.minecraft.network.syncher.EntityDataAccessor<Integer> intAccessor = (net.minecraft.network.syncher.EntityDataAccessor<Integer>) dataAccessor;
                return Math.max(0, vehicle.getEntityData().get(intAccessor));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
