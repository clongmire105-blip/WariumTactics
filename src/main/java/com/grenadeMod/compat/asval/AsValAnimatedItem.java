package com.grenadeMod.compat.asval;

import com.grenadeMod.client.asval.AsValAnimatedItemRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.mcreator.crustychunks.init.CrustyChunksModItems;
import net.mcreator.crustychunks.procedures.AmmoCount30Procedure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

public class AsValAnimatedItem extends Item implements GeoItem {
    public static final float AS_VAL_FP_SCALE_MULT = 20.0f;

    public static final String NBT_AIMING = "AsValAiming";
    public static final String NBT_LOADED = "Loaded";
    public static final String NBT_AMMO = "Ammo";
    public static final String NBT_TYPE = "Type";
    public static final String NBT_ACTION = "action";
    public static final String WARIUM_TYPE_EMPTY = "NULL";
    public static final String WARIUM_TYPE_STEALTH = "ST";
    public static final String NBT_CLIENT_ANIM_END = "asValClientAnimEnd";
    public static final String NBT_GECKO_ANIM = "asValGeckoAnim";
    public static final String NBT_GECKO_PLAYING = "asValGeckoPlaying";
    public static final String NBT_ANIM_SEQ = "asValAnimSeq";
    public static final String NBT_ACTIVE_LOOP = "asValActiveLoop";

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation ADS_HOLD = RawAnimation.begin().thenPlayAndHold("ADS-Hold");

    public enum ReloadAction {
        NONE,
        LOAD,
        UNLOAD
    }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public AsValAnimatedItem() {
        super(new Properties().stacksTo(1).rarity(Rarity.COMMON));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return false;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        super.initializeClient(consumer);
        consumer.accept(new IClientItemExtensions() {
            private final BlockEntityWithoutLevelRenderer renderer = new AsValAnimatedItemRenderer();

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer;
            }

            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                if (!stack.isEmpty() && hand == InteractionHand.MAIN_HAND && entity.getMainHandItem() == stack) {
                    return HumanoidModel.ArmPose.BOW_AND_ARROW;
                }
                return HumanoidModel.ArmPose.EMPTY;
            }

            @Override
            public boolean applyForgeHandTransform(PoseStack poseStack,
                                                   LocalPlayer player,
                                                   HumanoidArm arm,
                                                   ItemStack stack,
                                                   float partialTick,
                                                   float equipProcess,
                                                   float swingProcess) {
                int dir = arm == HumanoidArm.RIGHT ? 1 : -1;
                poseStack.translate(dir * 0.56f, -0.52f, -0.72f);

                if (player.getMainHandItem() == stack) {
                    float scale = 0.05f * AS_VAL_FP_SCALE_MULT;
                    poseStack.scale(scale, scale, scale);
                }

                return true;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "mainController", 0, state -> {
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            if (stack == null) {
                state.getController().setAnimation(IDLE);
                return PlayState.CONTINUE;
            }

            CompoundTag tag = stack.getOrCreateTag();
            String requested = tag.getString(NBT_GECKO_ANIM);
            String playing = tag.getString(NBT_GECKO_PLAYING);
            long seq = tag.getLong(NBT_ANIM_SEQ);
            long seen = tag.getLong(NBT_ANIM_SEQ + "Seen");
            long endTick = tag.getLong(NBT_CLIENT_ANIM_END);
            AnimationController<?> controller = state.getController();

            if (seq != seen && hasAnim(requested)) {
                tag.putLong(NBT_ANIM_SEQ + "Seen", seq);
                tag.putString(NBT_GECKO_PLAYING, requested);
                tag.putString(NBT_GECKO_ANIM, "empty");
                tag.putString(NBT_ACTIVE_LOOP, "");
                controller.forceAnimationReset();
                controller.setAnimation(oneShot(requested));
                return PlayState.CONTINUE;
            }

            if (hasAnim(playing)) {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null) {
                    long now = mc.level.getGameTime();
                    if (endTick > 0 && now < endTick) {
                        return PlayState.CONTINUE;
                    }
                }

                tag.putString(NBT_GECKO_PLAYING, "empty");
            }

            boolean aiming = tag.getBoolean(NBT_AIMING);
            String desiredLoop = aiming ? "ADS-Hold" : "idle";
            String activeLoop = tag.getString(NBT_ACTIVE_LOOP);

            if (!desiredLoop.equals(activeLoop)) {
                tag.putString(NBT_ACTIVE_LOOP, desiredLoop);
                controller.forceAnimationReset();
                controller.setAnimation(aiming ? ADS_HOLD : IDLE);
            }

            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, java.util.List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        String ammoText = AmmoCount30Procedure.execute(stack);
        if (ammoText == null || ammoText.isEmpty()) {
            return;
        }

        for (String line : ammoText.split("\n")) {
            if (!line.isEmpty()) {
                tooltip.add(Component.literal(line));
            }
        }
    }

    public static ReloadAction determineReloadAction(ItemStack gunStack, ItemStack offhandStack) {
        if (gunStack == null || gunStack.isEmpty()) {
            return ReloadAction.NONE;
        }

        CompoundTag gunTag = gunStack.getOrCreateTag();
        boolean loaded = gunTag.getBoolean(NBT_LOADED);
        if (loaded) {
            return offhandStack == null || offhandStack.isEmpty() ? ReloadAction.UNLOAD : ReloadAction.NONE;
        }

        return isAcceptedMagazine(offhandStack) ? ReloadAction.LOAD : ReloadAction.NONE;
    }

    public static boolean isAcceptedMagazine(ItemStack stack) {
        if (!isMediumMagazine(stack)) {
            return false;
        }

        double ammo = getMagazineAmmo(stack);
        if (ammo <= 0.0D) {
            return true;
        }

        return WARIUM_TYPE_STEALTH.equals(getMagazineType(stack));
    }

    public static boolean isMediumMagazine(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() == CrustyChunksModItems.MEDIUM_MAGAZINE.get();
    }

    public static double getMagazineAmmo(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0.0D;
        }

        return Math.max(0.0D, stack.getOrCreateTag().getDouble(NBT_AMMO));
    }

