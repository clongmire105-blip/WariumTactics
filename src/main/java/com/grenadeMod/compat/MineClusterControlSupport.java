package com.grenadeMod.compat;

import com.grenadeMod.compat.weapon.WeaponHudLinkSavedData;
import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.init.CrustyChunksModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public final class MineClusterControlSupport {
    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");
    private static final ResourceLocation ORDINANCE_THRUSTER_ID = new ResourceLocation("crusty_chunks", "ordinance_thruster");
    private static final ResourceLocation ORDINANCE_FINS_ID = new ResourceLocation("crusty_chunks", "ordinance_fins");

    private MineClusterControlSupport() {}

    public static int clampChannel(int ch) {
        if (ch < 0) return 0;
        return Math.min(ch, 9);
    }

    public static double readChannel(CompoundTag tag) {
        if (tag == null) return 0.0D;
        try {
            if (tag.contains("Channel")) return tag.getDouble("Channel");
        } catch (Throwable ignored) {}
        try {
            if (tag.contains("WeaponChannel")) return tag.getDouble("WeaponChannel");
        } catch (Throwable ignored) {}
        return 0.0D;
    }

    public static BlockPos readControlPos(CompoundTag tag) {
        if (tag == null) return null;
        try {
            if (tag.contains("ControlPos")) return BlockPos.of(tag.getLong("ControlPos"));
        } catch (Throwable ignored) {}
        try {
            if (tag.contains("WeaponControlPos")) return BlockPos.of(tag.getLong("WeaponControlPos"));
        } catch (Throwable ignored) {}
        try {
            if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
                return BlockPos.containing(tag.getDouble("ControlX"), tag.getDouble("ControlY"), tag.getDouble("ControlZ"));
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static double readControlTrigger(BlockEntity controlBe, double channelValue) {
        if (controlBe == null) return 0.0D;
        return readControlTrigger(controlBe.getPersistentData(), channelValue);
    }

    public static double readControlTrigger(CompoundTag tag, double channelValue) {
        if (tag == null) return 0.0D;

        String exact = "Trigger" + channelValue;
        try {
            if (tag.contains(exact)) return tag.getDouble(exact);
        } catch (Throwable ignored) {}

        int ch = clampChannel((int) Math.floor(channelValue));
        String[] fallbacks = new String[]{
                "Trigger" + ch + ".0",
                "Trigger" + ch,
                "Trigger"
        };
        for (String key : fallbacks) {
            try {
                if (tag.contains(key)) return tag.getDouble(key);
            } catch (Throwable ignored) {}
        }
        return 0.0D;
    }

    public static Direction getLaunchDirection(BlockState state) {
        if (state == null) return Direction.NORTH;
        if (state.hasProperty(BlockStateProperties.ATTACH_FACE) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            AttachFace face = state.getValue(BlockStateProperties.ATTACH_FACE);
            if (face == AttachFace.FLOOR) return Direction.UP;
            if (face == AttachFace.CEILING) return Direction.DOWN;
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        return Direction.NORTH;
    }

    public static boolean matchesOrientation(BlockState a, BlockState b) {
        if (a == null || b == null) return false;
        if (!a.hasProperty(BlockStateProperties.ATTACH_FACE) || !a.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        if (!b.hasProperty(BlockStateProperties.ATTACH_FACE) || !b.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        return a.getValue(BlockStateProperties.ATTACH_FACE) == b.getValue(BlockStateProperties.ATTACH_FACE)
                && a.getValue(BlockStateProperties.HORIZONTAL_FACING) == b.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }

    public static boolean isMineClusterOrdinanceCore(Level level, BlockPos corePos) {
        return resolveMineClusterAssemblyCore(level, corePos) != null;
    }

    public static BlockPos resolveMineClusterAssemblyCore(Level level, BlockPos clickedPos) {
        if (level == null || clickedPos == null) return null;

        BlockState clickedState = level.getBlockState(clickedPos);
        if (clickedState.getBlock() == CrustyChunksModBlocks.ORDINANCE_CORE.get() && isMineClusterCoreState(level, clickedPos, clickedState)) {
            return clickedPos;
        }

        for (Direction d : Direction.values()) {
            BlockPos maybeCore = clickedPos.relative(d);
            BlockState coreState = level.getBlockState(maybeCore);
            if (coreState.getBlock() != CrustyChunksModBlocks.ORDINANCE_CORE.get()) continue;
            if (!isMineClusterCoreState(level, maybeCore, coreState)) continue;

            Direction launch = getLaunchDirection(coreState);
            BlockPos headPos = maybeCore.relative(launch);
            BlockPos rearPos = maybeCore.relative(launch.getOpposite());
            if (clickedPos.equals(headPos) || clickedPos.equals(rearPos)) {
                return maybeCore;
            }
        }

        return null;
    }

    private static boolean isMineClusterCoreState(Level level, BlockPos corePos, BlockState coreState) {
        Direction launch = getLaunchDirection(coreState);
        BlockPos headPos = corePos.relative(launch);
        BlockPos rearPos = corePos.relative(launch.getOpposite());
        BlockState headState = level.getBlockState(headPos);
        if (headState.getBlock() != MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get()) return false;
        if (!matchesOrientation(coreState, headState)) return false;
        ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(rearPos).getBlock());
        return ORDINANCE_THRUSTER_ID.equals(rearId) || ORDINANCE_FINS_ID.equals(rearId);
    }

    private static boolean isLinkerTool(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && (id.equals(LINKER_ID) || id.equals(MULTI_LINKER_ID));
    }

    private static BlockPos readSelectedControlPos(ItemStack held) {
        CompoundTag tag = held.getTag();
        if (tag == null || !tag.contains("SelectedX") || !tag.contains("SelectedY") || !tag.contains("SelectedZ")) return null;
        return BlockPos.containing(tag.getDouble("SelectedX"), tag.getDouble("SelectedY"), tag.getDouble("SelectedZ"));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLinkMineClusterAssembly(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        if (!isLinkerTool(held)) return;

        BlockPos controlPos = readSelectedControlPos(held);
        if (controlPos == null) return;

        BlockPos corePos = resolveMineClusterAssemblyCore(level, event.getPos());
        if (corePos == null) return;

        BlockEntity coreBe = level.getBlockEntity(corePos);
        if (coreBe == null) return;

        CompoundTag tag = coreBe.getPersistentData();
        boolean alreadyLinked = false;
        BlockPos prior = readControlPos(tag);
        if (prior != null) alreadyLinked = prior.equals(controlPos);

        tag.putDouble("ControlX", controlPos.getX());
        tag.putDouble("ControlY", controlPos.getY());
        tag.putDouble("ControlZ", controlPos.getZ());
        tag.putLong("ControlPos", controlPos.asLong());
        tag.putLong("WeaponControlPos", controlPos.asLong());
        coreBe.setChanged();

        if (level instanceof ServerLevel serverLevel) {
            int channel = clampChannel((int) Math.floor(readChannel(tag)));
            WeaponHudLinkSavedData.get(serverLevel).linkWeapon(controlPos, channel, corePos);
            serverLevel.scheduleTick(corePos, level.getBlockState(corePos).getBlock(), 1);
        }

        BlockState coreState = level.getBlockState(corePos);
        level.sendBlockUpdated(corePos, coreState, coreState, 3);
        if (!alreadyLinked) {
            player.displayClientMessage(Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD), true);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
