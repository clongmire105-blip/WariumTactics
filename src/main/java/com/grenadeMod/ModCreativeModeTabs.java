package com.grenadeMod;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import net.minecraft.resources.ResourceLocation;

import java.util.Comparator;

public class ModCreativeModeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, grenadeMod.MODID);

    public static final RegistryObject<CreativeModeTab> WARIUM_TACTICS_TAB = CREATIVE_MODE_TABS.register("warium_tactics_tab",
            () -> CreativeModeTab.builder().icon(() -> new ItemStack(ModItems.FLASHBANG.get()))
                    .title(Component.translatable("creativetab.warium_tactics_tab"))
                    .displayItems((parameters, output) -> {
                        // Keep the tab complete automatically, including content that was
                        // previously hidden but is still registered by Warium Tactics.
                        ForgeRegistries.ITEMS.getValues().stream()
                                .filter(item -> {
                                    var id = ForgeRegistries.ITEMS.getKey(item);
                                    return id != null && grenadeMod.MODID.equals(id.getNamespace())
                                            && !isDecoration(id)
                                            && !isWip(id);
                                })
                                .sorted(Comparator.<net.minecraft.world.item.Item>comparingInt(
                                                item -> familyRank(ForgeRegistries.ITEMS.getKey(item)))
                                        .thenComparing(item -> ForgeRegistries.ITEMS.getKey(item).getPath()))
                                .forEach(output::accept);
                    }).build());

    public static final RegistryObject<CreativeModeTab> WARIUM_TACTICS_DECORATIONS_TAB =
            CREATIVE_MODE_TABS.register("warium_tactics_decorations_tab",
                    () -> CreativeModeTab.builder()
                            .icon(() -> new ItemStack(ModBlocks.GREEN_ENCASED_ROTORSHAFT_ITEM.get()))
                            .title(Component.translatable("creativetab.warium_tactics_decorations_tab"))
                            .displayItems((parameters, output) -> ForgeRegistries.ITEMS.getValues().stream()
                                    .filter(item -> {
                                        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
                                        return id != null && grenadeMod.MODID.equals(id.getNamespace())
                                                && isDecoration(id);
                                    })
                                    .sorted(Comparator.<net.minecraft.world.item.Item>comparingInt(
                                                    item -> decorationRank(ForgeRegistries.ITEMS.getKey(item)))
                                            .thenComparing(item -> ForgeRegistries.ITEMS.getKey(item).getPath()))
                                    .forEach(output::accept))
                            .build());

    public static final RegistryObject<CreativeModeTab> WARIUM_TACTICS_WIP_TAB =
            CREATIVE_MODE_TABS.register("warium_tactics_wip_tab",
                    () -> CreativeModeTab.builder()
                            .icon(() -> new ItemStack(ModBlocks.DOUBLE_AUTOCANNON_SLAB_WING_ITEM.get()))
                            .title(Component.translatable("creativetab.warium_tactics_wip_tab"))
                            .displayItems((parameters, output) -> ForgeRegistries.ITEMS.getValues().stream()
                                    .filter(item -> {
                                        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
                                        return id != null && grenadeMod.MODID.equals(id.getNamespace())
                                                && isWip(id);
                                    })
                                    .sorted(Comparator.comparing(item -> ForgeRegistries.ITEMS.getKey(item).getPath()))
                                    .forEach(output::accept))
                            .build());

    private static boolean isDecoration(ResourceLocation id) {
        String path = id.getPath();
        return path.startsWith("offset_era_")
                || path.endsWith("_encased_rotorshaft")
                || path.endsWith("_vertical_stabilizer")
                || path.endsWith("_horizontal_stabilizer")
                || path.endsWith("_slab_stabilizer")
                || path.endsWith("_countermeasure_dispenser");
    }

    private static boolean isWip(ResourceLocation id) {
        return switch (id.getPath()) {
            case "double_autocannon_barrel_slab",
                    "double_autocannon_slab_wing",
                    "vertical_double_autocannon_barrel_slab",
                    "vertical_double_autocannon_slab_wing",
                    "aluminum_autocannon_barrel_slab",
                    "aluminum_double_autocannon_barrel_slab",
                    "vertical_aluminum_double_autocannon_barrel_slab" -> true;
            default -> false;
        };
    }

    private static int decorationRank(ResourceLocation id) {
        String path = id.getPath();
        if (path.endsWith("_encased_rotorshaft")) return 0;
        if (path.endsWith("_vertical_stabilizer") || path.endsWith("_horizontal_stabilizer")
                || path.endsWith("_slab_stabilizer")) return 1;
        if (path.endsWith("_countermeasure_dispenser")) return 2;
        if (path.startsWith("offset_era_")) return 99;
        return 50;
    }

    private static int familyRank(ResourceLocation id) {
        String path = id.getPath();
        if (path.contains("camera") || path.contains("laser_designator") || path.contains("zoom_lens")
                || path.contains("photocell") || path.contains("remote_weapons") || path.contains("steel_housing")) return 0;
        if (path.contains("tv_ordinance") || path.contains("ordinance_heavy")) return 1;
        if (path.contains("cluster") || path.contains("mine_cluster")) return 2;
        if (path.contains("autocannon") || path.contains("hydra") || path.contains("encased_rotorshaft")
                || path.contains("stabilizer")) return 3;
        if (path.contains("mine") || path.equals("claymore") || path.startsWith("c4")) return 4;
        if (path.contains("grenade") || path.contains("flashbang")) return 5;
        if (path.contains("illumination") || path.contains("flare")) return 6;
        if (path.contains("gauge") || path.equals("ks23")) return 7;
        if (path.contains("helmet") || path.contains("lighter") || path.contains("cigarette") || path.contains("flashlight")) return 8;
        return 9;
    }

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}
