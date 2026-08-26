package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.ModItems;
import com.grenadeMod.compat.laserdesignator.LaserFrequency;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Per-camera HUD configuration and upgrade inventory stored on the RS Camera block.
 */
public class RsCameraBlockEntity extends BlockEntity implements MenuProvider {

    private static final String NBT_HUD_COLOR = "CameraHudColor";
    private static final String NBT_HUD_ENABLED = "CameraHudEnabled";
    private static final String NBT_MOUNT_MODE = "CameraMountMode";
    private static final String NBT_NIGHT_VISION = "CameraNightVision";
    private static final String NBT_CAM_ENTITY = "CameraEntityUUID";
    private static final String NBT_SEAT_ENTITY = "CameraSeatUUID";
    private static final String NBT_CTRL_X = "ControlX";
    private static final String NBT_CTRL_Y = "ControlY";
    private static final String NBT_CTRL_Z = "ControlZ";
    private static final String NBT_UPGRADES = "CameraUpgrades";
    private static final String NBT_LASER_FREQUENCY = "CameraLaserFrequencyHz";

    private int hudColor = RsCameraHudDefaults.DEFAULT_HUD_COLOR;
    private boolean hudEnabled = true;
    private byte mountModeId = (byte) CameraMountMode.TOP.id;
    private boolean nightVisionEnabled = false;
    private java.util.UUID cameraEntityUuid = null;
    private java.util.UUID seatEntityUuid = null;
    private BlockPos linkedControlPos = null;
    private int laserFrequency = LaserFrequency.DEFAULT_HZ;

