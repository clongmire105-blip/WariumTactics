package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Set;

/** Extends Warium's paint gun to the color-variant block families. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ColoredBlockPaintHandler {
    private static final ResourceLocation PAINT_TOOL = new ResourceLocation("crusty_chunks", "paint_tool");
    private static final Set<String> COLORS = Set.of(
            "black", "blue", "brown", "cyan", "gray", "green", "light_blue", "light_gray",
            "lime", "magenta", "orange", "pink", "purple", "red", "white", "yellow");

    private ColoredBlockPaintHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack paintGun = event.getItemStack();
        if (!PAINT_TOOL.equals(ForgeRegistries.ITEMS.getKey(paintGun.getItem()))) return;

        CompoundTag toolTag = paintGun.getOrCreateTag();
        String color = toolTag.getString("Color").toLowerCase(java.util.Locale.ROOT);
        if ((!COLORS.contains(color) && !"remove".equals(color)) || toolTag.getDouble("Fluid") < 1.0D) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState oldState = level.getBlockState(pos);
        ResourceLocation oldId = ForgeRegistries.BLOCKS.getKey(oldState.getBlock());
        ResourceLocation targetId = targetFor(oldId, color);
        if (targetId == null) return;

        Block targetBlock = ForgeRegistries.BLOCKS.getValue(targetId);
        if (targetBlock == null || targetBlock == oldState.getBlock()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) return;

        BlockEntity oldEntity = level.getBlockEntity(pos);
        CompoundTag blockEntityData = oldEntity == null ? null : oldEntity.saveWithoutMetadata();
        BlockState targetState = copySharedProperties(oldState, targetBlock.defaultBlockState());
        level.setBlock(pos, targetState, Block.UPDATE_ALL);

        if (blockEntityData != null) {
            BlockEntity targetEntity = level.getBlockEntity(pos);
            if (targetEntity != null) {
                targetEntity.load(blockEntityData);
                targetEntity.setChanged();
            }
        }

        toolTag.putDouble("Fluid", toolTag.getDouble("Fluid") - 1.0D);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.SPLASH,
                    pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                    5, 0.3D, 0.3D, 0.3D, 0.0D);
        }
        level.playSound(null, pos, SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.BLOCKS,
                1.0F, 0.7F + level.getRandom().nextFloat() * 0.3F);
    }

    private static ResourceLocation targetFor(ResourceLocation oldId, String color) {
        if (oldId == null) return null;
        String namespace = oldId.getNamespace();
        String path = oldId.getPath();

        String family = null;
        if ("valkyrien_warium".equals(namespace) && "encased_rotorshaft".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.endsWith("_encased_rotorshaft")) {
            family = "encased_rotorshaft";
        } else if ("valkyrien_warium".equals(namespace) && "vertical_wing".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.endsWith("_vertical_stabilizer")) {
            family = "vertical_stabilizer";
        } else if ("valkyrien_warium".equals(namespace) && "horizontal_stabilizer".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.endsWith("_horizontal_stabilizer")) {
            family = "horizontal_stabilizer";
        } else if ("valkyrien_warium".equals(namespace) && "slab_stabilizer".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.endsWith("_slab_stabilizer")) {
            family = "slab_stabilizer";
        } else if ("crusty_chunks".equals(namespace) && "countermeasure_dispenser".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.endsWith("_countermeasure_dispenser")) {
            family = "countermeasure_dispenser";
        } else if ("crusty_chunks".equals(namespace) && "offset_era_4".equals(path)
                || grenadeMod.MODID.equals(namespace) && path.startsWith("offset_era_")) {
            if ("green".equals(color)) return new ResourceLocation("crusty_chunks", "offset_era_4");
            return new ResourceLocation(grenadeMod.MODID,
                    "offset_era_" + ("remove".equals(color) ? "steel" : color));
        }

        if (family == null) return null;
        if ("remove".equals(color)) {
            return switch (family) {
                case "encased_rotorshaft", "vertical_stabilizer", "horizontal_stabilizer", "slab_stabilizer" ->
                        new ResourceLocation("valkyrien_warium", switch (family) {
                            case "vertical_stabilizer" -> "vertical_wing";
                            default -> family;
                        });
                case "countermeasure_dispenser" -> new ResourceLocation("crusty_chunks", family);
                default -> null;
            };
        }
        return new ResourceLocation(grenadeMod.MODID, color + "_" + family);
    }

    private static BlockState copySharedProperties(BlockState source, BlockState target) {
        BlockState result = target;
        for (Property<?> sourceProperty : source.getProperties()) {
            Property<?> targetProperty = target.getBlock().getStateDefinition().getProperty(sourceProperty.getName());
            if (targetProperty != null) result = copyProperty(source, result, sourceProperty, targetProperty);
        }
        return result;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copyProperty(BlockState source, BlockState target,
                                           Property sourceProperty, Property targetProperty) {
        String serialized = sourceProperty.getName(source.getValue(sourceProperty));
        return (BlockState) targetProperty.getValue(serialized)
                .map(value -> target.setValue(targetProperty, (Comparable) value))
                .orElse(target);
    }
}
