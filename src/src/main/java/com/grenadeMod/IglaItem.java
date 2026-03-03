package com.grenadeMod;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class IglaItem extends Item {
    public static final String NBT_LOADED = "Loaded";
    public static final ResourceLocation ROCKET_ID = new ResourceLocation("crusty_chunks", "seeker_spear_rocket");
    public static final ResourceLocation PROJECTILE_ID = new ResourceLocation("crusty_chunks", "seeker_spear_missile_projectile");
    public static final int CHARGE_TIME = 200; // 10 seconds

    public IglaItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        CompoundTag tag = stack.getOrCreateTag();

        if (tag.getBoolean(NBT_LOADED)) {
            if (level.isClientSide) {
                level.playLocalSound(player.getX(), player.getY(), player.getZ(),
                    ModSounds.SHORTSTOP_SEARCH_N_FIRE.get(), player.getSoundSource(), 1.0F, 1.0F, false);
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }

        return InteractionResultHolder.pass(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int count) {
        if (!(entity instanceof Player player)) return;
        
        int duration = this.getUseDuration(stack) - count;
        
        if (duration >= CHARGE_TIME) {
            if (!level.isClientSide) {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(PROJECTILE_ID);
                if (type != null) {
                    Entity missile = type.create(level);
                    if (missile instanceof Projectile projectile) {
                        projectile.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
                        projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 2.0F, 1.0F);
                        level.addFreshEntity(missile);

                        // Remove launcher from inventory
                        if (!player.getAbilities().instabuild) {
                            stack.shrink(1);
                        }
                        // Stop using the item
                        player.stopUsingItem();
                    }
                }
            } else {
                // Client side stop using item to sync animation
                player.stopUsingItem();
            }
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        // Sound will stop automatically if it's not looping and we stop using? 
        // Actually, searchnfire is 10s and we just finished. 
        // If they release early, we might want to stop the sound, but playLocalSound is fire-and-forget.
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        if (tag != null && tag.getBoolean(NBT_LOADED)) {
            tooltip.add(Component.literal("Loaded").withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.add(Component.literal("Empty").withStyle(ChatFormatting.RED));
        }
    }
}
