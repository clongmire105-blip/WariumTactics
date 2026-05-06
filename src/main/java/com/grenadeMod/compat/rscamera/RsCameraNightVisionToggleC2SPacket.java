package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client -> Server: toggle RS camera night vision mode while viewing (does NOT require config tool). */
public class RsCameraNightVisionToggleC2SPacket {

    private final long cameraPos;
    private final boolean enabled;

    public RsCameraNightVisionToggleC2SPacket(BlockPos cameraPos, boolean enabled) {
        this.cameraPos = cameraPos == null ? 0L : cameraPos.asLong();
        this.enabled = enabled;
    }

    public RsCameraNightVisionToggleC2SPacket(long cameraPos, boolean enabled) {
        this.cameraPos = cameraPos;
        this.enabled = enabled;
    }

    public static void encode(RsCameraNightVisionToggleC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.cameraPos);
        buf.writeBoolean(msg.enabled);
    }

    public static RsCameraNightVisionToggleC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraNightVisionToggleC2SPacket(buf.readLong(), buf.readBoolean());
    }

    public static void handle(RsCameraNightVisionToggleC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            if (!(sp.level() instanceof ServerLevel level)) return;

            // Must be currently viewing this exact camera.
            RsCameraViewState.Entry e = RsCameraViewState.get(sp);
            if (e == null) return;
            BlockPos camPos = BlockPos.of(msg.cameraPos);
            if (!e.cameraPos().equals(camPos)) return;

            BlockEntity be = level.getBlockEntity(camPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                if (!rbe.hasNightVisionUpgrade() && msg.enabled) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("NV Photocell required."), true);
                    return;
                }
                rbe.setNightVisionEnabled(msg.enabled);
                rbe.setChanged();
                level.sendBlockUpdated(camPos, level.getBlockState(camPos), level.getBlockState(camPos), 3);
            }

            // Mirror into linked control node persistent data (source-of-truth when linked).
            try {
                RsCameraLinkSavedData links = RsCameraLinkSavedData.get(level);
                BlockPos controlPos = links.getLinkedControlForCamera(camPos);
                if (controlPos != null) {
                    BlockEntity cbe = level.getBlockEntity(controlPos);
                    if (cbe != null) {
                        cbe.getPersistentData().putBoolean("CamNightVision", msg.enabled);
                        cbe.setChanged();
                        level.sendBlockUpdated(controlPos, level.getBlockState(controlPos), level.getBlockState(controlPos), 3);
                    }
                }
            } catch (Throwable ignored) {}

            // Push live update so the viewer sees the shader flip instantly.
            RsCameraViewState.pushResolvedHudConfigUpdate(level, camPos);
        });
        ctx.get().setPacketHandled(true);
    }
}
