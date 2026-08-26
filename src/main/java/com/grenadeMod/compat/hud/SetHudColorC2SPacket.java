package com.grenadeMod.compat.hud;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.registries.ForgeRegistries;

public class SetHudColorC2SPacket {

    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation MULTI_CONFIGURE_ID = new ResourceLocation("valkyrien_warium", "multi_configure_tool");
    private static final ResourceLocation CONTROL_NODE_BLOCK_ID = new ResourceLocation("valkyrien_warium", "vehicle_control_node");

    private final BlockPos controlPos;
    private final int argb;
    private final boolean hudEnabled;
    private final int featureMask;

    public SetHudColorC2SPacket(BlockPos controlPos, int argb, boolean hudEnabled) {
        this(controlPos, argb, hudEnabled, HudFeatureConfig.ALL);
    }

    public SetHudColorC2SPacket(BlockPos controlPos, int argb, boolean hudEnabled, int featureMask) {
        this.controlPos = controlPos;
        this.argb = argb;
        this.hudEnabled = hudEnabled;
        this.featureMask = HudFeatureConfig.sanitize(featureMask);
    }

    public static void encode(SetHudColorC2SPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.controlPos);
        buf.writeInt(msg.argb);
        buf.writeBoolean(msg.hudEnabled);
        buf.writeInt(msg.featureMask);
    }

    public static SetHudColorC2SPacket decode(FriendlyByteBuf buf) {
        return new SetHudColorC2SPacket(buf.readBlockPos(), buf.readInt(), buf.readBoolean(), buf.readInt());
    }

    public static void handle(SetHudColorC2SPacket msg, java.util.function.Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null) return;

            Level level = sp.level();
            if (!level.isLoaded(msg.controlPos)) return;

            // Must be holding the control_shifter (either hand) when applying.
            ItemStack main = sp.getMainHandItem();
            ItemStack off = sp.getOffhandItem();
            ResourceLocation mainId = ForgeRegistries.ITEMS.getKey(main.getItem());
            ResourceLocation offId = ForgeRegistries.ITEMS.getKey(off.getItem());
            boolean hasShifter = isConfigTool(mainId) || isConfigTool(offId);
            if (!hasShifter) return;

            // A VS-mounted block position is in shipyard coordinates. Compare the
            // player against its transformed world-space center so valid edits are
            // not discarded merely because the node is on a ship.
            Vec3 controlCenter = ValkyrienSkiesHelper.toWorldCoordinates(
                    level, Vec3.atCenterOf(msg.controlPos));
            if (sp.position().distanceToSqr(controlCenter) > (8.0D * 8.0D)) return;

            // Must target the actual control node block.
            ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(msg.controlPos).getBlock());
            if (blockId == null || !blockId.equals(CONTROL_NODE_BLOCK_ID)) return;

            BlockEntity be = level.getBlockEntity(msg.controlPos);
            if (be == null) return;

            // Force alpha to something visible if user provided 0 alpha.
            int argb = msg.argb;
            if ((argb >>> 24) == 0) argb = (0xFF << 24) | (argb & 0x00FFFFFF);

            be.getPersistentData().putInt("HudColor", argb);
            be.getPersistentData().putBoolean("HudEnabled", msg.hudEnabled);
            be.getPersistentData().putInt("HudFeatureMask", msg.featureMask);
            be.setChanged();
            level.sendBlockUpdated(msg.controlPos, level.getBlockState(msg.controlPos), level.getBlockState(msg.controlPos), 3);
        });
        ctx.get().setPacketHandled(true);
    }

    private static boolean isConfigTool(ResourceLocation id) {
        return CONTROL_SHIFTER_ID.equals(id) || MULTI_CONFIGURE_ID.equals(id);
    }
}
