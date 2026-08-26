package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Handheld spyglass-style laser designator for painting Valkyrien Skies ships.
 * The server owns all target acquisition and lock/cooldown state; the client only renders HUD feedback.
 */
public class LaserDesignatorScopeItem extends Item {
    public LaserDesignatorScopeItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPYGLASS;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private final net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer =
                    new com.grenadeMod.client.render.SoflamItemRenderer();

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer;
            }
        });
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> SoflamFrequencyScreen.open(hand));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
                int remaining = LaserDesignationServerEvents.estimateCooldownTicks(serverPlayer);
                ModNetworking.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> serverPlayer),
                        new LaserDesignationStatusS2CPacket(LaserDesignationStatusS2CPacket.COOLDOWN, 0,
                                LaserDesignationServerEvents.LOCK_TICKS, remaining, ""));
            }
            return InteractionResultHolder.fail(stack);
        }

        player.startUsingItem(hand);
        player.playSound(SoundEvents.SPYGLASS_USE, 1.0F, 1.0F);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            LaserDesignationServerEvents.forceLost(player, true);
        }
        entity.playSound(SoundEvents.SPYGLASS_STOP_USING, 1.0F, 1.0F);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("FM " + LaserFrequency.get(stack) + " Hz").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Hold use for TV optics and laser ranging.").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Left-click while aiming to paint or abort the reticle point.").withStyle(ChatFormatting.DARK_AQUA));
        tooltip.add(Component.literal("Shift-use to configure FM frequency.").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("Losing paint applies a 16 second cooldown.").withStyle(ChatFormatting.RED));
    }
}
