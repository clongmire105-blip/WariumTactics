package com.grenadeMod.compat.ks23;

import com.grenadeMod.client.ks23.Ks23AnimatedItemRenderer;
import com.grenadeMod.grenadeMod;
import com.grenadeMod.compat.ks23.Ks23AmmoBehavior;
import net.minecraft.ChatFormatting;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.server.level.ServerLevel;
import software.bernie.geckolib.animatable.GeoItem;
import java.util.List;
import java.util.function.Consumer;

import net.mcreator.crustychunks.procedures.GunCooldownOverrideProcedure;
import net.mcreator.crustychunks.procedures.RiflehandtickProcedure;
import net.minecraft.nbt.CompoundTag;

/**
 * KS-23 pump-action state machine + Gecko one-shots.
 *
 * Spec implemented:
 *  - R (offhand shell): reload one shell; locked until reload anim completes; no mixing ammo types
 *  - R (offhand empty): unload one shell; plays rack; locked until rack anim completes
 *  - LMB (offhand empty): rack when needed; locked until rack anim completes
 *  - RMB:
 *      - if needs rack: dryfire + idle only
 *      - if racked & ammo>0: fire anim once, consume 1, then needs rack again
 *      - if racked & ammo==0: dryfire + needs rack again
 *  - Actionbar displays X/4 Type; updates on load/unload/fire
 *  - NumLock ADS uses NBT_AIMING; idle controller loops "sight" when aiming in first-person
 */
public class Ks23AnimatedItem extends Item implements GeoItem {

    // Warium NBT keys
    public static final String NBT_AMMO = "Ammo"; // double
    public static final String NBT_TYPE = "Type"; // "BU","FC","ZD","BA","NULL"
    public static final String TYPE_BUCKSHOT = "BU";
    public static final String TYPE_FLECHETTE = "FC";
    public static final String TYPE_ZVEZDA = "ZD";
    public static final String TYPE_BARRACUDA = "BA";
    public static final String NBT_CLIENT_ANIM_END = "ks23ClientAnimEnd";
    public static final int CAPACITY = 4;
    public static final int MAX_AMMO = CAPACITY;

    // Gecko keys
    public static final String NBT_GECKO_ANIM = "ks23GeckoAnim";
    public static final String NBT_GECKO_PLAYING = "ks23GeckoPlaying";
    public static final String NBT_ANIM_SEQ = "ks23AnimSeq";

    // Animation/action gate keys (server authoritative)
    public static final String NBT_BUSY_UNTIL = "ks23BusyUntil";
    public static final String NBT_PENDING = "ks23Pending";

    // After a live round is fired, a spent casing remains in the chamber until the next rack.
    // We mark that here so the rack completion can eject a 4-gauge empty shell item.
    public static final String NBT_HAS_SPENT_SHELL = "ks23HasSpentShell";

    // Optional aiming toggle (NumLock)
    public static final String NBT_AIMING = "KS23Aiming";

    // Blockbench export scale compensation.
    public static final float KS23_FP_SCALE_MULT = 20.0f;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation SIGHT = RawAnimation.begin().thenLoop("sight");
    private static RawAnimation once(String key) { return RawAnimation.begin().thenPlay(key); }

