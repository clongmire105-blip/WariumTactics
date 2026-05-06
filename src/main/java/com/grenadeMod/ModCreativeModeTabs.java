package com.grenadeMod;

import com.grenadeMod.compat.HydraRocketContent;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModCreativeModeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, grenadeMod.MODID);

    public static final RegistryObject<CreativeModeTab> WARIUM_TACTICS_TAB = CREATIVE_MODE_TABS.register("warium_tactics_tab",
            () -> CreativeModeTab.builder().icon(() -> new ItemStack(ModItems.FLASHBANG.get()))
                    .title(Component.translatable("creativetab.warium_tactics_tab"))
                    .displayItems((parameters, output) -> {
                        output.accept(ModItems.FLASHBANG.get());
                        output.accept(ModItems.FLASHBANG_SHELL.get());
                        output.accept(ModItems.INCENDIARY_GRENADE_SHELL.get());
                        output.accept(ModItems.GAS_GRENADE_SHELL.get());
                        output.accept(ModItems.GAS_GRENADE.get());
                        output.accept(ModItems.POCKET_FLASHLIGHT.get());
                        output.accept(ModItems.HEAVY_COMBAT_HELMET.get());
                        output.accept(ModItems.LIGHTER.get());
                        output.accept(ModItems.CIGARETTES.get());
                        output.accept(ModItems.IGLA.get());

                        // NEW AMMO
                        output.accept(ModItems.FOUR_GAUGE_BUCKSHOT.get());
                        output.accept(ModItems.FOUR_GAUGE_EMPTY.get());
                        output.accept(ModItems.FOUR_GAUGE_FLECHETTE.get());
                        output.accept(ModItems.FOUR_GAUGE_ZVEZDA.get());
                        output.accept(ModItems.FOUR_GAUGE_SLUG.get());

                        // KS-23 / AS VAL
                        output.accept(ModItems.KS23.get());
                        output.accept(ModItems.SMALL_FLAK_SHELL.get());

                        output.accept(ModItems.CAMERA_CONTROL_CARD.get());
                        output.accept(ModItems.ZOOM_LENS_UPGRADE.get());
                        output.accept(ModItems.NV_PHOTOCELL.get());
                        output.accept(ModItems.LASER_DESIGNATOR.get());
                        output.accept(ModItems.REMOTE_WEAPONS_COMPUTER.get());
                        output.accept(ModItems.STEEL_HOUSING.get());

                        output.accept(ModBlocks.RS_CAMERA_ITEM.get());
                        output.accept(ModBlocks.AIR_RAID_SIREN_ITEM.get());
                        output.accept(ModBlocks.DROP_FUEL_TANK_ITEM.get());
                        output.accept(com.grenadeMod.compat.StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_ITEM.get());
                        output.accept(com.grenadeMod.compat.MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_ITEM.get());
                        output.accept(com.grenadeMod.compat.MineClusterBombContent.CLUSTER_OF_MINES_ITEM.get());
                        output.accept(com.grenadeMod.compat.HeavyMineBlock.HEAVY_LAND_MINE_ITEM.get());
                        output.accept(com.grenadeMod.compat.RedstoneTimerBlock.REDSTONE_TIMER_ITEM.get());
                        output.accept(HydraRocketContent.HYDRA_ROCKET_POD_ITEM.get());
                        output.accept(HydraRocketContent.HYDRA_ROCKET_CHAMBER_ITEM.get());
                        output.accept(HydraRocketContent.HYDRA_ROCKET.get());
                        output.accept(HydraRocketContent.HYDRA_WP_ROCKET.get());
                    }).build());

    public static void register(IEventBus eventBus) {
        CREATIVE_MODE_TABS.register(eventBus);
    }
}