package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import com.grenadeMod.ModItems;
import com.grenadeMod.compat.asval.AsValAnimatedItem;
import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Supplier;

public class ModNetworking {

    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel INSTANCE = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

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

    public static void sendAsValAnim(ServerPlayer shooter, String animKey, long seq) {
        INSTANCE.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> shooter),
                new AsValAnimS2CPacket(shooter.getId(), animKey, seq));
    }

    public static void sendAsValState(ServerPlayer player, ItemStack gunStack) {
        CompoundTag tag = gunStack.getOrCreateTag();
        INSTANCE.send(PacketDistributor.PLAYER.with(() -> player),
                new AsValStateS2CPacket(
                        tag.getBoolean(AsValAnimatedItem.NBT_LOADED),
                        tag.getDouble(AsValAnimatedItem.NBT_AMMO),
                        tag.getString(AsValAnimatedItem.NBT_TYPE),
                        tag.getBoolean(AsValAnimatedItem.NBT_ACTION)
                ));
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

        INSTANCE.registerMessage(id++, AsValAnimS2CPacket.class,
                AsValAnimS2CPacket::encode, AsValAnimS2CPacket::decode, AsValAnimS2CPacket::handle);

        INSTANCE.registerMessage(id++, AsValStateS2CPacket.class,
                AsValStateS2CPacket::encode, AsValStateS2CPacket::decode, AsValStateS2CPacket::handle);

        INSTANCE.registerMessage(id++, AsValAimTogglePacket.class,
                AsValAimTogglePacket::encode, AsValAimTogglePacket::decode, AsValAimTogglePacket::handle);

        INSTANCE.registerMessage(id++, AsValReloadPacket.class,
                AsValReloadPacket::encode, AsValReloadPacket::decode, AsValReloadPacket::handle);

        INSTANCE.registerMessage(id++, AsValFirePacket.class,
                AsValFirePacket::encode, AsValFirePacket::decode, AsValFirePacket::handle);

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


        // New RS camera (keycard + anchor block) packets
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraStartS2CPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraStartS2CPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraStartS2CPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraStartS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraHudUpdateS2CPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraHudUpdateS2CPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraHudUpdateS2CPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraHudUpdateS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraStopS2CPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraStopS2CPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraStopS2CPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraStopS2CPacket::handle);

        // RS camera possession: client->server controls
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraLookC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraLookC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraLookC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraLookC2SPacket::handle);

        // RS camera possession: client->server offsets for driving camera-linked weapon aim
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraAimOffsetsC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraAimOffsetsC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraAimOffsetsC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraAimOffsetsC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraStopC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraStopC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraStopC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraStopC2SPacket::handle);

        // RS camera HUD config (hex color + HUD ON/OFF)
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.SetRsCameraHudConfigC2SPacket.class,
                com.grenadeMod.compat.rscamera.SetRsCameraHudConfigC2SPacket::encode,
                com.grenadeMod.compat.rscamera.SetRsCameraHudConfigC2SPacket::decode,
                com.grenadeMod.compat.rscamera.SetRsCameraHudConfigC2SPacket::handle);

        // RS camera night vision toggle while viewing (keybind I)
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraNightVisionToggleC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraNightVisionToggleC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraNightVisionToggleC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraNightVisionToggleC2SPacket::handle);

        // RS camera -> control node linking (ship-safe)
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraLinkC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraLinkC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraLinkC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraLinkC2SPacket::handle);

        // RS camera -> weapon aim linking via crusty_chunks:cable (ship-safe)
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraAimSelectC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraAimSelectC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraAimSelectC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraAimSelectC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraAimLinkC2SPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraAimLinkC2SPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraAimLinkC2SPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraAimLinkC2SPacket::handle);

        // RS camera: link feedback overlay (ship-safe)
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.rscamera.RsCameraLinkFeedbackS2CPacket.class,
                com.grenadeMod.compat.rscamera.RsCameraLinkFeedbackS2CPacket::encode,
                com.grenadeMod.compat.rscamera.RsCameraLinkFeedbackS2CPacket::decode,
                com.grenadeMod.compat.rscamera.RsCameraLinkFeedbackS2CPacket::handle);

        // Modular radar map screen packets
        INSTANCE.registerMessage(id++, com.grenadeMod.compat.radar.OpenModularRadarMapS2CPacket.class,
                com.grenadeMod.compat.radar.OpenModularRadarMapS2CPacket::encode,
                com.grenadeMod.compat.radar.OpenModularRadarMapS2CPacket::decode,
                com.grenadeMod.compat.radar.OpenModularRadarMapS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.radar.ModularRadarSnapshotS2CPacket.class,
                com.grenadeMod.compat.radar.ModularRadarSnapshotS2CPacket::encode,
                com.grenadeMod.compat.radar.ModularRadarSnapshotS2CPacket::decode,
                com.grenadeMod.compat.radar.ModularRadarSnapshotS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.radar.RequestModularRadarSnapshotC2SPacket.class,
                com.grenadeMod.compat.radar.RequestModularRadarSnapshotC2SPacket::encode,
                com.grenadeMod.compat.radar.RequestModularRadarSnapshotC2SPacket::decode,
                com.grenadeMod.compat.radar.RequestModularRadarSnapshotC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.radar.SmallRadarHudSnapshotS2CPacket.class,
                com.grenadeMod.compat.radar.SmallRadarHudSnapshotS2CPacket::encode,
                com.grenadeMod.compat.radar.SmallRadarHudSnapshotS2CPacket::decode,
                com.grenadeMod.compat.radar.SmallRadarHudSnapshotS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.radar.RequestSmallRadarHudSnapshotC2SPacket.class,
                com.grenadeMod.compat.radar.RequestSmallRadarHudSnapshotC2SPacket::encode,
                com.grenadeMod.compat.radar.RequestSmallRadarHudSnapshotC2SPacket::decode,
                com.grenadeMod.compat.radar.RequestSmallRadarHudSnapshotC2SPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.aws.MissileWarningHudSnapshotS2CPacket.class,
                com.grenadeMod.compat.aws.MissileWarningHudSnapshotS2CPacket::encode,
                com.grenadeMod.compat.aws.MissileWarningHudSnapshotS2CPacket::decode,
                com.grenadeMod.compat.aws.MissileWarningHudSnapshotS2CPacket::handle);

        INSTANCE.registerMessage(id++, com.grenadeMod.compat.aws.RequestMissileWarningHudSnapshotC2SPacket.class,
                com.grenadeMod.compat.aws.RequestMissileWarningHudSnapshotC2SPacket::encode,
                com.grenadeMod.compat.aws.RequestMissileWarningHudSnapshotC2SPacket::decode,
                com.grenadeMod.compat.aws.RequestMissileWarningHudSnapshotC2SPacket::handle);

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

