package com.grenadeMod.compat;
import com.grenadeMod.grenadeMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public class ModNetworking {

    public static void sendCameraViewTo(ServerPlayer player, int entityId) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), new com.grenadeMod.compat.camera.SetCameraViewS2CPacket(entityId));
    }
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

public static void register() {
    int id = 0;

    INSTANCE.registerMessage(id++, UpdateTimerDelayPacket.class,
            UpdateTimerDelayPacket::encode, UpdateTimerDelayPacket::decode, UpdateTimerDelayPacket::handle);

    INSTANCE.registerMessage(id++, FlashbangEffectPacket.class,
            FlashbangEffectPacket::encode, FlashbangEffectPacket::decode, FlashbangEffectPacket::handle);

    INSTANCE.registerMessage(id++, EradicatorTargetPacket.class,
            EradicatorTargetPacket::encode, EradicatorTargetPacket::decode, EradicatorTargetPacket::handle);

    INSTANCE.registerMessage(id++, EradicatorStatsPacket.class,
            EradicatorStatsPacket::encode, EradicatorStatsPacket::decode, EradicatorStatsPacket::handle);

    INSTANCE.registerMessage(id++, IglaReloadPacket.class,
            IglaReloadPacket::encode, IglaReloadPacket::decode, IglaReloadPacket::handle);

    // Fuel HUD packets
    INSTANCE.registerMessage(id++, com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket.class,
            com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::encode,
            com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::decode,
            com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.fuel.FuelSummaryS2CPacket.class,
            com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::encode,
            com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::decode,
            com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::handle);

    // Weapon HUD packets (Milestone #3)
    INSTANCE.registerMessage(id++, com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket.class,
            com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::encode,
            com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::decode,
            com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.weapon.WeaponHudS2CPacket.class,
            com.grenadeMod.compat.weapon.WeaponHudS2CPacket::encode,
            com.grenadeMod.compat.weapon.WeaponHudS2CPacket::decode,
            com.grenadeMod.compat.weapon.WeaponHudS2CPacket::handle);

    // HUD color customization (Milestone #4)
    INSTANCE.registerMessage(id++, com.grenadeMod.compat.hud.SetHudColorC2SPacket.class,
            com.grenadeMod.compat.hud.SetHudColorC2SPacket::encode,
            com.grenadeMod.compat.hud.SetHudColorC2SPacket::decode,
            com.grenadeMod.compat.hud.SetHudColorC2SPacket::handle);

    // Camera block / remote POV packets
    // (These were previously unregistered, which causes: "Received invalid message ... on channel ...")
    INSTANCE.registerMessage(id++, com.grenadeMod.compat.camera.SetCameraViewS2CPacket.class,
            com.grenadeMod.compat.camera.SetCameraViewS2CPacket::encode,
            com.grenadeMod.compat.camera.SetCameraViewS2CPacket::decode,
            com.grenadeMod.compat.camera.SetCameraViewS2CPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.camera.StopViewingC2SPacket.class,
            com.grenadeMod.compat.camera.StopViewingC2SPacket::encode,
            com.grenadeMod.compat.camera.StopViewingC2SPacket::decode,
            com.grenadeMod.compat.camera.StopViewingC2SPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.camera.CameraLookC2SPacket.class,
            com.grenadeMod.compat.camera.CameraLookC2SPacket::encode,
            com.grenadeMod.compat.camera.CameraLookC2SPacket::decode,
            com.grenadeMod.compat.camera.CameraLookC2SPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.camera.CameraFovC2SPacket.class,
            com.grenadeMod.compat.camera.CameraFovC2SPacket::encode,
            com.grenadeMod.compat.camera.CameraFovC2SPacket::decode,
            com.grenadeMod.compat.camera.CameraFovC2SPacket::handle);

    INSTANCE.registerMessage(id++, com.grenadeMod.compat.camera.CameraMoveC2SPacket.class,
            com.grenadeMod.compat.camera.CameraMoveC2SPacket::encode,
            com.grenadeMod.compat.camera.CameraMoveC2SPacket::decode,
            com.grenadeMod.compat.camera.CameraMoveC2SPacket::handle);

    RadarSlugFilterFeature.registerPacketsOnce();
}

