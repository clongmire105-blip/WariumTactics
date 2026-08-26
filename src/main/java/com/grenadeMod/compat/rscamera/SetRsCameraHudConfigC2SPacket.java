package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.laserdesignator.LaserFrequency;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Server-side apply for RS Camera HUD configuration.
 * Triggered by right-clicking the RS Camera block with control_shifter or multi_configure_tool.
 */
public class SetRsCameraHudConfigC2SPacket {

    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation MULTI_CONFIGURE_ID = new ResourceLocation("valkyrien_warium", "multi_configure_tool");

    private final BlockPos cameraPos;
    private final int argb;
    private final boolean hudEnabled;
    private final boolean nightVision;
    private final byte mountModeId;
    private final int laserFrequency;

    public SetRsCameraHudConfigC2SPacket(BlockPos cameraPos, int argb, boolean hudEnabled, boolean nightVision,
                                         RsCameraBlockEntity.CameraMountMode mountMode, int laserFrequency) {
        this.cameraPos = cameraPos;
        this.argb = argb;
        this.hudEnabled = hudEnabled;
        this.nightVision = nightVision;
        this.mountModeId = (byte) (mountMode == null ? RsCameraBlockEntity.CameraMountMode.TOP.id : mountMode.id);
        this.laserFrequency = LaserFrequency.sanitize(laserFrequency);
    }

    public SetRsCameraHudConfigC2SPacket(BlockPos cameraPos, int argb, boolean hudEnabled, boolean nightVision,
                                         byte mountModeId, int laserFrequency) {
        this.cameraPos = cameraPos;
        this.argb = argb;
        this.hudEnabled = hudEnabled;
        this.nightVision = nightVision;
        this.mountModeId = mountModeId;
        this.laserFrequency = LaserFrequency.sanitize(laserFrequency);
    }

    public static void encode(SetRsCameraHudConfigC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.cameraPos);
        buf.writeInt(msg.argb);
        buf.writeBoolean(msg.hudEnabled);
        buf.writeBoolean(msg.nightVision);
        buf.writeByte(msg.mountModeId);
        buf.writeVarInt(msg.laserFrequency);
    }

    public static SetRsCameraHudConfigC2SPacket decode(FriendlyByteBuf buf) {
        return new SetRsCameraHudConfigC2SPacket(
                buf.readBlockPos(),
                buf.readInt(),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readByte(),
                buf.readVarInt()
        );
    }

    private static boolean isConfigTool(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && (key.equals(CONTROL_SHIFTER_ID) || key.equals(MULTI_CONFIGURE_ID));
    }

    public static void handle(SetRsCameraHudConfigC2SPacket msg, java.util.function.Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            Level level = sp.level();
            if (!level.isLoaded(msg.cameraPos)) return;

            // Must be holding a valid config tool.
            if (!isConfigTool(sp.getMainHandItem()) && !isConfigTool(sp.getOffhandItem())) return;

            // Must be close enough (VS ships: msg.cameraPos is shipyard-space; convert to world).
            double distSqr;
            try {
                Vec3 camCenter = Vec3.atCenterOf(msg.cameraPos);
                if (ModList.get().isLoaded("valkyrienskies")) {
                    try {
                        camCenter = com.grenadeMod.compat.ValkyrienSkiesHelper.toWorldCoordinates(level, camCenter);
                    } catch (Throwable ignored) {}
                }
                distSqr = sp.position().distanceToSqr(camCenter);
            } catch (Throwable t) {
                distSqr = sp.blockPosition().distSqr(msg.cameraPos);
            }
            if (distSqr > (8.0 * 8.0)) return;

            BlockEntity be = level.getBlockEntity(msg.cameraPos);
            if (!(be instanceof RsCameraBlockEntity rbe)) return;

            int argb = msg.argb;
            if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);

            rbe.setHudColor(argb);
            rbe.setHudEnabled(msg.hudEnabled);
            rbe.setNightVisionEnabled(rbe.hasNightVisionUpgrade() && msg.nightVision);
            rbe.setMountMode(RsCameraBlockEntity.CameraMountMode.fromId(msg.mountModeId));
            if (rbe.hasLaserDesignatorUpgrade()) {
                rbe.setLaserFrequency(msg.laserFrequency);
            }
            rbe.setChanged();

            level.sendBlockUpdated(msg.cameraPos, level.getBlockState(msg.cameraPos), level.getBlockState(msg.cameraPos), 3);

            // Mirror config into the linked vehicle control node (preferred source of truth).
            if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                try {
                    RsCameraLinkSavedData links = RsCameraLinkSavedData.get(sl);
                    BlockPos controlPos = links.getLinkedControlForCamera(msg.cameraPos);
                    if (controlPos != null) {
                        BlockEntity cbe = sl.getBlockEntity(controlPos);
                        if (cbe != null) {
                            cbe.getPersistentData().putInt("CamHudColor", argb);
                            cbe.getPersistentData().putBoolean("CamHudEnabled", msg.hudEnabled);
                            cbe.getPersistentData().putBoolean("CamNightVision", rbe.hasNightVisionUpgrade() && msg.nightVision);
                            cbe.getPersistentData().putByte("CamMountMode", msg.mountModeId);
                            if (rbe.hasLaserDesignatorUpgrade()) {
                                cbe.getPersistentData().putInt("CamLaserFrequencyHz", msg.laserFrequency);
                            }
                            cbe.setChanged();
                            sl.sendBlockUpdated(controlPos, sl.getBlockState(controlPos), sl.getBlockState(controlPos), 3);
                        }
                    }
                } catch (Throwable ignored) {}

                // If anyone is currently viewing this camera, push a live update so it takes effect immediately.
                RsCameraViewState.pushResolvedHudConfigUpdate(sl, msg.cameraPos);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
