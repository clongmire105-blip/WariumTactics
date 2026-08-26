package com.grenadeMod.compat;

import com.grenadeMod.ModCreativeModeTabs;
import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Self-contained registration for the Claymore so this overlay does not need to overwrite the
 * main ModBlocks/ModItems/creative-tab files from other patches.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClaymoreContent {
    public static final ResourceLocation CLAYMORE_ID = new ResourceLocation(grenadeMod.MODID, "claymore");

    private static Block claymoreBlock;

    private ClaymoreContent() {
    }

    @SubscribeEvent
    public static void registerContent(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            claymoreBlock = new ClaymoreBlock();
            helper.register(CLAYMORE_ID, claymoreBlock);
        });

        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            Block block = claymoreBlock != null ? claymoreBlock : ForgeRegistries.BLOCKS.getValue(CLAYMORE_ID);
            if (block != null) {
                helper.register(CLAYMORE_ID, new BlockItem(block, new Item.Properties()) {
                    @Override
                    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
                        tooltip.add(Component.literal("EXPLODES IF BLOCKS ARE PLACED IN FRONT OF IT")
                                .withStyle(ChatFormatting.DARK_RED));
                    }
                });
            }
        });
    }

    @SubscribeEvent
    public static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        // Hidden from the Warium Tactics creative tab. The block remains registered for existing worlds and command access.
    }
}
