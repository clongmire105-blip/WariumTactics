package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

/** Client->Server: select the RS camera block as "Position 1" when using crusty_chunks:cable. */
public class RsCameraAimSelectC2SPacket {

    private final BlockPos cameraPos;

    public RsCameraAimSelectC2SPacket(BlockPos cameraPos) {
        this.cameraPos = cameraPos;
    }

    public static void encode(RsCameraAimSelectC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.cameraPos == null ? 0L : msg.cameraPos.asLong());
    }

    public static RsCameraAimSelectC2SPacket decode(FriendlyByteBuf buf) {
        BlockPos p = BlockPos.of(buf.readLong());
        return new RsCameraAimSelectC2SPacket(p);
    }

    private static boolean isCable(ItemStack stack) {
        if (stack == null) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.getNamespace().equals("crusty_chunks") && key.getPath().equals("cable");
    }

    public static void handle(RsCameraAimSelectC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            if (!(sp.level() instanceof ServerLevel level)) return;

            ItemStack held = sp.getMainHandItem();
            if (!isCable(held)) held = sp.getOffhandItem();
            if (!isCable(held)) return;

            if (msg.cameraPos == null) return;

            // Ensure target is actually an RS camera block.
            if (!(level.getBlockState(msg.cameraPos).getBlock() instanceof RsCameraBlock)) return;

            // Dedupe: avoid double-firing on rapid clicks/packet duplicates.
            var t = held.getOrCreateTag();
            long now = level.getGameTime();
            if (t.contains("RsCamAimLastSelTick")) {
                long last = t.getLong("RsCamAimLastSelTick");
                if (now - last <= 2) {
                    // If the selection is identical, swallow the duplicate feedback.
                    if (t.contains("RsCamAimPos") && t.getLong("RsCamAimPos") == msg.cameraPos.asLong()) {
                        String dim0 = t.getString("RsCamAimDim");
                        String dim1 = level.dimension().location().toString();
                        if (dim0 == null || dim0.isEmpty() || dim0.equals(dim1)) return;
                    }
                }
            }
            t.putLong("RsCamAimLastSelTick", now);

            held.getOrCreateTag().putLong("RsCamAimPos", msg.cameraPos.asLong());
            held.getOrCreateTag().putString("RsCamAimDim", level.dimension().location().toString());

            Component m = Component.literal("Position 1 Selected!").withStyle(ChatFormatting.GOLD);
            // Ship-safe overlay (do NOT also use actionbar; that causes double-layered text).
            ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(m, 40));
        });
        ctx.get().setPacketHandled(true);
    }
}
