package com.grenadeMod.compat.weapon;

import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class WeaponLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");

    // 10 channels: 0..9
    private static final int CHANNELS = 10;

    private static final Set<String> MISSILE_HARDPOINT_PATHS = Set.of(
            "empty_missile_hardpoint",
            "strike_spear_missile_hardpoint",
            "radar_spear_missile_hardpoint",
            "fire_spear_missile_hardpoint",
            "seeker_spear_missile_hardpoint"
    );

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.equals(id);
    }

    private static ResourceLocation blockId(Level level, BlockPos pos) {
        return ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock());
    }


    private static boolean isMissileHardpoint(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null && "crusty_chunks".equals(id.getNamespace()) && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
    }

    private static boolean isWhitelistedWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null && "crusty_chunks".equals(id.getNamespace()) && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
    }

    private static boolean isWhitelistedWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null && "crusty_chunks".equals(id.getNamespace()) && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
    }

    private static boolean isWhitelistedWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        if (id == null) return false;
        return isHudWhitelistedWeaponId(id);
    }

    // Weapon HUD whitelist must remain broad (all supported HUD weapons), not missile-only.
    private static boolean isHudWhitelistedWeaponId(ResourceLocation id) {
        // Simple: accept any crusty_chunks id that WeaponHudService abbreviates.
        // (prevents linking non-weapons)
        return com.grenadeMod.compat.weapon.WeaponHudServiceReflection.hasAbbrev(id);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        Level level = e.getLevel();
        if (level.isClientSide) return;

        Player player = e.getEntity();
        ItemStack held = e.getItemStack();
        BlockPos pos = e.getPos();
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        // Only operate on whitelisted weapons
        if (!isWhitelistedWeapon(level, pos)) return;

        boolean isHardpoint = isMissileHardpoint(level, pos);
        boolean sneaking = player.isShiftKeyDown();

        CompoundTag tag = be.getPersistentData();

        // Linking mode: valkyrien_warium:linker (wrench in linking mode)
        if (isItem(held, LINKER_ID)) {
            // Hardpoints can only be linked while sneaking.
            if (isHardpoint && !sneaking) return;

            CompoundTag it = held.getTag();
            if (it == null || !it.contains("SelectedX") || !it.contains("SelectedY") || !it.contains("SelectedZ")) return;

            BlockPos control = BlockPos.containing(it.getDouble("SelectedX"), it.getDouble("SelectedY"), it.getDouble("SelectedZ"));
            tag.putLong("WeaponControlPos", control.asLong());
            if (!tag.contains("WeaponHudChannel")) tag.putInt("WeaponHudChannel", 0);
            if (isHardpoint) {
                int hardpointChannel = tag.getInt("WeaponHudChannel");
                tag.putDouble("Channel", hardpointChannel);
                tag.putDouble("WeaponChannel", hardpointChannel);
            }

            // Hardpoint trigger logic reads linker-style ControlX/Y/Z from persistent data.
            // Write these explicitly so link behavior is deterministic when we gate actions to sneak-right-click.
            if (isHardpoint) {
                tag.putDouble("ControlX", control.getX());
                tag.putDouble("ControlY", control.getY());
                tag.putDouble("ControlZ", control.getZ());
            }

            be.setChanged();
            level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);

            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Linked successfully!").withStyle(ChatFormatting.GREEN), true);
            }

            // For hardpoints we handle the full link write ourselves.
            if (isHardpoint) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
            }

            // do NOT cancel non-hardpoint links: base WariumVS linking remains untouched.
            return;
        }

        // Config mode: valkyrien_warium:control_shifter (wrench config)
        if (isItem(held, CONTROL_SHIFTER_ID)) {
            // Only missile hardpoints should respond, and only on sneak-right-click.
            if (!isHardpoint || !sneaking) return;

            int ch = tag.contains("WeaponHudChannel") ? tag.getInt("WeaponHudChannel") : 0;
            int next = (ch + 1) % CHANNELS;

            // Keep hardpoint trigger channel in sync with HUD channel.
            // Different downstream readers use either Channel or WeaponChannel and may read doubles.
            tag.putDouble("Channel", next);
            tag.putDouble("WeaponChannel", next);

            // Non-hardpoints: only update WeaponHudChannel and do NOT cancel,
            // so base linker/trigger behavior remains untouched.
            tag.putInt("WeaponHudChannel", next);
            be.setChanged();
            level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);

            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Weapon HUD Channel: " + next).withStyle(ChatFormatting.YELLOW), true);
            }

            // Cancel only for our explicit channel-management targets.
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
