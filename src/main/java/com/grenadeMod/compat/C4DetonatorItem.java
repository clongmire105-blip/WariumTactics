package com.grenadeMod.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

public class C4DetonatorItem extends Item {
    public C4DetonatorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        playBeep(level, player);

        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            C4Tracker.DetonationResult result = C4Tracker.detonateWithinRange((net.minecraft.server.level.ServerPlayer) player);
            if (result.detonated() <= 0 && result.activeBefore() > 0 && result.outOfRange() > 0) {
                player.displayClientMessage(Component.literal("Out of detonation range!").withStyle(ChatFormatting.RED), true);
            } else if (result.detonated() <= 0) {
                player.displayClientMessage(Component.literal("You have not placed any C4.").withStyle(ChatFormatting.RED), true);
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        player.getCooldowns().addCooldown(this, 10);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int active = C4ActiveCountState.getActiveCount();
        tooltip.add(Component.literal(active + "/4 C4 active").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Must be within 50 blocks to detonate, charges destroyed upon death")
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void playBeep(Level level, Player player) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "beep"));
        if (sound != null) {
            level.playSound(null, player.blockPosition(), sound, SoundSource.PLAYERS, 0.9F, 1.0F);
        }
    }
}
