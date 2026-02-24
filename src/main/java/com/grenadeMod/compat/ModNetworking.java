package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.ModItems;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public class ModNetworking {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    public static void sendCameraViewTo(ServerPlayer player, int entityId) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player),
                new com.grenadeMod.compat.camera.SetCameraViewS2CPacket(entityId));
    }

    public static void sendToPlayer(ServerPlayer player, Object msg) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void sendFlashOnly(ServerPlayer target, int ticks) {
        // Visual-only flash effect (no tinnitus). Uses FlashbangVisualOnlyPacket if registered.
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> target), new FlashbangVisualOnlyPacket(ticks, 1.0f));
    }

    /**
     * KS-23: explicit S2C trigger so Gecko one-shots always play even when stack NBT sync is delayed.
     *
     * We include a monotonically increasing sequence so the client can retrigger the same key
     * without it being swallowed.
     */
    public static void sendKs23Anim(ServerPlayer shooter, String animKey, long seq) {
        // Send to everyone tracking the shooter (and the shooter themselves) so only the correct entity animates.
        INSTANCE.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> shooter),
                new Ks23AnimS2CPacket(shooter.getId(), animKey, seq));
    }

    /** Back-compat overload (NOT reliable for retriggering identical keys). Prefer the seq overload. */
    public static void sendKs23Anim(ServerPlayer target, String animKey) {
        sendKs23Anim(target, animKey, System.nanoTime());
    }

    /** KS-23: client camera recoil kick (pitch up, yaw left/right). */
    public static void sendKs23Recoil(ServerPlayer target, float pitchDeg, float yawDeg) {
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> target), new Ks23RecoilS2CPacket(pitchDeg, yawDeg));
    }


    public static void register() {
        int id = 0;

        // Core packets
        INSTANCE.registerMessage(id++, UpdateTimerDelayPacket.class,
                UpdateTimerDelayPacket::encode, UpdateTimerDelayPacket::decode, UpdateTimerDelayPacket::handle);

        INSTANCE.registerMessage(id++, FlashbangEffectPacket.class,
                FlashbangEffectPacket::encode, FlashbangEffectPacket::decode, FlashbangEffectPacket::handle);

        INSTANCE.registerMessage(id++, FlashbangVisualOnlyPacket.class,
                FlashbangVisualOnlyPacket::encode, FlashbangVisualOnlyPacket::decode, FlashbangVisualOnlyPacket::handle);

        INSTANCE.registerMessage(id++, EradicatorTargetPacket.class,
                EradicatorTargetPacket::encode, EradicatorTargetPacket::decode, EradicatorTargetPacket::handle);

        INSTANCE.registerMessage(id++, EradicatorStatsPacket.class,
                EradicatorStatsPacket::encode, EradicatorStatsPacket::decode, EradicatorStatsPacket::handle);

        INSTANCE.registerMessage(id++, IglaReloadPacket.class,
                IglaReloadPacket::encode, IglaReloadPacket::decode, IglaReloadPacket::handle);

        INSTANCE.registerMessage(id++, Ks23ReloadPacket.class,
                Ks23ReloadPacket::encode, Ks23ReloadPacket::decode, Ks23ReloadPacket::handle);

        INSTANCE.registerMessage(id++, Ks23AnimS2CPacket.class,
                Ks23AnimS2CPacket::encode, Ks23AnimS2CPacket::decode, Ks23AnimS2CPacket::handle);

        INSTANCE.registerMessage(id++, Ks23RecoilS2CPacket.class,
                Ks23RecoilS2CPacket::encode, Ks23RecoilS2CPacket::decode, Ks23RecoilS2CPacket::handle);


        // Optional: KS-23 aim toggle (only if your KS23 item uses the tag)
        INSTANCE.registerMessage(id++, Ks23AimTogglePacket.class,
                Ks23AimTogglePacket::encode, Ks23AimTogglePacket::decode, Ks23AimTogglePacket::handle);

        // Fuel HUD packets
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket.class,
                com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::encode,
                com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::decode,
                com.grenadeMod.compat.fuel.RequestFuelSummaryC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.fuel.FuelSummaryS2CPacket.class,
                com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::encode,
                com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::decode,
                com.grenadeMod.compat.fuel.FuelSummaryS2CPacket::handle);

        // Weapon HUD packets
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket.class,
                com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::encode,
                com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::decode,
                com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.weapon.WeaponHudS2CPacket.class,
                com.grenadeMod.compat.weapon.WeaponHudS2CPacket::encode,
                com.grenadeMod.compat.weapon.WeaponHudS2CPacket::decode,
                com.grenadeMod.compat.weapon.WeaponHudS2CPacket::handle);

        // HUD color customization
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.hud.SetHudColorC2SPacket.class,
                com.grenadeMod.compat.hud.SetHudColorC2SPacket::encode,
                com.grenadeMod.compat.hud.SetHudColorC2SPacket::decode,
                com.grenadeMod.compat.hud.SetHudColorC2SPacket::handle);

        // Camera packets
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
        RadarTransponderFeature.registerPacketsOnce();
    }

    // ----------------------------
    // Packets
    // ----------------------------

    
