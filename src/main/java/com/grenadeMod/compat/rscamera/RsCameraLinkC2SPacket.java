package com.grenadeMod.compat.rscamera;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

/** Client -> Server: link an RS camera block to a vehicle control node (ship-safe). */
public class RsCameraLinkC2SPacket {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");

    public final long controlPos;
    public final long cameraPos;

    public RsCameraLinkC2SPacket(BlockPos controlPos, BlockPos cameraPos) {
        this.controlPos = controlPos == null ? 0L : controlPos.asLong();
        this.cameraPos = cameraPos == null ? 0L : cameraPos.asLong();
    }

    public static void encode(RsCameraLinkC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.controlPos);
        buf.writeLong(msg.cameraPos);
    }

    public static RsCameraLinkC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraLinkC2SPacket(BlockPos.of(buf.readLong()), BlockPos.of(buf.readLong()));
    }

    private static boolean isLinker(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && (key.equals(LINKER_ID) || key.equals(MULTI_LINKER_ID));
    }

    public static void handle(RsCameraLinkC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            if (!(sp.level() instanceof ServerLevel level)) return;

            BlockPos control = BlockPos.of(msg.controlPos);
            BlockPos camera = BlockPos.of(msg.cameraPos);

            // Must be holding a linker tool (main or offhand)
            if (!isLinker(sp.getMainHandItem()) && !isLinker(sp.getOffhandItem())) return;

            // Camera must exist and be an RS camera block.
            if (camera == null || !level.isLoaded(camera)) return;
            if (!(level.getBlockState(camera).getBlock() instanceof RsCameraBlock)) return;

            // Write mapping.
            RsCameraLinkSavedData links = RsCameraLinkSavedData.get(level);
            links.linkCamera(control, camera);

            // Always show feedback (even if already linked). Actionbar messages can be overwritten quickly
            // on moving vehicles/ships, so we also send a custom client overlay.
            Component ok = Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD);
            com.grenadeMod.compat.ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(ok, 40));

            // If the camera is currently being viewed by anyone, push a HUD config update based on the linked node.
            // (This makes linking immediately take effect for HUD source-of-truth.)
            try {
                BlockEntity cbe = level.getBlockEntity(control);
                if (cbe != null) {
                    int argb = cbe.getPersistentData().contains("CamHudColor") ? cbe.getPersistentData().getInt("CamHudColor") : RsCameraHudDefaults.DEFAULT_HUD_COLOR;
                    boolean enabled = !cbe.getPersistentData().contains("CamHudEnabled") || cbe.getPersistentData().getBoolean("CamHudEnabled");
                    RsCameraViewState.pushResolvedHudConfigUpdate(level, camera);
                }
            } catch (Throwable ignored) {}
        });
        ctx.get().setPacketHandled(true);
    }
}
