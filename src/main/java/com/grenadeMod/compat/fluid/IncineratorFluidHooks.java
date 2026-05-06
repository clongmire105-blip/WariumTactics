package com.grenadeMod.compat.fluid;

import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.material.Fluid;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared incinerator fluid-gating hooks.
 *
 * The tag name requested by the feature is "ByeByeFluid", but Forge tag resource locations must be lowercase.
 * This implementation therefore uses the fluid tag id: {@code wariumtactics:byebyefluid}.
 */
public final class IncineratorFluidHooks {
    public static final ResourceLocation BYE_BYE_FLUID_TAG_ID = new ResourceLocation("wariumtactics", "byebyefluid");
    public static final TagKey<Fluid> BYE_BYE_FLUID_TAG = TagKey.create(Registries.FLUID, BYE_BYE_FLUID_TAG_ID);

    private static final ResourceLocation ITEM_INCINERATOR_SOUND_ID = new ResourceLocation("item.firecharge.use");
    private static final ResourceLocation FLUID_INCINERATOR_SOUND_ID = new ResourceLocation("block.lava.pop");

    private IncineratorFluidHooks() {}

    public static boolean isIncineratable(FluidStack stack) {
        return stack != null && !stack.isEmpty() && stack.getFluid().builtInRegistryHolder().is(BYE_BYE_FLUID_TAG);
    }

    /**
     * Returns a capability view that rejects fills for fluids not in {@code wariumtactics:byebyefluid}.
     * Drains are intentionally left unfiltered so invalid legacy fluids can still be extracted by pipes.
     */
    public static IFluidHandler createRestrictedFillView(IFluidHandler delegate) {
        return new IFluidHandler() {
            @Override
            public int getTanks() {
                return delegate.getTanks();
            }

            @Override
            public FluidStack getFluidInTank(int tank) {
                return delegate.getFluidInTank(tank);
            }

            @Override
            public int getTankCapacity(int tank) {
                return delegate.getTankCapacity(tank);
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return isIncineratable(stack) && delegate.isFluidValid(tank, stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                if (!isIncineratable(resource)) {
                    return 0;
                }
                return delegate.fill(resource, action);
            }

            @Override
            public FluidStack drain(FluidStack resource, FluidAction action) {
                return delegate.drain(resource, action);
            }

            @Override
            public FluidStack drain(int maxDrain, FluidAction action) {
                return delegate.drain(maxDrain, action);
            }
        };
    }

    public static int getItemAmount(LevelAccessor world, BlockPos pos, int slot) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be == null) {
            return 0;
        }

        AtomicInteger amount = new AtomicInteger(0);
        be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).ifPresent(handler -> {
            if (slot >= 0 && slot < handler.getSlots()) {
                amount.set(handler.getStackInSlot(slot).getCount());
            }
        });
        return amount.get();
    }

    public static void clearItemSlot(LevelAccessor world, BlockPos pos, int slot) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be == null) {
            return;
        }

        be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).ifPresent(handler -> {
            if (handler instanceof net.minecraftforge.items.IItemHandlerModifiable modifiable && slot >= 0 && slot < modifiable.getSlots()) {
                modifiable.setStackInSlot(slot, ItemStack.EMPTY);
            }
        });
    }

    public static FluidStack getFluid(LevelAccessor world, BlockPos pos, int tank) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be == null) {
            return FluidStack.EMPTY;
        }

        AtomicReference<FluidStack> fluid = new AtomicReference<>(FluidStack.EMPTY);
        be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(handler -> {
            if (tank >= 0 && tank < handler.getTanks()) {
                fluid.set(handler.getFluidInTank(tank).copy());
            }
        });
        return fluid.get();
    }

    public static void drainFluid(LevelAccessor world, BlockPos pos, int amount) {
        BlockEntity be = world.getBlockEntity(pos);
        if (be == null) {
            return;
        }

        be.getCapability(ForgeCapabilities.FLUID_HANDLER, null).ifPresent(handler ->
                handler.drain(amount, FluidAction.EXECUTE)
        );
    }

    public static void playItemIncinerationEffects(LevelAccessor world, BlockPos pos) {
        playSound(world, pos, ITEM_INCINERATOR_SOUND_ID);
        spawnIncineratorParticles(world, pos);
    }

    public static void playFluidIncinerationEffects(LevelAccessor world, BlockPos pos) {
        playSound(world, pos, FLUID_INCINERATOR_SOUND_ID);
        spawnIncineratorParticles(world, pos);
    }

    private static void playSound(LevelAccessor world, BlockPos pos, ResourceLocation soundId) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(soundId);
        if (sound == null) {
            return;
        }

        if (world instanceof Level level) {
            if (!level.isClientSide()) {
                level.playSound(null, pos, sound, SoundSource.NEUTRAL, 1.0F, 1.0F);
            } else {
                level.playLocalSound(pos.getX(), pos.getY(), pos.getZ(), sound, SoundSource.NEUTRAL, 1.0F, 1.0F, false);
            }
        }
    }

    private static void spawnIncineratorParticles(LevelAccessor world, BlockPos pos) {
        if (world instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            serverLevel.sendParticles(CrustyChunksModParticleTypes.SMOKE.get(),
                    pos.getX() + 0.5D, pos.getY() + 1.5D, pos.getZ() + 0.5D,
                    2, 0.0D, 0.0D, 0.0D, 0.1D);
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    pos.getX() + 0.5D, pos.getY() + 1.5D, pos.getZ() + 0.5D,
                    5, 0.0D, 0.0D, 0.0D, 0.1D);
        }
    }
}