public static void sendToPlayer(ServerPlayer player, Object msg) {
    INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), msg);
}

    public static class IglaReloadPacket {
        public IglaReloadPacket() {}

        public static void encode(IglaReloadPacket msg, FriendlyByteBuf buffer) {}

        public static IglaReloadPacket decode(FriendlyByteBuf buffer) {
            return new IglaReloadPacket();
        }

        public static void handle(IglaReloadPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player != null) {
                    ItemStack mainHand = player.getMainHandItem();
                    if (mainHand.getItem() instanceof com.grenadeMod.IglaItem) {
                        net.minecraft.nbt.CompoundTag tag = mainHand.getOrCreateTag();
                        if (!tag.getBoolean(com.grenadeMod.IglaItem.NBT_LOADED)) {
                            ItemStack offHand = player.getOffhandItem();
                            if (offHand.getItem() == net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(com.grenadeMod.IglaItem.ROCKET_ID)) {
                                tag.putBoolean(com.grenadeMod.IglaItem.NBT_LOADED, true);
                                offHand.shrink(1);
                                // Optional: play a reload sound
                                player.level().playSound(null, player.getX(), player.getY(), player.getZ(), 
                                    net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC, net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
                            }
                        }
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class EradicatorStatsPacket {
        private final int entityId;
        private final float health;
        private final float maxHealth;

        public EradicatorStatsPacket(int entityId, float health, float maxHealth) {
            this.entityId = entityId;
            this.health = health;
            this.maxHealth = maxHealth;
        }

        public static void encode(EradicatorStatsPacket msg, FriendlyByteBuf buffer) {
            buffer.writeInt(msg.entityId);
            buffer.writeFloat(msg.health);
            buffer.writeFloat(msg.maxHealth);
        }

        public static EradicatorStatsPacket decode(FriendlyByteBuf buffer) {
            return new EradicatorStatsPacket(buffer.readInt(), buffer.readFloat(), buffer.readFloat());
        }

        public static void handle(EradicatorStatsPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                com.grenadeMod.client.BossMusicManager.updateEradicatorStats(msg.entityId, msg.health, msg.maxHealth);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class EradicatorTargetPacket {
        private final boolean targeted;
        private final int eradicatorId;

        public EradicatorTargetPacket(boolean targeted, int eradicatorId) {
            this.targeted = targeted;
            this.eradicatorId = eradicatorId;
        }

        public static void encode(EradicatorTargetPacket msg, FriendlyByteBuf buffer) {
            buffer.writeBoolean(msg.targeted);
            buffer.writeInt(msg.eradicatorId);
        }

        public static EradicatorTargetPacket decode(FriendlyByteBuf buffer) {
            return new EradicatorTargetPacket(buffer.readBoolean(), buffer.readInt());
        }

        public static void handle(EradicatorTargetPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                com.grenadeMod.client.BossMusicManager.setTargeted(msg.targeted, msg.eradicatorId);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class FlashbangEffectPacket {
        private final int duration;
        private final float strength;

        public FlashbangEffectPacket(int duration, float strength) {
            this.duration = duration;
            this.strength = strength;
        }

        public static void encode(FlashbangEffectPacket msg, FriendlyByteBuf buffer) {
            buffer.writeInt(msg.duration);
            buffer.writeFloat(msg.strength);
        }

        public static FlashbangEffectPacket decode(FriendlyByteBuf buffer) {
            return new FlashbangEffectPacket(buffer.readInt(), buffer.readFloat());
        }

        public static void handle(FlashbangEffectPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                com.grenadeMod.FlashbangClientHandler.receiveFlashbang(msg.duration, msg.strength);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class UpdateTimerDelayPacket {
        private final net.minecraft.core.BlockPos pos;
        private final int delay;

        public UpdateTimerDelayPacket(net.minecraft.core.BlockPos pos, int delay) {
            this.pos = pos;
            this.delay = delay;
        }

        public static void encode(UpdateTimerDelayPacket msg, FriendlyByteBuf buffer) {
            buffer.writeBlockPos(msg.pos);
            buffer.writeInt(msg.delay);
        }

        public static UpdateTimerDelayPacket decode(FriendlyByteBuf buffer) {
            return new UpdateTimerDelayPacket(buffer.readBlockPos(), buffer.readInt());
        }

        public static void handle(UpdateTimerDelayPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player != null) {
                    net.minecraft.world.level.Level level = player.level();
                    if (level.isLoaded(msg.pos)) {
                        net.minecraft.world.level.block.entity.BlockEntity be = level.getBlockEntity(msg.pos);
                        if (be instanceof RedstoneTimerBlock.RedstoneTimerBlockEntity timerBE) {
                            timerBE.setDelay(msg.delay);
                        }
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
