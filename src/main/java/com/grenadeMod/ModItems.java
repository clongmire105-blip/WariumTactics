package com.grenadeMod;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import com.grenadeMod.compat.asval.AsValAnimatedItem;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    public static final RegistryObject<Item> GRENADE = ITEMS.register(
            "grenade",
            () -> new Item(new Item.Properties())
    );

    public static final RegistryObject<Item> FLASHBANG = ITEMS.register(
            "flashbang",
            () -> new FlashbangItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> FLASHBANG_SHELL = ITEMS.register(
            "flashbang_shell",
            () -> new Item(new Item.Properties().stacksTo(4))
    );

    public static final RegistryObject<Item> INCENDIARY_GRENADE_SHELL = ITEMS.register(
            "incendiary_grenade_shell",
            () -> new Item(new Item.Properties().stacksTo(4))
    );

    public static final RegistryObject<Item> GAS_GRENADE_SHELL = ITEMS.register(
            "gas_grenade_shell",
            () -> new Item(new Item.Properties().stacksTo(4))
    );

    public static final RegistryObject<Item> GAS_GRENADE = ITEMS.register(
            "gas_grenade",
            () -> new GasGrenadeItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> POCKET_FLASHLIGHT = ITEMS.register(
            "pocket_flashlight",
            () -> new FlashlightItem(new Item.Properties().stacksTo(1))
    );

    public static final RegistryObject<Item> HEAVY_COMBAT_HELMET = ITEMS.register(
            "heavy_combat_helmet",
            () -> new HeavyCombatHelmetItem(ModArmorMaterials.HEAVY_COMBAT, net.minecraft.world.item.ArmorItem.Type.HELMET, new Item.Properties().durability(1024))
    );

    public static final RegistryObject<Item> LIGHTER = ITEMS.register(
            "lighter",
            () -> new net.minecraft.world.item.FlintAndSteelItem(new Item.Properties().durability(64))
    );

    public static final RegistryObject<Item> CIGARETTES = ITEMS.register(
            "cigarettes_box8",
            () -> new Item(new Item.Properties().durability(8))
    );

    public static final RegistryObject<Item> IGLA = ITEMS.register(
            "igla",
            () -> new IglaItem(new Item.Properties().stacksTo(1))
    );


    // NEW AMMO: 4-gauge buckshot
    public static final RegistryObject<Item> FOUR_GAUGE_BUCKSHOT = ITEMS.register(
            "four_gauge_buckshot",
            () -> new Item(new Item.Properties().stacksTo(16))
    );

    // NEW AMMO: 4-gauge empty shell (crafting base + ejected casing)
    public static final RegistryObject<Item> FOUR_GAUGE_EMPTY = ITEMS.register(
            "four_gauge_empty",
            () -> new Item(new Item.Properties().stacksTo(64))
    );

    // NEW AMMO: 4-gauge variants
    public static final RegistryObject<Item> FOUR_GAUGE_FLECHETTE = ITEMS.register(
            "four_gauge_flechette",
            () -> new Item(new Item.Properties().stacksTo(16))
    );

    public static final RegistryObject<Item> FOUR_GAUGE_ZVEZDA = ITEMS.register(
            "four_gauge_zvezda",
            () -> new Item(new Item.Properties().stacksTo(16))
    );

    public static final RegistryObject<Item> FOUR_GAUGE_SLUG = ITEMS.register(
            "four_gauge_slug",
            () -> new Item(new Item.Properties().stacksTo(16))
    );

    public static final RegistryObject<Item> KS23 = ITEMS.register(
            "ks23",
            Ks23AnimatedItem::new
    );


    public static final RegistryObject<Item> AS_VAL = ITEMS.register(
            "as_val",
            AsValAnimatedItem::new
    );


    public static final RegistryObject<Item> SMALL_FLAK_SHELL = ITEMS.register(
            "small_flak_shell",
            () -> new Item(new Item.Properties().stacksTo(16))
    );



    public static final RegistryObject<Item> ZOOM_LENS_UPGRADE = ITEMS.register(
            "zoom_lens_upgrade",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> NV_PHOTOCELL = ITEMS.register(
            "nv_photocell",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> LASER_DESIGNATOR = ITEMS.register(
            "laser_designator",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> REMOTE_WEAPONS_COMPUTER = ITEMS.register(
            "remote_weapons_computer",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> STEEL_HOUSING = ITEMS.register(
            "steel_housing",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    // Camera system: control keycard (links to RS Camera block)
    public static final RegistryObject<Item> CAMERA_CONTROL_CARD = ITEMS.register(
            "camera_control_card",
            () -> new com.grenadeMod.compat.rscamera.CameraControlCardItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}