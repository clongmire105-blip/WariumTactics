package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class MineClusterWarheadContent {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);

    public static final RegistryObject<Block> ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK =
            BLOCKS.register("ordinance_mine_cluster_warhead_block", StrikeWarheadContent.StrikeWarheadBlock::new);

    public static final RegistryObject<Item> ORDINANCE_MINE_CLUSTER_WARHEAD_ITEM = ITEMS.register("ordinance_mine_cluster_warhead",
            () -> new BlockItem(ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get(), new Item.Properties()) {
                @Override public String getDescriptionId() { return "item." + grenadeMod.MODID + ".ordinance_mine_cluster_warhead"; }
            });

    @SubscribeEvent
    public static void onBuildCreativeTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SEARCH) event.accept(ORDINANCE_MINE_CLUSTER_WARHEAD_ITEM.get());
    }
}
