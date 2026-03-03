package com.grenadeMod.mixin;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.compat.fuel.DropTankLinkSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Extends Warium's fuel hose linking logic to support:
 *   crusty_chunks:fuel_tank_input  <->  wariumtactics:drop_fuel_tank
 *
 * We intentionally do this as an early-cancel path so original Warium behavior is preserved.
 */
@Mixin(targets = "net.mcreator.crustychunks.procedures.HoseConnectionProcedure", remap = false)
public class FuelHoseDropTankLinkMixin {

    private static final String WT_SELECTED_INPUT = "WT_SelectedFuelInput";

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private static void wariumtactics$extendFuelHose(LevelAccessor world, double x, double y, double z,
                                                    Entity entity, ItemStack itemstack, CallbackInfo ci) {
        if (entity == null || itemstack == null) return;

        // Only run for the Warium fuel hose.
        ResourceLocation hoseId = ForgeRegistries.ITEMS.getKey(itemstack.getItem());
        if (hoseId == null || !hoseId.toString().equals("crusty_chunks:fuel_hose")) {
            return;
        }

        BlockPos pos = BlockPos.containing(x, y, z);
        BlockState clicked = world.getBlockState(pos);

        // Identify target blocks by registry ID (no hard compile dependency on Warium classes).
        ResourceLocation clickedBlockId = ForgeRegistries.BLOCKS.getKey(clicked.getBlock());
        boolean isFuelInput = clickedBlockId != null && clickedBlockId.toString().equals("crusty_chunks:fuel_tank_input");
        boolean isDropTank = clickedBlockId != null && clickedBlockId.toString().equals("wariumtactics:drop_fuel_tank");

        var tag = itemstack.getOrCreateTag();

        // If this hose isn't in our special selection mode, we only capture selection when clicking the Fuel Tank Input.
        if (!tag.getBoolean(WT_SELECTED_INPUT)) {
            if (!isFuelInput) return; // allow Warium to handle everything else

            // Mark selection position in the same keys Warium uses.
            tag.putDouble("SelectedX", x);
            tag.putDouble("SelectedY", y);
            tag.putDouble("SelectedZ", z);
            tag.putBoolean(WT_SELECTED_INPUT, true);

            if (entity instanceof Player p && !p.level().isClientSide) {
                p.displayClientMessage(Component.literal("Position 1 Selected!"), true);
            }

            if (world instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.END_ROD, x + 0.5, y + 0.5, z + 0.5, 12, 0.25, 0.25, 0.25, 0);
            }

            playClick(world, x, y, z);
            ci.cancel();
            return;
        }

        // We ARE in selection mode: only complete the link if we now clicked a Drop Fuel Tank.
        if (!isDropTank) {
            return;
        }

        double sx = tag.getDouble("SelectedX");
        double sy = tag.getDouble("SelectedY");
        double sz = tag.getDouble("SelectedZ");

        // Match Warium's "25 blocks" range check to avoid weird long-range links.
        if (Math.abs(sx - x) > 25 || Math.abs(sy - y) > 25 || Math.abs(sz - z) > 25) {
            if (entity instanceof Player p && !p.level().isClientSide) {
                p.displayClientMessage(Component.literal("Selected fuel input is too far away."), true);
            }
            playClick(world, x, y, z);
            clearSelection(tag);
            ci.cancel();
            return;
        }

        // Store linkage on the DROP TANK block entity, following Warium convention:
        //   ConnectionX = tankX - inputX  => inputX = tankX - ConnectionX
        BlockEntity be = world.getBlockEntity(pos);
        if (be != null) {
            be.getPersistentData().putDouble("ConnectionX", x - sx);
            be.getPersistentData().putDouble("ConnectionY", y - sy);
            be.getPersistentData().putDouble("ConnectionZ", z - sz);
            // Marker so we can detect this is a fuel-input link (optional).
            be.getPersistentData().putString("WT_ConnectionKind", "fuel_input");
        }

        // Also register in SavedData for fast HUD aggregation.
        if (world instanceof ServerLevel sl) {
            BlockPos inputPos = BlockPos.containing(sx, sy, sz);
            DropTankLinkSavedData dt = DropTankLinkSavedData.get(sl);
            dt.link(inputPos, pos);
            dt.pruneInvalid(sl);
        }

        if (world instanceof Level lvl) {
            if (!lvl.isClientSide) {
                lvl.sendBlockUpdated(pos, clicked, clicked, 3);
            }
        }

        if (entity instanceof Player p && !p.level().isClientSide) {
            p.displayClientMessage(Component.literal("Link Successful!"), true);
        }

        if (world instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.END_ROD, x + 0.5, y + 0.5, z + 0.5, 25, 0.25, 0.25, 0.25, 0);
        }
        playClick(world, x, y, z);

        // Consume 1 durability like Warium does.
        if (entity instanceof net.minecraft.world.entity.LivingEntity le) {
            itemstack.hurtAndBreak(1, le, e -> {});
        }

        clearSelection(tag);
        ci.cancel();
    }

    private static void clearSelection(net.minecraft.nbt.CompoundTag tag) {
        tag.putDouble("SelectedX", 0);
        tag.putDouble("SelectedY", 0);
        tag.putDouble("SelectedZ", 0);
        tag.putBoolean(WT_SELECTED_INPUT, false);
    }

    private static void playClick(LevelAccessor world, double x, double y, double z) {
        if (!(world instanceof Level level)) return;
        SoundEvent click = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("minecraft", "block.lever.click"));
        if (click == null) return;
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!level.isClientSide) {
            level.playSound(null, pos, click, SoundSource.NEUTRAL, 1.0F, 1.0F);
        } else {
            level.playLocalSound(x, y, z, click, SoundSource.NEUTRAL, 1.0F, 1.0F, false);
        }
    }
}