public static class AsValAnimS2CPacket {
    public final int entityId;
    public final String animKey;
    public final long seq;

    public AsValAnimS2CPacket(int entityId, String animKey, long seq) {
        this.entityId = entityId;
        this.animKey = animKey == null ? "" : animKey;
        this.seq = seq;
    }

    public static void encode(AsValAnimS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(msg.animKey);
        buf.writeLong(msg.seq);
    }

    public static AsValAnimS2CPacket decode(FriendlyByteBuf buf) {
        return new AsValAnimS2CPacket(buf.readInt(), buf.readUtf(32), buf.readLong());
    }

    public static void handle(AsValAnimS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> com.grenadeMod.client.asval.AsValClientAnimHooks.onAsValAnim(msg.entityId, msg.animKey, msg.seq));
        });
        ctx.get().setPacketHandled(true);
    }
}

public static class AsValStateS2CPacket {
    public final boolean loaded;
    public final double ammo;
    public final String type;
    public final boolean action;

    public AsValStateS2CPacket(boolean loaded, double ammo, String type, boolean action) {
        this.loaded = loaded;
        this.ammo = ammo;
        this.type = type == null ? "" : type;
        this.action = action;
    }

    public static void encode(AsValStateS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.loaded);
        buf.writeDouble(msg.ammo);
        buf.writeUtf(msg.type);
        buf.writeBoolean(msg.action);
    }

    public static AsValStateS2CPacket decode(FriendlyByteBuf buf) {
        return new AsValStateS2CPacket(buf.readBoolean(), buf.readDouble(), buf.readUtf(32), buf.readBoolean());
    }

    public static void handle(AsValStateS2CPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> {
                        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                        if (mc.player == null) return;
                        ItemStack main = mc.player.getMainHandItem();
                        if (!(main.getItem() instanceof AsValAnimatedItem)) return;
                        CompoundTag tag = main.getOrCreateTag();
                        tag.putBoolean(AsValAnimatedItem.NBT_LOADED, msg.loaded);
                        tag.putDouble(AsValAnimatedItem.NBT_AMMO, Math.max(0.0D, msg.ammo));
                        tag.putString(AsValAnimatedItem.NBT_TYPE, msg.type == null ? AsValAnimatedItem.WARIUM_TYPE_EMPTY : msg.type);
                        tag.putBoolean(AsValAnimatedItem.NBT_ACTION, msg.action);
                    });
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

    public static class AsValAimTogglePacket {
        private final boolean aiming;
        private final long seq;

        public AsValAimTogglePacket(boolean aiming, long seq) {
            this.aiming = aiming;
            this.seq = seq;
        }

        public static void encode(AsValAimTogglePacket msg, FriendlyByteBuf buffer) {
            buffer.writeBoolean(msg.aiming);
            buffer.writeLong(msg.seq);
        }

        public static AsValAimTogglePacket decode(FriendlyByteBuf buffer) {
            return new AsValAimTogglePacket(buffer.readBoolean(), buffer.readLong());
        }

        public static void handle(AsValAimTogglePacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;

                ItemStack mainHand = player.getMainHandItem();
                if (!(mainHand.getItem() instanceof AsValAnimatedItem)) return;

                long now = player.level().getGameTime();
                if (AsValAnimatedItem.isBusy(mainHand, now)) {
                    return;
                }

                var tag = mainHand.getOrCreateTag();
                tag.putBoolean(AsValAnimatedItem.NBT_AIMING, msg.aiming);

                String animKey = msg.aiming ? "ADS" : "UnADS";
                AsValAnimatedItem.primeServerOneShot(tag, animKey, msg.seq, now);
                sendAsValAnim(player, animKey, msg.seq);
                player.getInventory().setChanged();
            });
            ctx.get().setPacketHandled(true);
        }
    }


    public static class AsValReloadPacket {
        public AsValReloadPacket() {
        }

        public static void encode(AsValReloadPacket msg, FriendlyByteBuf buffer) {
        }

        public static AsValReloadPacket decode(FriendlyByteBuf buffer) {
            return new AsValReloadPacket();
        }

        public static void handle(AsValReloadPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;

                ItemStack mainHand = player.getMainHandItem();
                if (!(mainHand.getItem() instanceof AsValAnimatedItem)) return;

                long now = player.level().getGameTime();
                if (AsValAnimatedItem.isBusy(mainHand, now)) {
                    return;
                }

                ItemStack offHand = player.getOffhandItem();
                AsValAnimatedItem.ReloadAction action = AsValAnimatedItem.determineReloadAction(mainHand, offHand);
                if (action == AsValAnimatedItem.ReloadAction.NONE) {
                    if (AsValAnimatedItem.isMediumMagazine(offHand) && !AsValAnimatedItem.isAcceptedMagazine(offHand)) {
                        player.displayClientMessage(Component.literal("AS VAL only accepts empty magazines or magazines loaded with medium stealth bullets.").withStyle(ChatFormatting.RED), true);
                    } else if (AsValAnimatedItem.gunHasMagazine(mainHand)) {
                        player.displayClientMessage(Component.literal("AS VAL is already loaded.").withStyle(ChatFormatting.RED), true);
                    } else {
                        player.displayClientMessage(Component.literal("AS VAL has no magazine.").withStyle(ChatFormatting.RED), true);
                    }
                    return;
                }

                CompoundTag tag = mainHand.getOrCreateTag();
                long seq = AsValAnimatedItem.nextAnimSeq(tag);
                String animKey;
                if (action == AsValAnimatedItem.ReloadAction.LOAD) {
                    ItemStack storedMagazine = offHand.copy();
                    storedMagazine.setCount(1);
                    double ammo = AsValAnimatedItem.getMagazineAmmo(storedMagazine);
                    String type = AsValAnimatedItem.getMagazineType(storedMagazine);
                    AsValAnimatedItem.setGunMagazineData(mainHand, true, ammo, type);

                    offHand.shrink(1);
                    if (offHand.isEmpty()) {
                        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    }
                    animKey = "reload";
                } else {
                    ItemStack returnedMagazine = AsValAnimatedItem.createMagazineFromGun(mainHand);
                    AsValAnimatedItem.setGunMagazineData(mainHand, false, 0.0D, AsValAnimatedItem.WARIUM_TYPE_EMPTY);

                    if (player.getOffhandItem().isEmpty()) {
                        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, returnedMagazine.copy());
                    } else if (!player.addItem(returnedMagazine.copy())) {
                        player.drop(returnedMagazine, false);
                    }
                    animKey = "unload";
                }

                AsValAnimatedItem.primeServerOneShot(tag, animKey, seq, now);
                sendAsValState(player, mainHand);
                sendAsValAnim(player, animKey, seq);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                player.containerMenu.broadcastChanges();
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class AsValFirePacket {
        public AsValFirePacket() {}

        public static void encode(AsValFirePacket msg, FriendlyByteBuf buffer) {}

        public static AsValFirePacket decode(FriendlyByteBuf buffer) {
            return new AsValFirePacket();
        }

        public static void handle(AsValFirePacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;

                ItemStack mainHand = player.getMainHandItem();
                if (!(mainHand.getItem() instanceof AsValAnimatedItem)) return;

                long now = player.level().getGameTime();
                if (AsValAnimatedItem.isActionBusy(mainHand, now)) {
                    return;
                }

                CompoundTag tag = mainHand.getOrCreateTag();
                long nextFireTick = tag.getLong("AsValNextFireTick");
                if (now < nextFireTick) {
                    return;
                }

                if (!tag.getBoolean(AsValAnimatedItem.NBT_LOADED)) {
                    long lastEmpty = tag.getLong("AsValLastEmptyMsgTick");
                    if (now - lastEmpty >= 10L) {
                        player.displayClientMessage(Component.literal("AS VAL is empty.").withStyle(ChatFormatting.RED), true);
                        tag.putLong("AsValLastEmptyMsgTick", now);
                    }
                    sendAsValState(player, mainHand);
                    return;
                }

                double ammoBefore = Math.max(0.0D, tag.getDouble(AsValAnimatedItem.NBT_AMMO));
                if (ammoBefore <= 0.0D) {
                    tag.putDouble(AsValAnimatedItem.NBT_AMMO, 0.0D);
                    tag.putBoolean(AsValAnimatedItem.NBT_LOADED, true);
                    tag.putString(AsValAnimatedItem.NBT_TYPE, AsValAnimatedItem.WARIUM_TYPE_EMPTY);
                    tag.putBoolean(AsValAnimatedItem.NBT_ACTION, false);
                    long lastEmpty = tag.getLong("AsValLastEmptyMsgTick");
                    if (now - lastEmpty >= 10L) {
                        player.displayClientMessage(Component.literal("AS VAL is empty.").withStyle(ChatFormatting.RED), true);
                        tag.putLong("AsValLastEmptyMsgTick", now);
                    }
                    sendAsValState(player, mainHand);
                    return;
                }

                boolean aiming = tag.getBoolean(AsValAnimatedItem.NBT_AIMING);
                String animKey = aiming ? "ADS-Fire" : "hipfire";

                player.getCapability(net.mcreator.crustychunks.network.CrustyChunksModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(vars -> {
                    vars.AimDownSights = aiming;
                    vars.syncPlayerVariables(player);
                });

                tag.putBoolean(AsValAnimatedItem.NBT_ACTION, false);
                net.mcreator.crustychunks.procedures.RifleFireScriptProcedure.execute(player.level(), player.getX(), player.getY(), player.getZ(), player, mainHand);

                double ammoAfter = Math.max(0.0D, tag.getDouble(AsValAnimatedItem.NBT_AMMO));
                if (ammoAfter >= ammoBefore) {
                    return;
                }

                if (ammoAfter <= 0.0D) {
                    tag.putDouble(AsValAnimatedItem.NBT_AMMO, 0.0D);
                    tag.putBoolean(AsValAnimatedItem.NBT_LOADED, true);
                    tag.putString(AsValAnimatedItem.NBT_TYPE, AsValAnimatedItem.WARIUM_TYPE_EMPTY);
                    tag.putBoolean(AsValAnimatedItem.NBT_ACTION, false);
                } else {
                    tag.putBoolean(AsValAnimatedItem.NBT_ACTION, true);
                }

                tag.putLong("AsValNextFireTick", now + AsValAnimatedItem.durationTicksFor(animKey));

                long seq = AsValAnimatedItem.nextAnimSeq(tag);
                sendAsValAnim(player, animKey, seq);
                giveAsValMediumCasing(player);
                sendAsValState(player, mainHand);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                player.containerMenu.broadcastChanges();
            });
            ctx.get().setPacketHandled(true);
        }

        private static void giveAsValMediumCasing(ServerPlayer player) {
            var casingItem = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("crusty_chunks", "medium_casing"));
            if (casingItem == null) return;

            ItemStack casing = new ItemStack(casingItem);
            if (!player.addItem(casing)) {
                player.drop(casing, false);
            }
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
            ctx.enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    () -> () -> {
                        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                        if (mc.player == null) return;

                        // Pitch: look up (negative is up in MC rotations)
                        mc.player.setXRot(mc.player.getXRot() - msg.pitchDeg);

                        // Yaw: left/right
                        mc.player.setYRot(mc.player.getYRot() + msg.yawDeg);
                        mc.player.yRotO = mc.player.getYRot();
                    }));
            ctx.setPacketHandled(true);
        }
    }

}