    public static String getMagazineType(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return WARIUM_TYPE_EMPTY;
        }

        return normalizeType(stack.getOrCreateTag().getString(NBT_TYPE), getMagazineAmmo(stack));
    }

    public static ItemStack createMagazineFromGun(ItemStack gunStack) {
        ItemStack magazine = new ItemStack(CrustyChunksModItems.MEDIUM_MAGAZINE.get());
        CompoundTag magTag = magazine.getOrCreateTag();
        CompoundTag gunTag = gunStack.getOrCreateTag();
        double ammo = Math.max(0.0D, gunTag.getDouble(NBT_AMMO));
        String type = normalizeType(gunTag.getString(NBT_TYPE), ammo);
        magTag.putDouble(NBT_AMMO, ammo);
        magTag.putString(NBT_TYPE, type);
        return magazine;
    }

    public static void setGunMagazineData(ItemStack gunStack, boolean loaded, double ammo, String type) {
        CompoundTag tag = gunStack.getOrCreateTag();
        double clampedAmmo = Math.max(0.0D, ammo);
        tag.putBoolean(NBT_LOADED, loaded);
        tag.putDouble(NBT_AMMO, clampedAmmo);
        tag.putString(NBT_TYPE, normalizeType(type, clampedAmmo));
        tag.putBoolean(NBT_ACTION, loaded && clampedAmmo > 0.0D);
    }

    public static boolean gunHasMagazine(ItemStack gunStack) {
        return gunStack != null && !gunStack.isEmpty() && gunStack.getOrCreateTag().getBoolean(NBT_LOADED);
    }

    public static void clearTransientAnimState(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString(NBT_GECKO_ANIM, "");
        tag.putString(NBT_GECKO_PLAYING, "empty");
        tag.putString(NBT_ACTIVE_LOOP, "");
        tag.putLong(NBT_CLIENT_ANIM_END, 0L);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);
        if (stack == null || stack.isEmpty()) return;

        CompoundTag tag = stack.getOrCreateTag();
        long now = level.getGameTime();
        long animEnd = tag.getLong(NBT_CLIENT_ANIM_END);

        if (animEnd > 0L && now >= animEnd) {
            clearTransientAnimState(stack);
        }

        boolean wasSelected = tag.getBoolean("AsValWasSelected");
        if (selected && !wasSelected) {
            tag.putBoolean(NBT_AIMING, false);
            clearTransientAnimState(stack);
        }
        tag.putBoolean("AsValWasSelected", selected);
    }

    private static String normalizeType(String rawType, double ammo) {
        if (ammo <= 0.0D) {
            return WARIUM_TYPE_EMPTY;
        }

        if (rawType == null || rawType.isEmpty() || WARIUM_TYPE_EMPTY.equals(rawType)) {
            return WARIUM_TYPE_EMPTY;
        }

        return rawType;
    }

    public static boolean isBusy(ItemStack stack, long now) {
        return isActionBusy(stack, now);
    }

    public static boolean isActionBusy(ItemStack stack, long now) {
        if (stack == null || stack.isEmpty()) return false;
        CompoundTag tag = stack.getOrCreateTag();
        long endTick = tag.getLong(NBT_CLIENT_ANIM_END);
        if (endTick <= 0L || now >= endTick) {
            return false;
        }

        String queued = tag.getString(NBT_GECKO_ANIM);
        String playing = tag.getString(NBT_GECKO_PLAYING);
        return isBlockingAnimation(queued) || isBlockingAnimation(playing);
    }

    public static int durationTicksFor(String animKey) {
        if (animKey == null) return 10;
        return switch (animKey) {
            case "ADS" -> 15;
            case "UnADS" -> 12;
            case "ADS-Hold" -> 10;
            case "hipfire" -> 15;
            case "ADS-Fire" -> 42;
            case "reload" -> 49;
            case "unload" -> 36;
            default -> 10;
        };
    }

    public static long nextAnimSeq(CompoundTag tag) {
        long seq = tag.getLong(NBT_ANIM_SEQ) + 1L;
        tag.putLong(NBT_ANIM_SEQ, seq);
        return seq;
    }

    public static void primeClientOneShot(ItemStack stack, String animKey, long seq, long now) {
        if (stack == null || stack.isEmpty()) return;
        primeOneShot(stack.getOrCreateTag(), animKey, seq, now, durationTicksFor(animKey));
    }

    public static void primeServerOneShot(CompoundTag tag, String animKey, long seq, long now) {
        primeOneShot(tag, animKey, seq, now, durationTicksFor(animKey));
    }

    private static void primeOneShot(CompoundTag tag, String animKey, long seq, long now, int durationTicks) {
        tag.putLong(NBT_ANIM_SEQ, seq);
        tag.putString(NBT_GECKO_ANIM, animKey == null ? "" : animKey);
        tag.putString(NBT_GECKO_PLAYING, "empty");
        tag.putString(NBT_ACTIVE_LOOP, "");
        tag.putLong(NBT_CLIENT_ANIM_END, now + durationTicks);
    }

    private static boolean hasAnim(String key) {
        return key != null && !key.isEmpty() && !"empty".equals(key);
    }

    private static boolean isBlockingAnimation(String key) {
        return "ADS".equals(key)
                || "UnADS".equals(key)
                || "reload".equals(key)
                || "unload".equals(key);
    }

    private static RawAnimation oneShot(String key) {
        if ("ADS".equals(key) || "UnADS".equals(key)) {
            return RawAnimation.begin().thenPlayAndHold(key);
        }
        return RawAnimation.begin().thenPlay(key);
    }
}