    public Ks23AnimatedItem() {
        super(new Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.COMMON));
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return false;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        super.initializeClient(consumer);
        consumer.accept(new IClientItemExtensions() {
            private final net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer = new Ks23AnimatedItemRenderer();
            private final HumanoidModel.ArmPose KS23_POSE = HumanoidModel.ArmPose.BOW_AND_ARROW;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return renderer;
            }

            @Override
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                if (hand == InteractionHand.MAIN_HAND && entity.getMainHandItem() == stack) return KS23_POSE;
                return HumanoidModel.ArmPose.EMPTY;
            }

            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack poseStack,
                                                   net.minecraft.client.player.LocalPlayer player,
                                                   net.minecraft.world.entity.HumanoidArm arm,
                                                   ItemStack stack,
                                                   float partialTick,
                                                   float equipProcess,
                                                   float swingProcess) {
                int dir = (arm == net.minecraft.world.entity.HumanoidArm.RIGHT) ? 1 : -1;
                poseStack.translate(dir * 0.56f, -0.52f, -0.72f);

                if (player.getMainHandItem() == stack) {
                    poseStack.scale(0.05f * KS23_FP_SCALE_MULT, 0.05f * KS23_FP_SCALE_MULT, 0.05f * KS23_FP_SCALE_MULT);
                }
                return true;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // One-shot controller driven by per-stack NBT + seq gate.
        controllers.add(new AnimationController<>(this, "procedureController", 0, state -> {
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            if (stack == null) return PlayState.STOP;

            var tag = stack.getOrCreateTag();
            String requested = tag.getString(NBT_GECKO_ANIM);
            String playing = tag.getString(NBT_GECKO_PLAYING);
            long seq = tag.getLong(NBT_ANIM_SEQ);
            long seen = tag.getLong(NBT_ANIM_SEQ + "Seen");
            long endTick = tag.getLong(NBT_CLIENT_ANIM_END);

            var controller = state.getController();

            // Consume only on seq change (prevents double plays)
            if (seq != seen && requested != null && !requested.isEmpty() && !"empty".equals(requested)) {
                tag.putLong(NBT_ANIM_SEQ + "Seen", seq);
                tag.putString(NBT_GECKO_PLAYING, requested);
                tag.putString(NBT_GECKO_ANIM, "empty");
                controller.forceAnimationReset();
                controller.setAnimation(once(requested));
                return PlayState.CONTINUE;
            }

            if (playing != null && !playing.isEmpty() && !"empty".equals(playing)) {
                // Do NOT trust hasAnimationFinished(); gate by client time instead
                var mc = net.minecraft.client.Minecraft.getInstance();
                if (mc.level != null) {
                    long now = mc.level.getGameTime();
                    if (endTick > 0 && now < endTick) return PlayState.CONTINUE;
                }
                tag.putString(NBT_GECKO_PLAYING, "empty");
                return PlayState.STOP;
            }

            return PlayState.STOP;
        }));

        // Idle loop (idle vs sight) — driven by NumLock ADS NBT, not Shift.
        controllers.add(new AnimationController<>(this, "idleController", 0, state -> {
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            if (stack != null) {
                var tag = stack.getOrCreateTag();
                String playing = tag.getString(NBT_GECKO_PLAYING);
                String requested = tag.getString(NBT_GECKO_ANIM);
                if ((playing != null && !playing.isEmpty() && !"empty".equals(playing))
                        || (requested != null && !requested.isEmpty() && !"empty".equals(requested))) {
                    return PlayState.STOP;
                }
            }

            boolean aiming = false;
            if (stack != null && stack.hasTag()) {
                aiming = stack.getTag().getBoolean(NBT_AIMING);
            }
            state.getController().setAnimation(IDLE);
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    // ----------------------------
    // Core use: RMB to fire
    // ----------------------------

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(player.getItemInHand(hand));
        ItemStack stack = player.getItemInHand(hand);
        var tag = stack.getOrCreateTag();

        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }

        if (!(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) {
            return InteractionResultHolder.pass(stack);
        }

        long now = sl.getGameTime();

        // Block any action while an animation/action is running.
        if (isBusy(tag, now)) {
            return InteractionResultHolder.success(stack);
        }

        int ammo = (int) Math.floor(tag.getDouble(NBT_AMMO));
        String type = tag.getString(NBT_TYPE);

        // Warium convention: action==true means "needs rack" (cannot fire).
        boolean needsRack = tag.getBoolean("action");

        // If not racked, attempting to fire should dryfire and keep idle looping.
        if (needsRack) {
            tag.putBoolean("action", true);
            playDryFire(sl, sp);
            syncHeldItem(sp);
            return InteractionResultHolder.success(stack);
        }

        // Dryfire (racked but empty): do NOT play fire animation; require rack again.
        if (ammo <= 0) {
            tag.putBoolean("action", true);
            playDryFire(sl, sp);
            sendAmmoActionbar(sp, tag);
            syncHeldItem(sp);
            return InteractionResultHolder.success(stack);
        }

        // FIRE (behavior is based on the type BEFORE decrementing)
        final String fireType = type;
        ammo -= 1;
        tag.putDouble(NBT_AMMO, Math.max(0, ammo));

        // Spent casing will be ejected on the next rack.
        tag.putBoolean(NBT_HAS_SPENT_SHELL, true);

        // After any fire, must rack again.
        tag.putBoolean("action", true);

        // Lock until fire animation finishes
        startBusy(tag, now, TICKS_FIRE, "fire");

        // Trigger one-shot on client
        long seq = nextAnimSeq(tag);
        primeServerOneShot(tag, "fire", seq, now, TICKS_FIRE);
        com.grenadeMod.compat.ModNetworking.sendKs23Anim(sp, "fire", seq);
        // Camera recoil (client-side). Does not touch animation/NBT gate paths.
        float pitch = RECOIL_PITCH_DEG;
        float yaw = (sl.random.nextBoolean() ? 1.0f : -1.0f) * (RECOIL_YAW_DEG * (0.8f + sl.random.nextFloat() * 0.4f));
        com.grenadeMod.compat.ModNetworking.sendKs23Recoil(sp, pitch, yaw);


        // Fire behavior by ammo type
        if (TYPE_BUCKSHOT.equals(fireType)) {
            Ks23AmmoBehavior.fireBuckshot(sl, sp);
        } else if (TYPE_FLECHETTE.equals(fireType)) {
            Ks23AmmoBehavior.fireFlechette(sl, sp);
        } else if (TYPE_ZVEZDA.equals(fireType)) {
            Ks23AmmoBehavior.fireZvezda(sl, sp);
        } else if (TYPE_BARRACUDA.equals(fireType)) {
            Ks23AmmoBehavior.fireBarracuda(sl, sp);
        } else {
            Ks23AmmoBehavior.fireBuckshot(sl, sp);
        }

        // If empty after the shot, clear type.
        if (ammo <= 0) {
            tag.putString(NBT_TYPE, "NULL");
        }

        sendAmmoActionbar(sp, tag);
        syncHeldItem(sp);
        return InteractionResultHolder.success(stack);
    }

    // ----------------------------
    // LMB: rack/pump when needed
    // ----------------------------

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity) {
        if (entity.level().isClientSide) return false;
        if (!(entity instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel sl)) return false;

        var tag = stack.getOrCreateTag();
        long now = sl.getGameTime();

        if (isBusy(tag, now)) return true;

        boolean needsRack = tag.getBoolean("action");
        if (!needsRack) {
            return false;
        }

        // Must have empty offhand to rack (matches your spec)
        if (!sp.getOffhandItem().isEmpty()) {
            return false;
        }

        // Start rack animation and lock. When it finishes, we'll clear action in inventoryTick.
        startBusy(tag, now, TICKS_RACK, "rack");
        long seq = nextAnimSeq(tag);
        primeServerOneShot(tag, "rack", seq, now, TICKS_RACK);
        com.grenadeMod.compat.ModNetworking.sendKs23Anim(sp, "rack", seq);
        syncHeldItem(sp);

        return true;
    }

    // ----------------------------
    // Tick: finish pending actions when lock expires
    // ----------------------------

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        super.inventoryTick(stack, level, entity, slot, selected);

        // ✅ CRITICAL: ensure each KS-23 stack has a unique GeckoLibID so animations are per-itemstack, per-player
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            GeoItem.getOrAssignId(stack, sl);
        }

        if (!(entity instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) {
            if (selected) {
                RiflehandtickProcedure.execute(entity);
            }
            GunCooldownOverrideProcedure.execute(stack);
            return;
        }

        long now = sl.getGameTime();
        var tag = stack.getOrCreateTag();

        // Complete pending actions once lock expires
        if (selected && tag.contains(NBT_PENDING)) {
            String pending = tag.getString(NBT_PENDING);
            long until = tag.getLong(NBT_BUSY_UNTIL);

            if (pending != null && !pending.isEmpty() && now >= until) {
                if ("reload".equals(pending)) {
                    completeReload(sp, stack);
                    sendAmmoActionbar(sp, tag);
                } else if ("unload".equals(pending)) {
                    completeUnload(sp, stack);
                    sendAmmoActionbar(sp, tag);
                } else if ("rack".equals(pending)) {
                    // Rack completes: weapon becomes ready to fire/dryfire
                    tag.putBoolean("action", false);

                    // If we have a spent shell in the chamber, eject it now.
                    if (tag.getBoolean(NBT_HAS_SPENT_SHELL)) {
                        tag.putBoolean(NBT_HAS_SPENT_SHELL, false);
                        if (sp.level() instanceof ServerLevel sLevel) {
                            ItemStack casing = new ItemStack(com.grenadeMod.ModItems.FOUR_GAUGE_EMPTY.get());
                            var ent = new ItemEntity(sLevel, sp.getX(), sp.getY() + 0.5, sp.getZ(), casing);
                            ent.setPickUpDelay(10);
                            sLevel.addFreshEntity(ent);
                        }
                    }
                } else if ("fire".equals(pending)) {
                    // Fire complete: just clear the lock
                    sendAmmoActionbar(sp, tag);
                }

                // Clear pending and busy (CRITICAL: prevents “stuck busy forever”)
                tag.putString(NBT_PENDING, "");
                tag.putLong(NBT_BUSY_UNTIL, 0L);
                syncHeldItem(sp);
            }
        }

        if (selected) {
            RiflehandtickProcedure.execute(entity);
        }
        GunCooldownOverrideProcedure.execute(stack);
    }

    // ----------------------------
    // Reload/Unload entry (called from reload key packet)
    // ----------------------------

    
    // Recoil tuning (degrees). Edit these freely.
    public static final float RECOIL_PITCH_DEG = 10.0f; // up kick
    public static final float RECOIL_YAW_DEG = 16.0f;   // left/right kick magnitude (sign randomized)
private static final int TICKS_RACK = 20;   // 1.0s
    private static final int TICKS_RELOAD = 15; // 0.75s
    private static final int TICKS_FIRE = 5;    // 0.25s

    private static boolean isBusy(CompoundTag tag, long now) {
        if (tag == null) return false;
        long until = tag.getLong(NBT_BUSY_UNTIL);
        if (until > 0 && now < until) return true;
        String p = tag.getString(NBT_PENDING);
        return p != null && !p.isEmpty() && until > 0;
    }

    private static void startBusy(CompoundTag tag, long now, int ticks, String pending) {
        tag.putLong(NBT_BUSY_UNTIL, now + ticks);
        tag.putString(NBT_PENDING, pending);
    }

    /**
     * Begin reload/unload.
     * - offhand empty => unload (rack anim)
     * - offhand has shell => reload (reload anim)
     *
     * Actual ammo transfer happens when the anim finishes (inventoryTick).
     */
    public static boolean beginReloadOrUnload(ServerPlayer sp, ItemStack stack) {
        if (!(sp.level() instanceof ServerLevel sl)) return false;
        var tag = stack.getOrCreateTag();
        long now = sl.getGameTime();

        if (isBusy(tag, now)) return false;

        int ammo = (int) Math.floor(tag.getDouble(NBT_AMMO));
        String type = tag.getString(NBT_TYPE);
        ItemStack off = sp.getOffhandItem();

        // UNLOAD: offhand empty
        if (off.isEmpty()) {
            if (ammo <= 0) return false;

            startBusy(tag, now, TICKS_RACK, "unload");
            long seq = nextAnimSeq(tag);
            com.grenadeMod.compat.ModNetworking.sendKs23Anim(sp, "rack", seq);
            syncHeldItem(sp);
            return true;
        }

        // LOAD: offhand has one of our shells
        if (ammo >= CAPACITY) return false;

        String newType = null;
        if (off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_BUCKSHOT.get()) newType = TYPE_BUCKSHOT;
        else if (off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_FLECHETTE.get()) newType = TYPE_FLECHETTE;
        else if (off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_ZVEZDA.get()) newType = TYPE_ZVEZDA;
        else if (off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_SLUG.get()) newType = TYPE_BARRACUDA;
        else return false;

        // No mixing ammo types in tube
        if (ammo > 0 && type != null && !type.isEmpty() && !"NULL".equals(type) && !type.equals(newType)) {
            return false;
        }

        // store pending type in tag
        tag.putString(NBT_TYPE, (ammo == 0) ? newType : type);
        tag.putString("ks23PendingType", newType);

        startBusy(tag, now, TICKS_RELOAD, "reload");
        long seq = nextAnimSeq(tag);
        primeServerOneShot(tag, "reload", seq, now, TICKS_RELOAD);
        com.grenadeMod.compat.ModNetworking.sendKs23Anim(sp, "reload", seq);
        syncHeldItem(sp);
        return true;
    }

    private static void completeReload(ServerPlayer sp, ItemStack stack) {
        var tag = stack.getOrCreateTag();
        int ammo = (int) Math.floor(tag.getDouble(NBT_AMMO));
        if (ammo >= CAPACITY) return;

        String newType = tag.getString("ks23PendingType");
        if (newType == null || newType.isEmpty()) return;

        // Ensure offhand still has matching shell; otherwise cancel.
        ItemStack off = sp.getOffhandItem();
        boolean matches =
                (TYPE_BUCKSHOT.equals(newType) && off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_BUCKSHOT.get()) ||
                        (TYPE_FLECHETTE.equals(newType) && off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_FLECHETTE.get()) ||
                        (TYPE_ZVEZDA.equals(newType) && off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_ZVEZDA.get()) ||
                        (TYPE_BARRACUDA.equals(newType) && off.getItem() == com.grenadeMod.ModItems.FOUR_GAUGE_SLUG.get());

        if (!matches && !sp.getAbilities().instabuild) return;

        ammo += 1;
        tag.putDouble(NBT_AMMO, Math.max(0, ammo));
        tag.putString(NBT_TYPE, newType);

        if (!sp.getAbilities().instabuild) {
            off.shrink(1);
        }
    }

    private static void completeUnload(ServerPlayer sp, ItemStack stack) {
        var tag = stack.getOrCreateTag();
        int ammo = (int) Math.floor(tag.getDouble(NBT_AMMO));
        if (ammo <= 0) return;

        String type = tag.getString(NBT_TYPE);

        ammo -= 1;
        tag.putDouble(NBT_AMMO, Math.max(0, ammo));

        ItemStack drop;
        if (TYPE_BARRACUDA.equals(type)) drop = new ItemStack(com.grenadeMod.ModItems.FOUR_GAUGE_SLUG.get());
        else if (TYPE_FLECHETTE.equals(type)) drop = new ItemStack(com.grenadeMod.ModItems.FOUR_GAUGE_FLECHETTE.get());
        else if (TYPE_ZVEZDA.equals(type)) drop = new ItemStack(com.grenadeMod.ModItems.FOUR_GAUGE_ZVEZDA.get());
        else drop = new ItemStack(com.grenadeMod.ModItems.FOUR_GAUGE_BUCKSHOT.get());

        if (sp.level() instanceof ServerLevel sLevel) {
            var ent = new ItemEntity(sLevel, sp.getX(), sp.getY() + 0.5, sp.getZ(), drop);
            ent.setPickUpDelay(10);
            sLevel.addFreshEntity(ent);
        }

        if (ammo <= 0) {
            tag.putString(NBT_TYPE, "NULL");
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        
        tooltip.add(Component.literal("4-gauge shotgun").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("For stopping large game, and disintegrating normal game").withStyle(ChatFormatting.DARK_GRAY));
double ammo = stack.getOrCreateTag().getDouble(NBT_AMMO);
        String type = stack.getOrCreateTag().getString(NBT_TYPE);

        tooltip.add(Component.literal("Ammo: " + (int)Math.floor(ammo) + "/" + CAPACITY).withStyle(ChatFormatting.GRAY));
        if (type == null || type.isEmpty() || "NULL".equals(type)) {
            tooltip.add(Component.literal("Type: Empty").withStyle(ChatFormatting.DARK_GRAY));
        } else if (TYPE_BUCKSHOT.equals(type)) {
            tooltip.add(Component.literal("Type: Buckshot").withStyle(ChatFormatting.GOLD));
        } else if (TYPE_FLECHETTE.equals(type)) {
            tooltip.add(Component.literal("Type: Flechette").withStyle(ChatFormatting.GREEN));
        } else if (TYPE_ZVEZDA.equals(type)) {
            tooltip.add(Component.literal("Type: Zvezda").withStyle(ChatFormatting.YELLOW));
        } else if (TYPE_BARRACUDA.equals(type)) {
            tooltip.add(Component.literal("Type: Barracuda").withStyle(ChatFormatting.AQUA));
        } else {
            tooltip.add(Component.literal("Type: " + type).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Monotonically increment the animation sequence stored on the stack and return the new value. */
    /** Write Gecko one-shot NBT onto the SERVER stack too, so inventory sync can't wipe the client mid-animation. */
private static void primeServerOneShot(CompoundTag tag, String animKey, long seq, long now, int durationTicks) {
    if (tag == null) return;
    tag.putLong(NBT_ANIM_SEQ, seq);
    tag.putString(NBT_GECKO_ANIM, animKey == null ? "" : animKey);
    tag.putString(NBT_GECKO_PLAYING, "empty");
    tag.putLong(NBT_CLIENT_ANIM_END, now + Math.max(1, durationTicks));
}

private static int durationTicksFor(String animKey) {
    if (animKey == null) return 10;
    return switch (animKey) {
        case "rack" -> TICKS_RACK;
        case "reload" -> TICKS_RELOAD;
        case "fire" -> TICKS_FIRE;
        default -> 10;
    };
}

private static long nextAnimSeq(CompoundTag tag) {
        long seq = tag.getLong(NBT_ANIM_SEQ) + 1L;
        tag.putLong(NBT_ANIM_SEQ, seq);
        return seq;
    }

    /** Actionbar: "1/4 Buckshot" etc. */
    private static void sendAmmoActionbar(ServerPlayer sp, CompoundTag tag) {
    if (sp == null || tag == null) return;

    int ammo = (int) Math.floor(tag.getDouble(NBT_AMMO));
    String type = tag.getString(NBT_TYPE);

    ChatFormatting color;
    String typeName;
    if (TYPE_BUCKSHOT.equals(type)) { typeName = "Buckshot"; color = ChatFormatting.GOLD; }
    else if (TYPE_FLECHETTE.equals(type)) { typeName = "Flechette"; color = ChatFormatting.GREEN; }
    else if (TYPE_ZVEZDA.equals(type)) { typeName = "Zvezda"; color = ChatFormatting.YELLOW; }
    else if (TYPE_BARRACUDA.equals(type)) { typeName = "Barracuda"; color = ChatFormatting.AQUA; }
    else { typeName = "Empty"; color = ChatFormatting.DARK_GRAY; }

    sp.displayClientMessage(Component.literal(ammo + "/" + CAPACITY + " " + typeName).withStyle(color), true);
}

    /** Play the Warium/CrustyChunks dryfire sound. */
    private static void playDryFire(ServerLevel level, ServerPlayer sp) {
        SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "dryfire"));
        if (se != null && level != null && sp != null) {
            level.playSound(null, sp.blockPosition(), se, SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    /** Force a held-item inventory/menu sync so tag changes propagate immediately to the client. */
    public static void syncHeldItem(ServerPlayer sp) {
        if (sp == null) return;
        sp.getInventory().setChanged();
        sp.inventoryMenu.broadcastChanges();
    }
}