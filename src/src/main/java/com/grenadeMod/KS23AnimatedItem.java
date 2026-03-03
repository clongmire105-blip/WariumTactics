package com.grenadeMod;

import com.grenadeMod.client.render.KS23ItemExtensions;
import net.mcreator.crustychunks.procedures.GunCooldownOverrideProcedure;
import net.mcreator.crustychunks.procedures.RiflehandtickProcedure;
import net.mcreator.crustychunks.procedures.ShotgunActionScriptProcedure;
import net.mcreator.crustychunks.procedures.ShotgunFireScriptProcedure;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

public class KS23AnimatedItem extends Item implements GeoItem {

    // Warium-style NBT keys (matches crusty_chunks shotgun conventions)
    public static final String NBT_AMMO = "Ammo"; // stored as double in Warium
    public static final String NBT_TYPE = "Type"; // "BU" for buckshot in Warium
    public static final String TYPE_BUCKSHOT = "BU";

    // Internal tube capacity for KS-23
    public static final int CAPACITY = 4;

    // Ammo item used for buckshot (Warium's shotgun shell)
    public static final ResourceLocation BUCKSHOT_ITEM_ID = new ResourceLocation("crusty_chunks", "shotgun_shell");

    // Placeholder reload sound (Warium pump shotgun reload)
    public static final ResourceLocation RELOAD_SOUND_ID = new ResourceLocation("crusty_chunks", "shotgunreload");

    // Simple GeckoLib animation procedure hook (mirrors Warium's pattern)
    public String animationprocedure = "empty";
    private String prevAnim = "empty";
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public KS23AnimatedItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return false;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        // This is what actually enables the GeoItemRenderer (3D) instead of a 2D sprite
        consumer.accept(new KS23ItemExtensions());
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "procedureController", 0, (AnimationState<KS23AnimatedItem> state) -> {
            if (!"empty".equals(this.animationprocedure) && !this.animationprocedure.equals(this.prevAnim)) {
                final String anim = this.animationprocedure;
                this.prevAnim = anim;

                // Clear immediately; controller will keep playing the animation it was set to
                this.animationprocedure = "empty";

                // GeckoLib 4.x: set the animation directly
                return state.setAndContinue(RawAnimation.begin().thenPlay(anim));
            }

            return state.setAndContinue(RawAnimation.begin().thenLoop("idle"));
        }));

        controllers.add(new AnimationController<>(this, "idleController", 0, state ->
                state.setAndContinue(RawAnimation.begin().thenLoop("idle"))
        ));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // Reuse Warium's shotgun fire script (behavior parity)
        if (!level.isClientSide) {
            try {
                ShotgunFireScriptProcedure.execute((LevelAccessor) level, player.getX(), player.getY(), player.getZ(), player, stack);
            } catch (Throwable ignored) {
            }
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        // Reuse Warium's pump/action script on swing
        if (!entity.level().isClientSide) {
            try {
                ShotgunActionScriptProcedure.execute((LevelAccessor) entity.level(), entity.getX(), entity.getY(), entity.getZ(), entity, stack);
            } catch (Throwable ignored) {
            }
        }
        return super.onEntitySwing(stack, entity);
    }

    @Override
    public void inventoryTick(ItemStack itemstack, Level world, Entity entity, int slot, boolean selected) {
        super.inventoryTick(itemstack, world, entity, slot, selected);
        // keep Warium tick behaviors similar
        if (!world.isClientSide) {
            try {
                RiflehandtickProcedure.execute(entity);
            } catch (Throwable ignored) {
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
        super.appendHoverText(stack, level, tooltipComponents, isAdvanced);

        int ammo = getAmmo(stack);
        tooltipComponents.add(Component.literal("Ammo: " + ammo + "/" + CAPACITY).withStyle(ChatFormatting.GRAY));
        tooltipComponents.add(Component.literal("Uses: Warium Buckshot").withStyle(ChatFormatting.DARK_GRAY));
    }

    // =========================================================
    // Reload logic (called by your reload packet)
    // =========================================================

    public static void handleReload(ServerLevel level, Player player) {
        ItemStack gun = player.getMainHandItem();
        if (!(gun.getItem() instanceof KS23AnimatedItem)) return;

        ItemStack offhand = player.getOffhandItem();

        // If offhand has buckshot shells: load 1 shell into tube up to CAPACITY
        if (!offhand.isEmpty() && offhand.getItem() == ForgeRegistries.ITEMS.getValue(BUCKSHOT_ITEM_ID)) {
            int ammo = getAmmo(gun);
            if (ammo >= CAPACITY) return;

            setAmmo(gun, ammo + 1);
            setType(gun, TYPE_BUCKSHOT);

            offhand.shrink(1);

            playReloadSound(level, player);
            return;
        }

        // If offhand empty: unload 1 shell (drop) if ammo > 0
        if (offhand.isEmpty()) {
            int ammo = getAmmo(gun);
            if (ammo <= 0) return;

            setAmmo(gun, ammo - 1);

            ItemStack shell = new ItemStack(ForgeRegistries.ITEMS.getValue(BUCKSHOT_ITEM_ID));
            ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(), shell);
            level.addFreshEntity(drop);

            playReloadSound(level, player);
        }
    }

    private static void playReloadSound(LevelAccessor level, Player player) {
        SoundEvent snd = ForgeRegistries.SOUND_EVENTS.getValue(RELOAD_SOUND_ID);
        if (snd != null && level instanceof Level lvl) {
            lvl.playSound(null, player.blockPosition(), snd, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    // =========================================================
    // NBT helpers
    // =========================================================

    private static int getAmmo(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        // Warium stores as double; read safely either way
        if (tag.contains(NBT_AMMO, 6)) { // DOUBLE
            return (int) tag.getDouble(NBT_AMMO);
        }
        if (tag.contains(NBT_AMMO, 3)) { // INT
            return tag.getInt(NBT_AMMO);
        }
        return 0;
    }

    private static void setAmmo(ItemStack stack, int ammo) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putDouble(NBT_AMMO, ammo);
    }

    private static void setType(ItemStack stack, String type) {
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(NBT_TYPE, type);
    }
}
