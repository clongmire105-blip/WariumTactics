package com.grenadeMod.compat;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.function.Supplier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class HydraRocketPodBlockEntity extends BlockEntity {
    public static final int MAX_AMMO = 19;
    public static final int BURST_DELAY_TICKS = 2;
    private static final String TAG_HYDRA_AIM_UPDATED_AT = "HydraAimUpdatedAt";
    private static final long HYDRA_AIM_FRESH_TICKS = 2L;

    private int ammoCount;
    private AmmoType ammoType = AmmoType.NONE;
    private boolean redstonePowered;
    private boolean controlTriggerPowered;
    private FireMode fireMode = FireMode.SINGLE;
    private int burstShotsRemaining;
    private int burstDelayTicks;

    public HydraRocketPodBlockEntity(BlockPos pos, BlockState state) {
        super(HydraRocketContent.HYDRA_ROCKET_POD_BLOCK_ENTITY.get(), pos, state);
        ensureCompatTags();
    }

    public enum AmmoType {
        NONE(() -> null, "Empty"),
        HYDRA(() -> HydraRocketContent.HYDRA_ROCKET.get(), "Mosquito Rocket"),
        WHITE_PHOSPHORUS(() -> HydraRocketContent.HYDRA_WP_ROCKET.get(), "Mosquito WP Rocket");

        private final Supplier<Item> itemSupplier;
        private final String displayName;

        AmmoType(Supplier<Item> itemSupplier, String displayName) {
            this.itemSupplier = itemSupplier;
            this.displayName = displayName;
        }

        public Item getItem() {
            return itemSupplier.get();
        }

        public String getDisplayName() {
            return displayName;
        }

        public boolean matches(ItemStack stack) {
            Item item = getItem();
            return item != null && stack.is(item);
        }

        public static AmmoType fromStack(ItemStack stack) {
            if (stack.is(HydraRocketContent.HYDRA_ROCKET.get())) {
                return HYDRA;
            }
            if (stack.is(HydraRocketContent.HYDRA_WP_ROCKET.get())) {
                return WHITE_PHOSPHORUS;
            }
            return NONE;
        }

        public static AmmoType fromName(String name) {
            for (AmmoType value : values()) {
                if (value.name().equalsIgnoreCase(name)) {
                    return value;
                }
            }
            return NONE;
        }
    }

    public enum FireMode {
        SINGLE(1, "Single"),
        BURST_2(2, "2-Rocket Burst"),
        BURST_3(3, "3-Rocket Burst");

        private final int shotsPerTrigger;
        private final String displayName;

        FireMode(int shotsPerTrigger, String displayName) {
            this.shotsPerTrigger = shotsPerTrigger;
            this.displayName = displayName;
        }

        public int getShotsPerTrigger() {
            return shotsPerTrigger;
        }

        public String getDisplayName() {
            return displayName;
        }

        public FireMode next() {
            return switch (this) {
                case SINGLE -> BURST_2;
                case BURST_2 -> BURST_3;
                case BURST_3 -> SINGLE;
            };
        }

        public static FireMode fromOrdinal(int ordinal) {
            FireMode[] values = values();
            if (ordinal < 0 || ordinal >= values.length) {
                return SINGLE;
            }
            return values[ordinal];
        }
    }

    public enum FireResult {
        FIRED,
        NO_AMMO,
        MISSING_CHAMBERS,
        INVALID_STATE
    }

    public int getAmmoCount() {
        return ammoCount;
    }

    public AmmoType getAmmoType() {
        return ammoType;
    }

    public FireMode getFireMode() {
        return fireMode;
    }

    public FireMode cycleFireMode() {
        fireMode = fireMode.next();
        sync();
        return fireMode;
    }

    public boolean isRedstonePowered() {
        return redstonePowered;
    }

    public void setRedstonePowered(boolean redstonePowered) {
        this.redstonePowered = redstonePowered;
        this.setChanged();
    }

    public boolean isControlTriggerPowered() {
        return controlTriggerPowered;
    }

    public void setControlTriggerPowered(boolean controlTriggerPowered) {
        this.controlTriggerPowered = controlTriggerPowered;
        this.setChanged();
    }

    public boolean canLoad(AmmoType type) {
        if (type == AmmoType.NONE || burstShotsRemaining > 0 || ammoCount >= MAX_AMMO) {
            return false;
        }
        return ammoType == AmmoType.NONE || ammoType == type;
    }

    public boolean canSwitchTo(AmmoType type) {
        return ammoType == AmmoType.NONE || ammoType == type;
    }

    public boolean hasAmmo() {
        return ammoCount > 0 && ammoType != AmmoType.NONE;
    }

    public boolean loadOne(AmmoType type) {
        if (!canLoad(type)) {
            return false;
        }
        if (ammoType == AmmoType.NONE) {
            ammoType = type;
        }
        ammoCount++;
        sync();
        return true;
    }

    public ItemStack unloadOne() {
        if (!hasAmmo() || burstShotsRemaining > 0) {
            return ItemStack.EMPTY;
        }
        AmmoType current = ammoType;
        ammoCount--;
        if (ammoCount <= 0) {
            ammoCount = 0;
            ammoType = AmmoType.NONE;
        }
        sync();
        return current.getItem() == null ? ItemStack.EMPTY : new ItemStack(current.getItem());
    }

    public FireResult beginFiringSequence(ServerLevel level, BlockPos pos, BlockState state) {
        if (burstShotsRemaining > 0) {
            return FireResult.INVALID_STATE;
        }

        FireResult firstShot = fireSingleRocket(level, pos, state);
        if (firstShot != FireResult.FIRED) {
            return firstShot;
        }

        int extraShots = Math.min(fireMode.getShotsPerTrigger() - 1, ammoCount);
        burstShotsRemaining = extraShots;
        burstDelayTicks = extraShots > 0 ? BURST_DELAY_TICKS : 0;
        sync();
        return FireResult.FIRED;
    }

    private FireResult fireSingleRocket(ServerLevel level, BlockPos pos, BlockState state) {
        if (ammoCount <= 0 || ammoType == AmmoType.NONE) {
            return FireResult.NO_AMMO;
        }
        if (!(state.getBlock() instanceof HydraRocketPodBlock)) {
            return FireResult.INVALID_STATE;
        }

        Direction facing = state.getValue(HydraRocketPodBlock.FACING);
        if (!hasRequiredChambers(level, pos, facing)) {
            return FireResult.MISSING_CHAMBERS;
        }

        CompoundTag tag = this.getPersistentData();
        Vec3 launchDirection = computeStockRocketPodDirection(level, facing, tag);
        Vec3 spawnPos = new Vec3(
                pos.getX() + 0.5D + (facing.getStepX() * 2.0D),
                pos.getY() + 0.5D + (facing.getStepY() * 2.0D),
                pos.getZ() + 0.5D + (facing.getStepZ() * 2.0D)
        );

        switch (ammoType) {
            case HYDRA -> HydraRocketProjectileEntity.shootFromPod(level, spawnPos, launchDirection);
            case WHITE_PHOSPHORUS -> HydraWhitePhosphorusRocketProjectileEntity.shootFromPod(level, spawnPos, launchDirection);
            default -> {
                return FireResult.INVALID_STATE;
            }
        }
        ammoCount--;
        if (ammoCount <= 0) {
            ammoCount = 0;
            ammoType = AmmoType.NONE;
        }
        sync();
        return FireResult.FIRED;
    }

    private boolean hasRequiredChambers(Level level, BlockPos podPos, Direction facing) {
        Direction rear = facing.getOpposite();
        return isValidChamber(level.getBlockState(podPos.relative(rear, 1)), facing);
    }

    private boolean isValidChamber(BlockState state, Direction expectedFacing) {
        if (!state.is(HydraRocketContent.HYDRA_ROCKET_CHAMBER.get())) {
            return false;
        }
        if (state.hasProperty(HydraRocketChamberBlock.FACING)) {
            return state.getValue(HydraRocketChamberBlock.FACING) == expectedFacing;
        }
        return true;
    }

    private static Vec3 computeStockRocketPodDirection(Level level, Direction facing, CompoundTag tag) {
        Vec3 forward = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        if (!hasFreshAimData(level, tag)) {
            return forward;
        }

        double pitch = readPersistentDouble(tag, "Pitch");
        double storedX = readPersistentDouble(tag, "X");
        double storedZ = readPersistentDouble(tag, "Z");

        double x = facing.getStepX() + storedX;
        double z = facing.getStepZ() + storedZ;
        if (x * z == 0.0D) {
            x = facing.getStepX();
            z = facing.getStepZ();
        }

        Vec3 direction = new Vec3(x, pitch, z);
        if (direction.lengthSqr() <= 1.0E-6D) {
            return forward;
        }
        return direction.normalize();
    }

    private static boolean hasFreshAimData(Level level, CompoundTag tag) {
        if (level == null || tag == null) {
            return false;
        }
        if (!tag.contains(TAG_HYDRA_AIM_UPDATED_AT, Tag.TAG_LONG)) {
            return false;
        }

        long age = level.getGameTime() - tag.getLong(TAG_HYDRA_AIM_UPDATED_AT);
        return age >= 0L && age <= HYDRA_AIM_FRESH_TICKS;
    }

    private static double readPersistentDouble(CompoundTag tag, String key) {
        return tag != null && tag.contains(key) ? tag.getDouble(key) : 0.0D;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HydraRocketPodBlockEntity pod) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (pod.burstShotsRemaining > 0) {
            pod.burstDelayTicks--;
            if (pod.burstDelayTicks <= 0) {
                FireResult result = pod.fireSingleRocket(serverLevel, pos, state);
                if (result == FireResult.FIRED) {
                    pod.burstShotsRemaining--;
                    pod.burstDelayTicks = pod.burstShotsRemaining > 0 ? BURST_DELAY_TICKS : 0;
                    pod.sync();
                } else {
                    pod.burstShotsRemaining = 0;
                    pod.burstDelayTicks = 0;
                    pod.sync();
                    if (result == FireResult.MISSING_CHAMBERS) {
                        notifyNearbyPlayers(serverLevel, pos,
                                Component.literal("Unable to fire. Need one Mosquito chamber behind the pod").withStyle(ChatFormatting.RED));
                    }
                }
            }
        }

        boolean controlPowered = pod.readLinkedControlPowered(serverLevel);
        if (controlPowered && !pod.isControlTriggerPowered()) {
            pod.setControlTriggerPowered(true);
            FireResult result = pod.beginFiringSequence(serverLevel, pos, state);
            if (result == FireResult.MISSING_CHAMBERS) {
                notifyNearbyPlayers(serverLevel, pos,
                        Component.literal("Unable to fire. Need one Mosquito chamber behind the pod").withStyle(ChatFormatting.RED));
            }
        } else if (!controlPowered && pod.isControlTriggerPowered()) {
            pod.setControlTriggerPowered(false);
        }
    }

    private boolean readLinkedControlPowered(ServerLevel level) {
        CompoundTag tag = this.getPersistentData();
        BlockPos controlPos = MineClusterControlSupport.readControlPos(tag);
        if (controlPos == null) {
            return false;
        }
        BlockEntity controlBe = level.getBlockEntity(controlPos);
        if (controlBe == null) {
            return false;
        }
        double channel = MineClusterControlSupport.readChannel(tag);
        return MineClusterControlSupport.readControlTrigger(controlBe, channel) > 0.5D;
    }

    public static void notifyNearbyPlayers(ServerLevel level, BlockPos pos, Component message) {
        double px = pos.getX() + 0.5D;
        double py = pos.getY() + 0.5D;
        double pz = pos.getZ() + 0.5D;
        for (var player : level.players()) {
            if (player.distanceToSqr(px, py, pz) <= 64.0D * 64.0D) {
                player.displayClientMessage(message, true);
            }
        }
    }

    public void dropAmmo() {
        if (this.level == null || this.level.isClientSide || ammoCount <= 0 || ammoType.getItem() == null) {
            return;
        }
        Containers.dropItemStack(this.level,
                this.worldPosition.getX() + 0.5D,
                this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D,
                new ItemStack(ammoType.getItem(), ammoCount));
        ammoCount = 0;
        ammoType = AmmoType.NONE;
        burstShotsRemaining = 0;
        burstDelayTicks = 0;
        sync();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("AmmoCount", ammoCount);
        tag.putString("HydraAmmoType", ammoType.name());
        tag.putBoolean("RedstonePowered", redstonePowered);
        tag.putBoolean("ControlTriggerPowered", controlTriggerPowered);
        tag.putInt("HydraFireMode", fireMode.ordinal());
        tag.putInt("HydraBurstShotsRemaining", burstShotsRemaining);
        tag.putInt("HydraBurstDelayTicks", burstDelayTicks);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ammoCount = tag.getInt("AmmoCount");
        ammoType = AmmoType.fromName(tag.getString("HydraAmmoType"));
        if (ammoCount <= 0) {
            ammoCount = 0;
            ammoType = AmmoType.NONE;
        }
        redstonePowered = tag.getBoolean("RedstonePowered");
        controlTriggerPowered = tag.getBoolean("ControlTriggerPowered");
        fireMode = FireMode.fromOrdinal(tag.getInt("HydraFireMode"));
        burstShotsRemaining = Math.max(0, tag.getInt("HydraBurstShotsRemaining"));
        burstDelayTicks = Math.max(0, tag.getInt("HydraBurstDelayTicks"));
        ensureCompatTags();
    }

    @Override
    public CompoundTag getUpdateTag() {
        return this.saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private void ensureCompatTags() {
        CompoundTag tag = this.getPersistentData();
        tag.putDouble("Ammo", ammoCount);
        tag.putDouble("AmmoCount", ammoCount);
        tag.putString("HydraAmmoType", ammoType.name());
        tag.putString("HydraAmmoTypeName", ammoType.getDisplayName());
        tag.putString("HydraFireModeName", fireMode.name());
        tag.putInt("HydraFireModeShots", fireMode.getShotsPerTrigger());
        if (!tag.contains("Channel") && !tag.contains("WeaponChannel")) {
            tag.putDouble("Channel", 0.0D);
        }
    }

    private void sync() {
        ensureCompatTags();
        this.setChanged();
        if (this.level != null) {
            BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
        }
    }
}
