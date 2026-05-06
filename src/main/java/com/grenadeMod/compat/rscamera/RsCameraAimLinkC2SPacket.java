package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.weapon.WeaponHudService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

/** Client->Server: complete RS camera -> weapon aim linking ("Position 2") when using crusty_chunks:cable. */
public class RsCameraAimLinkC2SPacket {

    private final BlockPos weaponPos;

    public RsCameraAimLinkC2SPacket(BlockPos weaponPos) {
        this.weaponPos = weaponPos;
    }

    public static void encode(RsCameraAimLinkC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeLong(msg.weaponPos == null ? 0L : msg.weaponPos.asLong());
    }

    public static RsCameraAimLinkC2SPacket decode(FriendlyByteBuf buf) {
        return new RsCameraAimLinkC2SPacket(BlockPos.of(buf.readLong()));
    }

    private static boolean isCable(ItemStack stack) {
        if (stack == null) return false;
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.getNamespace().equals("crusty_chunks") && key.getPath().equals("cable");
    }

    private static BlockPos readSelectedCameraPos(ItemStack held) {
        if (held == null) return null;
        var tag = held.getTag();
        if (tag == null) return null;
        if (!tag.contains("RsCamAimPos")) return null;
        return BlockPos.of(tag.getLong("RsCamAimPos"));
    }

    private static boolean sameDimension(ItemStack held, ServerLevel level) {
        var tag = held.getTag();
        if (tag == null) return true;
        if (!tag.contains("RsCamAimDim")) return true;
        String dim = tag.getString("RsCamAimDim");
        return dim == null || dim.isEmpty() || dim.equals(level.dimension().location().toString());
    }

    public static void handle(RsCameraAimLinkC2SPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;
            if (!(sp.level() instanceof ServerLevel level)) return;

            ItemStack held = sp.getMainHandItem();
            if (!isCable(held)) held = sp.getOffhandItem();
            if (!isCable(held)) return;

            if (msg.weaponPos == null) return;

            BlockPos cameraPos = readSelectedCameraPos(held);
            if (cameraPos == null || !sameDimension(held, level)) {
                Component m = Component.literal("Select Position 1 (camera) first!").withStyle(ChatFormatting.GOLD);
                ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(m, 40));
                return;
            }

            // Ensure blocks exist.
            if (!(level.getBlockState(cameraPos).getBlock() instanceof RsCameraBlock)) {
                // Clear stale selection
                held.getOrCreateTag().remove("RsCamAimPos");
                held.getOrCreateTag().remove("RsCamAimDim");
                return;
            }

            BlockEntity cameraBe = level.getBlockEntity(cameraPos);
            if (!(cameraBe instanceof RsCameraBlockEntity rbe) || !rbe.hasRemoteWeaponsComputerUpgrade()) {
                Component m = Component.literal("Remote Weapons Computer required.").withStyle(ChatFormatting.RED);
                ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(m, 40));
                return;
            }

            BlockState weaponState = level.getBlockState(msg.weaponPos);
            ResourceLocation weaponId = ForgeRegistries.BLOCKS.getKey(weaponState.getBlock());
            if (weaponId == null || !WeaponHudService.hasAbbrev(weaponId)) return;

            BlockEntity weaponBe = level.getBlockEntity(msg.weaponPos);
            if (weaponBe == null) return;

            // Dedupe: avoid duplicate link feedback when right-click fires twice.
            long now = level.getGameTime();
            var t = held.getOrCreateTag();
            if (t.contains("RsCamAimLastLinkTick") && t.contains("RsCamAimLastWeaponPos") && t.contains("RsCamAimLastCamPos")) {
                long last = t.getLong("RsCamAimLastLinkTick");
                if (now - last <= 2) {
                    if (t.getLong("RsCamAimLastWeaponPos") == msg.weaponPos.asLong() && t.getLong("RsCamAimLastCamPos") == cameraPos.asLong()) {
                        return;
                    }
                }
            }
            t.putLong("RsCamAimLastLinkTick", now);
            t.putLong("RsCamAimLastWeaponPos", msg.weaponPos.asLong());
            t.putLong("RsCamAimLastCamPos", cameraPos.asLong());

            // Store mapping.
            RsCameraAimLinkSavedData links = RsCameraAimLinkSavedData.get(level);
            BlockPos prevCam = links.getCameraForWeapon(msg.weaponPos);
            boolean already = prevCam != null && prevCam.equals(cameraPos);
            links.link(cameraPos, msg.weaponPos);

            // Clear selection after linking.
            held.getOrCreateTag().remove("RsCamAimPos");
            held.getOrCreateTag().remove("RsCamAimDim");

            if (!already) {
                Component p2 = Component.literal("Position 2 Selected!").withStyle(ChatFormatting.GOLD);
                ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(p2, 20));
            }

            Component ok = Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD);
            ModNetworking.sendToPlayer(sp, new RsCameraLinkFeedbackS2CPacket(ok, 40));
        });
        ctx.get().setPacketHandled(true);
    }
}
