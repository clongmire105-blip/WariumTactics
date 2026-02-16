package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.network.chat.Component;

import java.util.Set;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class WeaponLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation ORDINANCE_CORE_ID = new ResourceLocation("crusty_chunks", "ordinance_core");

    // 10 channels: 0..9
    private static final int CHANNELS = 10;

    private static final Set<String> MISSILE_HARDPOINT_PATHS = Set.of(
            "empty_missile_hardpoint",
            "strike_spear_missile_hardpoint",
            "radar_spear_missile_hardpoint",
            "fire_spear_missile_hardpoint",
            "seeker_spear_missile_hardpoint"
    );

    private static final Set<String> BOMB_WEAPON_PATHS = Set.of(
            "gas_bomb",
            "small_bomb",
            "cluster_of_bombs",
            "fission_bomb",
            "fusion_bomb",
            "redstone_tnt"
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
        return id != null
                && "crusty_chunks".equals(id.getNamespace())
                && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
    }

    private static boolean isOrdinanceCore(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return ORDINANCE_CORE_ID.equals(id);
    }

    private static boolean isBombWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null
                && "crusty_chunks".equals(id.getNamespace())
                && BOMB_WEAPON_PATHS.contains(id.getPath());
    }

    private static boolean isWhitelistedWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null && WeaponHudService.hasAbbrev(id);
    }

    private static BlockPos readSelectedControlPos(ItemStack held) {
        CompoundTag it = held.getTag();
        if (it == null || !it.contains("SelectedX") || !it.contains("SelectedY") || !it.contains("SelectedZ")) return null;

        return BlockPos.containing(it.getDouble("SelectedX"), it.getDouble("SelectedY"), it.getDouble("SelectedZ"));
    }

    private static BlockPos readControlPos(CompoundTag tag) {
        if (tag.contains("WeaponControlPos")) return BlockPos.of(tag.getLong("WeaponControlPos"));
        if (tag.contains("ControlPos")) return BlockPos.of(tag.getLong("ControlPos"));
        if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
            return BlockPos.containing(tag.getDouble("ControlX"), tag.getDouble("ControlY"), tag.getDouble("ControlZ"));
        }
        return null;
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;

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
        boolean isOrdinanceCore = isOrdinanceCore(level, pos);
        boolean isBomb = isBombWeapon(level, pos);
        boolean requiresSneak = isHardpoint || isOrdinanceCore || isBomb;
        boolean sneaking = player.isShiftKeyDown();
        boolean usingLinker = isItem(held, LINKER_ID);
        boolean usingShifter = isItem(held, CONTROL_SHIFTER_ID);

        if (!usingLinker && !usingShifter) {
            // Do not override native Warium/VS interaction flow for non-missile weapons on assembled ships.
            if (!isHardpoint && ValkyrienSkiesHelper.isAnyShipAtPos(level, pos)) {
                return;
            }
            return;
        }

        // On special payload blocks, require sneak and swallow interaction so native config GUI won't open.
        if (requiresSneak && !sneaking) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        CompoundTag tag = be.getPersistentData();

        // Linking mode: valkyrien_warium:linker
        if (usingLinker) {
            BlockPos control = readSelectedControlPos(held);
            if (control == null) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.SUCCESS);
                return;
            }

            int channel = tag.contains("WeaponHudChannel") ? tag.getInt("WeaponHudChannel") : 0;

            tag.putLong("WeaponControlPos", control.asLong());
            tag.putDouble("ControlX", control.getX());
            tag.putDouble("ControlY", control.getY());
            tag.putDouble("ControlZ", control.getZ());
            tag.putInt("WeaponHudChannel", channel);
            tag.putInt("Channel", channel);

            be.setChanged();
            level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);

            if (level instanceof ServerLevel sl) {
                WeaponHudLinkSavedData.get(sl).linkWeapon(control, channel, pos);
            }

            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Linked successfully!").withStyle(ChatFormatting.GREEN), true);
            }

            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        // Config mode: valkyrien_warium:control_shifter
        if (usingShifter) {

            int ch = tag.contains("WeaponHudChannel") ? tag.getInt("WeaponHudChannel") : 0;
            int next = (ch + 1) % CHANNELS;
            tag.putInt("WeaponHudChannel", next);
            tag.putInt("Channel", next);

            be.setChanged();
            level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);

            if (level instanceof ServerLevel sl) {
                BlockPos control = readControlPos(tag);
                if (control != null) {
                    WeaponHudLinkSavedData.get(sl).linkWeapon(control, next, pos);
                }
            }

            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Weapon HUD Channel: " + next).withStyle(ChatFormatting.YELLOW), true);
            }

            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
