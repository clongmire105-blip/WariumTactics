package com.grenadeMod;

import com.grenadeMod.compat.HydraRocketContent;
import com.grenadeMod.compat.MineClusterBombContent;
import com.grenadeMod.compat.MineClusterWarheadContent;
import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.compat.tvmissile.TvOrdinanceContent;
import com.grenadeMod.compat.VsExplosionForcePatcher;
import com.grenadeMod.config.WariumTacticsServerConfig;
import com.grenadeMod.config.WariumTacticsClientConfig;
import software.bernie.geckolib.GeckoLib;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

import net.minecraft.world.item.CreativeModeTabs;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * The mod's Forge entry point.
 *
 * <p>Forge creates one instance during startup because of {@code @Mod}.  The
 * constructor does not run gameplay code; it supplies Forge with deferred
 * catalogues and listeners so Minecraft can create this mod's content at the
 * correct point in its loading sequence.</p>
 */
@Mod(grenadeMod.MODID)
public class grenadeMod {
    public static final String MODID = "wariumtactics";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** Connects every top-level feature to Forge's loading and event systems. */
    public grenadeMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // GeckoLib is required for animated gun items
        GeckoLib.initialize();

        // Server config (config/wariumtactics-server.toml)
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, WariumTacticsServerConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, WariumTacticsClientConfig.SPEC);


        // Register Radar Slug Filter (menus + packets via common setup)
        com.grenadeMod.compat.RadarSlugFilterFeature.init(modEventBus);

        // Register Radar Transponder (menus + packets via common setup)
        com.grenadeMod.compat.RadarTransponderFeature.init(modEventBus);

        // RS camera upgrade menu
        com.grenadeMod.compat.rscamera.RsCameraUpgradeMenu.init(modEventBus);

        // Turret gravity menu
        com.grenadeMod.compat.turret.TurretGravityFeature.init(modEventBus);

        // Register standard items
        ModItems.register(modEventBus);

        // Register new blocks
        ModBlocks.register(modEventBus);

        // Register creative tabs
        ModCreativeModeTabs.register(modEventBus);

        // Register sounds
        ModSounds.register(modEventBus);

        // Register effects
        ModMobEffects.register(modEventBus);

        // Register entities
        ModEntities.register(modEventBus);

        // Register Strike Warhead content
        StrikeWarheadContent.BLOCKS.register(modEventBus);
        StrikeWarheadContent.ITEMS.register(modEventBus);

        // Register TV-guided ordinance nose content
        TvOrdinanceContent.BLOCKS.register(modEventBus);
        TvOrdinanceContent.ITEMS.register(modEventBus);

        // Register Mine Cluster content
        MineClusterWarheadContent.BLOCKS.register(modEventBus);
        MineClusterWarheadContent.ITEMS.register(modEventBus);
        MineClusterBombContent.BLOCKS.register(modEventBus);
        MineClusterBombContent.ITEMS.register(modEventBus);
        MineClusterBombContent.BLOCK_ENTITIES.register(modEventBus);

        // Register Hydra rocket pod content
        HydraRocketContent.BLOCKS.register(modEventBus);
        HydraRocketContent.ITEMS.register(modEventBus);
        HydraRocketContent.BLOCK_ENTITIES.register(modEventBus);
        HydraRocketContent.ENTITIES.register(modEventBus);
        HydraRocketContent.PARTICLES.register(modEventBus);

        // Register the Redstone Timer
        com.grenadeMod.compat.RedstoneTimerBlock.BLOCKS.register(modEventBus);
        com.grenadeMod.compat.RedstoneTimerBlock.ITEMS.register(modEventBus);
        com.grenadeMod.compat.RedstoneTimerBlock.BLOCK_ENTITIES.register(modEventBus);
        com.grenadeMod.compat.RedstoneTimerBlock.MENUS.register(modEventBus);

        // Register Networking (your existing channel)
        com.grenadeMod.compat.ModNetworking.register();

        // Register VS Explosion Patcher (common setup)
        modEventBus.addListener(VsExplosionForcePatcher::onCommonSetup);

        // Add the listener for creative tabs
        modEventBus.addListener(this::addCreative);

        MinecraftForge.EVENT_BUS.register(this);
    }

    /**
     * Forge calls this while it is filling a creative-inventory tab.  This mod
     * currently uses its own tab, so no items need to be inserted into a
     * vanilla tab here.
     */
    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        // Items are now in their own tab
    }
}