    private final ItemStackHandler upgradeInventory = new ItemStackHandler(5) {
        @Override
        protected void onContentsChanged(int slot) {
            super.onContentsChanged(slot);
            if (!hasNightVisionUpgrade()) {
                nightVisionEnabled = false;
            }
            setChangedAndSync();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case 0 -> stack.is(ModItems.ZOOM_LENS_UPGRADE.get());
                case 1 -> stack.is(ModItems.NV_PHOTOCELL.get());
                case 2 -> stack.is(ModItems.LASER_DESIGNATOR.get());
                case 3 -> stack.is(ModItems.REMOTE_WEAPONS_COMPUTER.get());
                case 4 -> stack.is(ModItems.STEEL_HOUSING.get());
                default -> false;
            };
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }
    };

    public RsCameraBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.RS_CAMERA_BE.get(), pos, state);
    }

    public ItemStackHandler getUpgradeInventory() {
        return upgradeInventory;
    }

    public boolean hasZoomUpgrade() {
        return upgradeInventory.getStackInSlot(0).is(ModItems.ZOOM_LENS_UPGRADE.get());
    }

    public boolean hasNightVisionUpgrade() {
        return upgradeInventory.getStackInSlot(1).is(ModItems.NV_PHOTOCELL.get());
    }

    public boolean hasLaserDesignatorUpgrade() {
        return upgradeInventory.getStackInSlot(2).is(ModItems.LASER_DESIGNATOR.get());
    }

    public boolean hasRemoteWeaponsComputerUpgrade() {
        return upgradeInventory.getStackInSlot(3).is(ModItems.REMOTE_WEAPONS_COMPUTER.get());
    }

    public boolean hasSteelHousingUpgrade() {
        return upgradeInventory.getStackInSlot(4).is(ModItems.STEEL_HOUSING.get());
    }

    public boolean hasAllUpgrades() {
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            if (upgradeInventory.getStackInSlot(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public int getLaserFrequency() {
        return LaserFrequency.sanitize(laserFrequency);
    }

    public void setLaserFrequency(int frequency) {
        this.laserFrequency = LaserFrequency.sanitize(frequency);
        setChanged();
    }

    public int getHudColor() {
        return hudColor;
    }

    public boolean isHudEnabled() {
        return hudEnabled;
    }

    public void setHudColor(int argb) {
        if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);
        this.hudColor = argb;
        setChanged();
    }

    public void setHudEnabled(boolean enabled) {
        this.hudEnabled = enabled;
        setChanged();
    }

    public CameraMountMode getMountMode() {
        return CameraMountMode.fromId(mountModeId);
    }

    public void setMountMode(CameraMountMode mode) {
        if (mode == null) mode = CameraMountMode.TOP;
        this.mountModeId = (byte) mode.id;
        setChanged();
    }

    public boolean isNightVisionEnabled() {
        return hasNightVisionUpgrade() && nightVisionEnabled;
    }

    public void setNightVisionEnabled(boolean enabled) {
        this.nightVisionEnabled = enabled && hasNightVisionUpgrade();
        setChanged();
    }

    public @Nullable BlockPos getLinkedControlPos() {
        return linkedControlPos;
    }

    public void setLinkedControlPos(@Nullable BlockPos pos) {
        this.linkedControlPos = pos;
        setChanged();
    }

    @Nullable
    public RsRemoteCameraEntity getCameraEntity(net.minecraft.server.level.ServerLevel level) {
        if (level == null || cameraEntityUuid == null) return null;
        try {
            net.minecraft.world.entity.Entity e = level.getEntity(cameraEntityUuid);
            if (e instanceof RsRemoteCameraEntity rce) return rce;
        } catch (Throwable ignored) {}
        return null;
    }

    @Nullable
    public RsCameraAnchorSeatEntity getSeatEntity(net.minecraft.server.level.ServerLevel level) {
        if (level == null || seatEntityUuid == null) return null;
        try {
            net.minecraft.world.entity.Entity e = level.getEntity(seatEntityUuid);
            if (e instanceof RsCameraAnchorSeatEntity seat) return seat;
        } catch (Throwable ignored) {}
        return null;
    }

    public void setEntityUuids(@Nullable java.util.UUID camUuid, @Nullable java.util.UUID seatUuid) {
        this.cameraEntityUuid = camUuid;
        this.seatEntityUuid = seatUuid;
        setChanged();
    }

    public void setChangedAndSync() {
        setChanged();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    public void discardOwnedEntities(net.minecraft.server.level.ServerLevel level) {
        if (level == null) return;
        try {
            if (cameraEntityUuid != null) {
                var e = level.getEntity(cameraEntityUuid);
                if (e != null) e.discard();
            }
        } catch (Throwable ignored) {}
        try {
            if (seatEntityUuid != null) {
                var e = level.getEntity(seatEntityUuid);
                if (e != null) e.discard();
            }
        } catch (Throwable ignored) {}
        cameraEntityUuid = null;
        seatEntityUuid = null;
        setChangedAndSync();
    }

    public void dropUpgrades() {
        if (level == null || level.isClientSide) return;
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            ItemStack stack = upgradeInventory.extractItem(i, 1, false);
            if (!stack.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
            }
        }
        setChangedAndSync();
    }

    public void clearUpgradesWithoutDrop() {
        for (int i = 0; i < upgradeInventory.getSlots(); i++) {
            upgradeInventory.setStackInSlot(i, ItemStack.EMPTY);
        }
        setChangedAndSync();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(NBT_HUD_COLOR, hudColor);
        tag.putBoolean(NBT_HUD_ENABLED, hudEnabled);
        tag.putByte(NBT_MOUNT_MODE, mountModeId);
        tag.putBoolean(NBT_NIGHT_VISION, nightVisionEnabled);
        if (cameraEntityUuid != null) tag.putUUID(NBT_CAM_ENTITY, cameraEntityUuid);
        if (seatEntityUuid != null) tag.putUUID(NBT_SEAT_ENTITY, seatEntityUuid);
        if (linkedControlPos != null) {
            tag.putInt(NBT_CTRL_X, linkedControlPos.getX());
            tag.putInt(NBT_CTRL_Y, linkedControlPos.getY());
            tag.putInt(NBT_CTRL_Z, linkedControlPos.getZ());
        }
        tag.put(NBT_UPGRADES, upgradeInventory.serializeNBT());
        tag.putInt(NBT_LASER_FREQUENCY, getLaserFrequency());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(NBT_HUD_COLOR)) {
            hudColor = tag.getInt(NBT_HUD_COLOR);
        }
        if (tag.contains(NBT_HUD_ENABLED)) {
            hudEnabled = tag.getBoolean(NBT_HUD_ENABLED);
        }
        if (tag.contains(NBT_MOUNT_MODE)) {
            mountModeId = tag.getByte(NBT_MOUNT_MODE);
        }
        if (tag.contains(NBT_NIGHT_VISION)) {
            nightVisionEnabled = tag.getBoolean(NBT_NIGHT_VISION);
        }
        cameraEntityUuid = tag.hasUUID(NBT_CAM_ENTITY) ? tag.getUUID(NBT_CAM_ENTITY) : null;
        seatEntityUuid = tag.hasUUID(NBT_SEAT_ENTITY) ? tag.getUUID(NBT_SEAT_ENTITY) : null;
        if (tag.contains(NBT_CTRL_X) && tag.contains(NBT_CTRL_Y) && tag.contains(NBT_CTRL_Z)) {
            linkedControlPos = new BlockPos(tag.getInt(NBT_CTRL_X), tag.getInt(NBT_CTRL_Y), tag.getInt(NBT_CTRL_Z));
        } else {
            linkedControlPos = null;
        }
        if (tag.contains(NBT_UPGRADES)) {
            CompoundTag upgrades = tag.getCompound(NBT_UPGRADES).copy();
            migrateLegacySixthUpgradeSlot(upgrades);
            upgradeInventory.deserializeNBT(upgrades);
            if (!hasSteelHousingUpgrade()) {
                upgradeInventory.setStackInSlot(4, ItemStack.EMPTY);
            }
        }
        laserFrequency = tag.contains(NBT_LASER_FREQUENCY)
                ? LaserFrequency.sanitize(tag.getInt(NBT_LASER_FREQUENCY))
                : LaserFrequency.DEFAULT_HZ;
        if (!hasNightVisionUpgrade()) {
            nightVisionEnabled = false;
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        tag.putInt(NBT_HUD_COLOR, hudColor);
        tag.putBoolean(NBT_HUD_ENABLED, hudEnabled);
        tag.putByte(NBT_MOUNT_MODE, mountModeId);
        tag.putBoolean(NBT_NIGHT_VISION, nightVisionEnabled);
        if (cameraEntityUuid != null) tag.putUUID(NBT_CAM_ENTITY, cameraEntityUuid);
        if (seatEntityUuid != null) tag.putUUID(NBT_SEAT_ENTITY, seatEntityUuid);
        if (linkedControlPos != null) {
            tag.putInt(NBT_CTRL_X, linkedControlPos.getX());
            tag.putInt(NBT_CTRL_Y, linkedControlPos.getY());
            tag.putInt(NBT_CTRL_Z, linkedControlPos.getZ());
        }
        tag.put(NBT_UPGRADES, upgradeInventory.serializeNBT());
        tag.putInt(NBT_LASER_FREQUENCY, getLaserFrequency());
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private static void migrateLegacySixthUpgradeSlot(CompoundTag upgrades) {
        if (upgrades.getInt("Size") <= 5 || !upgrades.contains("Items")) {
            return;
        }
        var items = upgrades.getList("Items", 10);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompound(i);
            if (item.getByte("Slot") == 5) {
                item.putByte("Slot", (byte) 4);
            }
        }
        upgrades.putInt("Size", 5);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("screen.wariumtactics.rs_camera_upgrades");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RsCameraUpgradeMenu(id, inventory, this);
    }

    public enum CameraMountMode {
        TOP(0), FRONT(1), BOTTOM(2);

        public final int id;
        CameraMountMode(int id) { this.id = id; }

        public CameraMountMode next() {
            return switch (this) {
                case TOP -> FRONT;
                case FRONT -> BOTTOM;
                case BOTTOM -> TOP;
            };
        }

        public static CameraMountMode fromId(int id) {
            return switch (id) {
                case 1 -> FRONT;
                case 2 -> BOTTOM;
                default -> TOP;
            };
        }
    }
}
