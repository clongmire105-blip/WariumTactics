package com.grenadeMod;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.compat.laserdesignator.LaserDesignatorScopeItem;
import com.grenadeMod.compat.rscamera.CameraUpgradeItem;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The catalogue of ordinary inventory items owned by this mod.
 *
 * <p>Each {@link RegistryObject} is a named promise to Forge: the lambda next
 * to it tells Forge how to create the item later, during registration.  The
 * registration name (for example {@code "flashbang"}) is the stable ID used
 * by commands, recipes, save files, and resource JSON.</p>
 */
public class ModItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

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
            () -> new com.grenadeMod.compat.LighterItem(new Item.Properties().durability(64))
    );

    public static final RegistryObject<Item> CIGARETTES = ITEMS.register(
            "cigarettes_box8",
            () -> new Item(new Item.Properties().durability(8))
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

    public static final RegistryObject<Item> ILLUMINATION_POWDER = ITEMS.register(
            "illumination_powder",
            () -> new Item(new Item.Properties().stacksTo(32))
    );

    public static final RegistryObject<Item> ILLUMINATION_FLARE_CHARGE = ITEMS.register(
            "illumination_flare_charge",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> ILLUMINATION_MORTAR_SHELL = ITEMS.register(
            "illumination_mortar_shell",
            () -> new Item(new Item.Properties().stacksTo(4).rarity(Rarity.UNCOMMON))
    );

    public static final RegistryObject<Item> ILLUMINATION_ARTILLERY_SHELL = ITEMS.register(
            "illumination_artillery_shell",
            () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );



    public static final RegistryObject<Item> ZOOM_LENS_UPGRADE = ITEMS.register(
            "zoom_lens_upgrade",
            () -> new CameraUpgradeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    "Enables variable zoom in camera view.")
    );

    public static final RegistryObject<Item> NV_PHOTOCELL = ITEMS.register(
            "nv_photocell",
            () -> new CameraUpgradeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    "Enables night vision in camera view.")
    );

    public static final RegistryObject<Item> LASER_DESIGNATOR = ITEMS.register(
            "laser_designator",
            () -> new CameraUpgradeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    "Enables laser designation and FM target sharing.")
    );

    public static final RegistryObject<Item> LASER_DESIGNATOR_SCOPE = ITEMS.register(
            "laser_designator_scope",
            () -> new LaserDesignatorScopeItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE))
    );

    public static final RegistryObject<Item> REMOTE_WEAPONS_COMPUTER = ITEMS.register(
            "remote_weapons_computer",
            () -> new CameraUpgradeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    "Enables linked remote-weapon control and guidance.")
    );

    public static final RegistryObject<Item> STEEL_HOUSING = ITEMS.register(
            "steel_housing",
            () -> new CameraUpgradeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON),
                    "Reinforces the camera with steel armor.")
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
