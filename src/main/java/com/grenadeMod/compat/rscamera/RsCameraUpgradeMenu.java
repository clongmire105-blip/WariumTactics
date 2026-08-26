package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class RsCameraUpgradeMenu extends AbstractContainerMenu {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, grenadeMod.MODID);

    public static final RegistryObject<MenuType<RsCameraUpgradeMenu>> RS_CAMERA_UPGRADE_MENU =
            MENUS.register("rs_camera_upgrade_menu", () -> IForgeMenuType.create(RsCameraUpgradeMenu::fromNetwork));

    private final RsCameraBlockEntity blockEntity;
    private final BlockPos blockPos;
    private final Player viewer;
    private boolean completePackageAwarded = false;

    public static void init(IEventBus modBus) {
        MENUS.register(modBus);
    }

    public RsCameraUpgradeMenu(int id, Inventory playerInventory, RsCameraBlockEntity blockEntity) {
        super(RS_CAMERA_UPGRADE_MENU.get(), id);
        this.blockEntity = blockEntity;
        this.blockPos = blockEntity.getBlockPos();
        this.viewer = playerInventory.player;

        addSlot(new RestrictedSlot(blockEntity, 0, 16, 31, ModItems.ZOOM_LENS_UPGRADE.get()));
        addSlot(new RestrictedSlot(blockEntity, 1, 48, 31, ModItems.NV_PHOTOCELL.get()));
        addSlot(new RestrictedSlot(blockEntity, 2, 80, 31, ModItems.LASER_DESIGNATOR.get()));
        addSlot(new RestrictedSlot(blockEntity, 3, 112, 31, ModItems.REMOTE_WEAPONS_COMPUTER.get()));
        addSlot(new RestrictedSlot(blockEntity, 4, 144, 31, ModItems.STEEL_HOUSING.get()));

        addPlayerInventory(playerInventory);
    }

    public static RsCameraUpgradeMenu fromNetwork(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        if (playerInventory.player.level().getBlockEntity(pos) instanceof RsCameraBlockEntity be) {
            return new RsCameraUpgradeMenu(id, playerInventory, be);
        }
        throw new IllegalStateException("Missing RS camera block entity at " + pos);
    }

    public BlockPos getBlockPos() {
        return blockPos;
    }

    public RsCameraBlockEntity getBlockEntity() {
        return blockEntity;
    }

    private void addPlayerInventory(Inventory inventory) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().getBlockEntity(blockPos) != blockEntity) {
            return false;
        }
        return player.distanceToSqr(blockPos.getX() + 0.5D, blockPos.getY() + 0.5D, blockPos.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack quickMoved = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack raw = slot.getItem();
        quickMoved = raw.copy();

        if (index < 5) {
            if (!this.moveItemStackTo(raw, 5, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            int target = findTargetUpgradeSlot(raw);
            if (target < 0 || !this.moveItemStackTo(raw, target, target + 1, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (raw.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        if (raw.getCount() == quickMoved.getCount()) {
            return ItemStack.EMPTY;
        }

        slot.onTake(player, raw);
        return quickMoved;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!completePackageAwarded && viewer instanceof ServerPlayer serverPlayer && blockEntity.hasAllUpgrades()) {
            var adv = serverPlayer.server.getAdvancements().getAdvancement(new ResourceLocation(grenadeMod.MODID, "the_complete_package"));
            if (adv != null) {
                serverPlayer.getAdvancements().award(adv, "impossible");
            }
            completePackageAwarded = true;
        }
        if (!blockEntity.hasAllUpgrades()) {
            completePackageAwarded = false;
        }
    }

    private static int findTargetUpgradeSlot(ItemStack stack) {
        if (stack.is(ModItems.ZOOM_LENS_UPGRADE.get())) return 0;
        if (stack.is(ModItems.NV_PHOTOCELL.get())) return 1;
        if (stack.is(ModItems.LASER_DESIGNATOR.get())) return 2;
        if (stack.is(ModItems.REMOTE_WEAPONS_COMPUTER.get())) return 3;
        if (stack.is(ModItems.STEEL_HOUSING.get())) return 4;
        return -1;
    }

    private static final class RestrictedSlot extends SlotItemHandler {
        private final Item allowedItem;

        private RestrictedSlot(RsCameraBlockEntity blockEntity, int index, int xPosition, int yPosition, Item allowedItem) {
            super(blockEntity.getUpgradeInventory(), index, xPosition, yPosition);
            this.allowedItem = allowedItem;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.is(allowedItem) && !this.hasItem();
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
