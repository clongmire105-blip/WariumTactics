package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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
import net.minecraftforge.eventbus.api.EventPriority;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class WeaponLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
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
        return id != null
                && "crusty_chunks".equals(id.getNamespace())
                && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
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


    private static int readWeaponChannel(CompoundTag tag) {
        int ch = tag.contains("WeaponHudChannel") ? tag.getInt("WeaponHudChannel")
                : (tag.contains("WeaponChannel") ? tag.getInt("WeaponChannel")
                : (tag.contains("Channel") ? tag.getInt("Channel") : 0));

        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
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
        boolean usingLinker = isItem(held, LINKER_ID);
        boolean usingShifter = isItem(held, CONTROL_SHIFTER_ID);

        if (!usingLinker) {
            // Preserve native WariumVS behavior for channel editing and all other interactions.
            // This allows the native control-channel GUI to open on control_shifter use.
            if (!usingShifter && !isHardpoint && ValkyrienSkiesHelper.isAnyShipAtPos(level, pos)) {
                return;
            }
            return;
        }

        CompoundTag tag = be.getPersistentData();

        // Linking mode: valkyrien_warium:linker
        BlockPos control = readSelectedControlPos(held);
        if (control == null) {
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }

        int channel = readWeaponChannel(tag);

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

        player.displayClientMessage(Component.literal("Linked successfully!"), true);

        // Consume linker interaction so Warium weapon GUIs (bomb pitch/roll/yaw/throttle included) do not open.
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }
}
