package com.grenadeMod.compat;

import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.entity.HugeHEBulletFireEntity;
import net.mcreator.crustychunks.entity.SmallFlakShellProjectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayDeque;
import java.util.Deque;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SmallFlakAutocannonCompat {
    private static final ResourceLocation DRUM_ID = new ResourceLocation("crusty_chunks", "autocannon_drum");
    private static final ResourceLocation LIGHT_AC_ID = new ResourceLocation("crusty_chunks", "light_autocannon");
    private static final ResourceLocation ROTARY_AC_ID = new ResourceLocation("crusty_chunks", "rotary_auto_cannon");
    private static final ResourceLocation BASE_SMALL_HE_ID = new ResourceLocation("crusty_chunks", "huge_he_bullet");

    private static final String TAG_AMMO = "Ammo";
    private static final String TAG_AMMO_TYPE = "AmmoType";
    private static final String TAG_CUSTOM = "WT_SmallFlakDrum";

    private static final String INTERNAL_AMMO_TYPE = "SmallHE";
    private static final String DISPLAY_AMMO_TYPE = "SmallPF";
    private static final int SMALL_AUTOCANNON_DRUM_CAP = 200;

    private static final ThreadLocal<Deque<FireContext>> ACTIVE_CONTEXT = ThreadLocal.withInitial(ArrayDeque::new);

    private SmallFlakAutocannonCompat() {}

    private record FireContext(ServerLevel level, BlockPos cannonPos, BlockPos drumPos) {}

    public static void pushFireContext(Level level, BlockPos cannonPos) {
        if (!(level instanceof ServerLevel server)) return;
        BlockPos drumPos = findTaggedAdjacentDrum(server, cannonPos);
        if (drumPos == null) return;
        ACTIVE_CONTEXT.get().push(new FireContext(server, cannonPos.immutable(), drumPos.immutable()));
    }

    public static void popFireContext() {
        Deque<FireContext> stack = ACTIVE_CONTEXT.get();
        if (stack.isEmpty()) return;
        FireContext ctx = stack.pop();
        cleanupDrumState(ctx.level(), ctx.drumPos());
        if (stack.isEmpty()) {
            ACTIVE_CONTEXT.remove();
        }
    }

    private static boolean isContextActiveFor(ServerLevel level) {
        Deque<FireContext> stack = ACTIVE_CONTEXT.get();
        return !stack.isEmpty() && stack.peek().level() == level;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onRightClickDrum(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        BlockPos pos = event.getPos();
        if (!isAutocannonDrum(level.getBlockState(pos))) return;

        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        CompoundTag tag = be.getPersistentData();
        int ammo = (int) Math.floor(tag.getDouble(TAG_AMMO));
        boolean custom = tag.getBoolean(TAG_CUSTOM);
        String ammoType = tag.getString(TAG_AMMO_TYPE);

        Item baseSmallHe = ForgeRegistries.ITEMS.getValue(BASE_SMALL_HE_ID);

        if (custom && baseSmallHe != null && held.getItem() == baseSmallHe) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        if (held.isEmpty() && custom && ammo > 0) {
            ItemStack out = new ItemStack(ModItems.SMALL_FLAK_SHELL.get());
            if (!giveShellToPlayer(player, out)) {
                player.drop(out, false);
            }

            int newAmmo = ammo - 1;
            setDrumAmmo(level, pos, be, tag, newAmmo, newAmmo > 0);
            showReadout(player, newAmmo);
            playDrumSound(level, pos);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

        if (held.getItem() != ModItems.SMALL_FLAK_SHELL.get()) {
            return;
        }

        if (ammo > 0 && (!custom || !INTERNAL_AMMO_TYPE.equals(ammoType))) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        int toLoad = Math.min(SMALL_AUTOCANNON_DRUM_CAP - ammo, held.getCount());
        if (toLoad <= 0) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
            return;
        }

        held.shrink(toLoad);
        int newAmmo = ammo + toLoad;
        setDrumAmmo(level, pos, be, tag, newAmmo, true);
        showReadout(player, newAmmo);
        playDrumSound(level, pos);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!isContextActiveFor(level)) return;

        Entity entity = event.getEntity();
        if (!(entity instanceof HugeHEBulletFireEntity) || !(entity instanceof Projectile oldProjectile)) return;

        event.setCanceled(true);

        SmallFlakShellProjectileEntity replacement =
                new SmallFlakShellProjectileEntity(CrustyChunksModEntities.SMALL_FLAK_SHELL_PROJECTILE.get(), level);
        replacement.setPos(entity.getX(), entity.getY(), entity.getZ());
        replacement.setDeltaMovement(entity.getDeltaMovement());
        replacement.setYRot(entity.getYRot());
        replacement.setXRot(entity.getXRot());
        if (oldProjectile.getOwner() != null) {
            replacement.setOwner(oldProjectile.getOwner());
        }

        SmallFlakBurstSupport.mark(replacement);
        level.addFreshEntity(replacement);
    }

    private static void cleanupDrumState(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        CompoundTag tag = be.getPersistentData();
        int ammo = (int) Math.floor(tag.getDouble(TAG_AMMO));
        if (ammo > 0) return;

        tag.putDouble(TAG_AMMO, 0.0D);
        tag.putString(TAG_AMMO_TYPE, "Null");
        tag.remove(TAG_CUSTOM);
        be.setChanged();

        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
    }

    private static void setDrumAmmo(Level level, BlockPos pos, BlockEntity be, CompoundTag tag, int ammo, boolean custom) {
        tag.putDouble(TAG_AMMO, Math.max(0, ammo));
        if (ammo > 0) {
            tag.putString(TAG_AMMO_TYPE, INTERNAL_AMMO_TYPE);
            if (custom) {
                tag.putBoolean(TAG_CUSTOM, true);
            } else {
                tag.remove(TAG_CUSTOM);
            }
        } else {
            tag.putString(TAG_AMMO_TYPE, "Null");
            tag.remove(TAG_CUSTOM);
        }

        be.setChanged();
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
    }

    private static void showReadout(Player player, int ammo) {
        player.displayClientMessage(Component.literal("§4" + DISPLAY_AMMO_TYPE + "§6" + ammo + "§8/§6" + SMALL_AUTOCANNON_DRUM_CAP), true);
    }

    private static boolean giveShellToPlayer(Player player, ItemStack stack) {
        if (stack.isEmpty()) return true;

        mergeIntoRange(player, stack, 0, 9);
        mergeIntoRange(player, stack, 9, player.getInventory().items.size());
        placeIntoEmptyRange(player, stack, 0, 9);
        placeIntoEmptyRange(player, stack, 9, player.getInventory().items.size());

        if (!stack.isEmpty() && player.getInventory().add(stack)) {
            stack.setCount(0);
        }

        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        return stack.isEmpty();
    }

    private static void mergeIntoRange(Player player, ItemStack stack, int startInclusive, int endExclusive) {
        if (stack.isEmpty()) return;

        for (int slot = startInclusive; slot < endExclusive; slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (existing.isEmpty()) continue;
            if (existing.getItem() != stack.getItem()) continue;
            if (!existing.isStackable()) continue;

            int max = Math.min(existing.getMaxStackSize(), player.getInventory().getMaxStackSize());
            int room = max - existing.getCount();
            if (room <= 0) continue;

            int moved = Math.min(room, stack.getCount());
            existing.grow(moved);
            stack.shrink(moved);
            if (stack.isEmpty()) {
                return;
            }
        }
    }

    private static void placeIntoEmptyRange(Player player, ItemStack stack, int startInclusive, int endExclusive) {
        if (stack.isEmpty()) return;

        for (int slot = startInclusive; slot < endExclusive; slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (!existing.isEmpty()) continue;

            int moved = Math.min(stack.getCount(), stack.getMaxStackSize());
            ItemStack inserted = stack.copy();
            inserted.setCount(moved);
            player.getInventory().setItem(slot, inserted);
            stack.shrink(moved);
            if (stack.isEmpty()) {
                return;
            }
        }
    }

    private static void playDrumSound(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.LANTERN_PLACE, SoundSource.NEUTRAL, 3.0f, 2.0f);
    }

    private static boolean isAutocannonDrum(BlockState state) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return DRUM_ID.equals(id);
    }

    private static BlockPos findTaggedAdjacentDrum(Level level, BlockPos cannonPos) {
        for (Direction direction : Direction.values()) {
            BlockPos testPos = cannonPos.relative(direction);
            if (!isAutocannonDrum(level.getBlockState(testPos))) continue;

            BlockEntity be = level.getBlockEntity(testPos);
            if (be == null) continue;

            CompoundTag tag = be.getPersistentData();
            if (tag.getBoolean(TAG_CUSTOM) && tag.getDouble(TAG_AMMO) > 0) {
                return testPos;
            }
        }
        return null;
    }

    private static BlockPos findAdjacentLightOrRotaryWeapon(Level level, BlockPos drumPos) {
        for (Direction direction : Direction.values()) {
            BlockPos testPos = drumPos.relative(direction);
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(level.getBlockState(testPos).getBlock());
            if (LIGHT_AC_ID.equals(id) || ROTARY_AC_ID.equals(id)) {
                return testPos;
            }
        }
        return null;
    }
}