public static class Ks23AnimS2CPacket {
    public final int entityId;
    public final String animKey;
    public final long seq;

    public Ks23AnimS2CPacket(int entityId, String animKey, long seq) {
        this.entityId = entityId;
        this.animKey = animKey == null ? "" : animKey;
        this.seq = seq;
    }

    public static void encode(Ks23AnimS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(msg.animKey);
        buf.writeLong(msg.seq);
    }

    public static Ks23AnimS2CPacket decode(FriendlyByteBuf buf) {
        return new Ks23AnimS2CPacket(buf.readInt(), buf.readUtf(32), buf.readLong());
    }

    public static void handle(Ks23AnimS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.grenadeMod.client.ks23.Ks23ClientAnimHooks.onKs23Anim(msg.entityId, msg.animKey, msg.seq));
        });
        ctx.get().setPacketHandled(true);
    }
}

public static class IglaReloadPacket {
        public IglaReloadPacket() {}
        public static void encode(IglaReloadPacket msg, FriendlyByteBuf buffer) {}
        public static IglaReloadPacket decode(FriendlyByteBuf buffer) { return new IglaReloadPacket(); }

        public static void handle(IglaReloadPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;

                ItemStack mainHand = player.getMainHandItem();
                if (mainHand.getItem() instanceof com.grenadeMod.IglaItem) {
                    net.minecraft.nbt.CompoundTag tag = mainHand.getOrCreateTag();
                    if (!tag.getBoolean(com.grenadeMod.IglaItem.NBT_LOADED)) {
                        ItemStack offHand = player.getOffhandItem();
                        var rocket = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(com.grenadeMod.IglaItem.ROCKET_ID);
                        if (rocket != null && offHand.getItem() == rocket) {
                            tag.putBoolean(com.grenadeMod.IglaItem.NBT_LOADED, true);
                            offHand.shrink(1);
                            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                                    net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC,
                                    net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 1.0F);
                        }
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Ks23ReloadPacket {
        public Ks23ReloadPacket() {}
        public static void encode(Ks23ReloadPacket msg, FriendlyByteBuf buffer) {}
        public static Ks23ReloadPacket decode(FriendlyByteBuf buffer) { return new Ks23ReloadPacket(); }

        public static void handle(Ks23ReloadPacket msg, Supplier<NetworkEvent.Context> ctx) {
    ctx.get().enqueueWork(() -> {
        ServerPlayer player = ctx.get().getSender();
        if (player == null) return;

        ItemStack mainHand = player.getMainHandItem();
        if (!(mainHand.getItem() instanceof Ks23AnimatedItem)) return;

        boolean started = Ks23AnimatedItem.beginReloadOrUnload(player, mainHand);

        // Always refresh actionbar after attempt (started or blocked)
        var tag = mainHand.getOrCreateTag();
        int ammo = (int)Math.floor(tag.getDouble(Ks23AnimatedItem.NBT_AMMO));
        String type = tag.getString(Ks23AnimatedItem.NBT_TYPE);
    });
    ctx.get().setPacketHandled(true);
}

        private static void dropOverflowShells(ServerLevel level, ServerPlayer player, String type, int count) {
            if (count <= 0) return;

            ItemStack drop;
                    if (Ks23AnimatedItem.TYPE_BARRACUDA.equals(type)) drop = new ItemStack(ModItems.FOUR_GAUGE_SLUG.get());
                    else if (Ks23AnimatedItem.TYPE_FLECHETTE.equals(type)) drop = new ItemStack(ModItems.FOUR_GAUGE_FLECHETTE.get());
                    else if (Ks23AnimatedItem.TYPE_ZVEZDA.equals(type)) drop = new ItemStack(ModItems.FOUR_GAUGE_ZVEZDA.get());
                    else drop = new ItemStack(ModItems.FOUR_GAUGE_BUCKSHOT.get());
            drop.setCount(count);

            ItemEntity ent = new ItemEntity(level, player.getX(), player.getY() + 0.5, player.getZ(), drop);
            ent.setPickUpDelay(10);
            level.addFreshEntity(ent);
        }

    }

    public static class Ks23AimTogglePacket {
        public Ks23AimTogglePacket() {}
        public static void encode(Ks23AimTogglePacket msg, FriendlyByteBuf buffer) {}
        public static Ks23AimTogglePacket decode(FriendlyByteBuf buffer) { return new Ks23AimTogglePacket(); }

        public static void handle(Ks23AimTogglePacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;

                ItemStack mainHand = player.getMainHandItem();
                if (!(mainHand.getItem() instanceof Ks23AnimatedItem)) return;

                // NOTE: This requires Ks23AnimatedItem to define NBT_AIMING.
                var tag = mainHand.getOrCreateTag();
                boolean aiming = tag.getBoolean(Ks23AnimatedItem.NBT_AIMING);
                tag.putBoolean(Ks23AnimatedItem.NBT_AIMING, !aiming);

                player.getInventory().setChanged();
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
            ctx.get().enqueueWork(() ->
                    com.grenadeMod.client.BossMusicManager.updateEradicatorStats(msg.entityId, msg.health, msg.maxHealth));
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
            ctx.get().enqueueWork(() ->
                    com.grenadeMod.client.BossMusicManager.setTargeted(msg.targeted, msg.eradicatorId));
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
            ctx.get().enqueueWork(() ->
                    com.grenadeMod.FlashbangClientHandler.receiveFlashbang(msg.duration, msg.strength));
            ctx.get().setPacketHandled(true);
        }
    }
/** Flash-only variant (no tinnitus, no muting). Used by 4-Gauge Zvezda. */
public static class FlashbangVisualOnlyPacket {
    private final int duration;
    private final float strength;

    public FlashbangVisualOnlyPacket(int duration, float strength) {
        this.duration = duration;
        this.strength = strength;
    }

    public static void encode(FlashbangVisualOnlyPacket msg, FriendlyByteBuf buffer) {
        buffer.writeInt(msg.duration);
        buffer.writeFloat(msg.strength);
    }

    public static FlashbangVisualOnlyPacket decode(FriendlyByteBuf buffer) {
        return new FlashbangVisualOnlyPacket(buffer.readInt(), buffer.readFloat());
    }

    public static void handle(FlashbangVisualOnlyPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                com.grenadeMod.FlashbangClientHandler.receiveFlashOnly(msg.duration, msg.strength));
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
                if (player == null) return;

                var level = player.level();
                if (!level.isLoaded(msg.pos)) return;

                var be = level.getBlockEntity(msg.pos);
                if (be instanceof RedstoneTimerBlock.RedstoneTimerBlockEntity timerBE) {
                    timerBE.setDelay(msg.delay);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }




    /** S2C: apply camera recoil on the client. */
    public static class Ks23RecoilS2CPacket {
        private final float pitchDeg;
        private final float yawDeg;

        public Ks23RecoilS2CPacket(float pitchDeg, float yawDeg) {
            this.pitchDeg = pitchDeg;
            this.yawDeg = yawDeg;
        }

        public static void encode(Ks23RecoilS2CPacket msg, FriendlyByteBuf buf) {
            buf.writeFloat(msg.pitchDeg);
            buf.writeFloat(msg.yawDeg);
        }

        public static Ks23RecoilS2CPacket decode(FriendlyByteBuf buf) {
            return new Ks23RecoilS2CPacket(buf.readFloat(), buf.readFloat());
        }

        public static void handle(Ks23RecoilS2CPacket msg, Supplier<NetworkEvent.Context> ctxSup) {
            NetworkEvent.Context ctx = ctxSup.get();
            ctx.enqueueWork(() -> {
                // Client-only.
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (mc.player == null) return;

                // Pitch: look up (negative is up in MC rotations)
                mc.player.setXRot(mc.player.getXRot() - msg.pitchDeg);

                // Yaw: left/right
                mc.player.setYRot(mc.player.getYRot() + msg.yawDeg);
                mc.player.yRotO = mc.player.getYRot();
            });
            ctx.setPacketHandled(true);
        }
    }

}