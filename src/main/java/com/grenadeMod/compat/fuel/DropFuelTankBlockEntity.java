package com.grenadeMod.compat.fuel;

import com.grenadeMod.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Drop Fuel Tank block entity:
 * - Stores 3000mB
 * - Exposes FLUID_HANDLER so hoses/containers can interact
 * - If linked (via HoseConnectionProcedure mixin), trickles fuel into crusty_chunks:fuel_tank_input
 *   while fuel types match (or target empty).
 *
 * Link fields stored on this BE (mirrors Warium convention):
 *   ConnectionX/Y/Z = tankPos - inputPos  (as doubles)
 *   inputPos = tankPos - Connection
 */
public class DropFuelTankBlockEntity extends BlockEntity {

    public static final int CAPACITY_MB = 3000;
    private static final int TRANSFER_PER_TICK = 20; // mB/tick
    private static final int TRANSFER_INTERVAL_TICKS = 5; // run transfer 1/5 ticks (staggered)

    private static final ResourceLocation INPUT_BLOCK_ID = new ResourceLocation("crusty_chunks", "fuel_tank_input");
    private static net.minecraft.world.level.block.Block INPUT_BLOCK;

    // NBT keys
    private static final String NBT_TANK = "fluidTank";
    private static final String NBT_CONN_X = "ConnectionX";
    private static final String NBT_CONN_Y = "ConnectionY";
    private static final String NBT_CONN_Z = "ConnectionZ";

    private final FluidTank tank = new FluidTank(CAPACITY_MB, stack -> !stack.isEmpty());

    private LazyOptional<IFluidHandler> tankCap = LazyOptional.empty();

    public DropFuelTankBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.DROP_FUEL_TANK_BE.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        this.tankCap = LazyOptional.of(() -> tank);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        this.tankCap.invalidate();
        this.tankCap = LazyOptional.empty();
    }

    @Override
    public <T> LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable net.minecraft.core.Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return tankCap.cast();
        }
        return super.getCapability(cap, side);
    }

    public FluidTank getTank() {
        return tank;
    }

    public FluidStack getFluid() {
        return tank.getFluid();
    }

    

    public int getFluidAmount() {
        return tank.getFluidAmount();
    }
public int fillInternal(FluidStack stack, boolean execute) {
        return tank.fill(stack, execute ? IFluidHandler.FluidAction.EXECUTE : IFluidHandler.FluidAction.SIMULATE);
    }


    private static net.minecraft.world.level.block.Block getInputBlock() {
        // Lazy resolve to avoid classloading order issues
        if (INPUT_BLOCK == null) {
            INPUT_BLOCK = ForgeRegistries.BLOCKS.getValue(INPUT_BLOCK_ID);
        }
        return INPUT_BLOCK;
    }

    public ItemStack toItemStack() {
        ItemStack stack = new ItemStack(ModBlocks.DROP_FUEL_TANK_ITEM.get());
        CompoundTag beTag = stack.getOrCreateTagElement("BlockEntityTag");
        beTag.put(NBT_TANK, tank.writeToNBT(new CompoundTag()));
        // Preserve linkage too
        CompoundTag pd = getPersistentData();
        if (pd.contains(NBT_CONN_X)) beTag.putDouble(NBT_CONN_X, pd.getDouble(NBT_CONN_X));
        if (pd.contains(NBT_CONN_Y)) beTag.putDouble(NBT_CONN_Y, pd.getDouble(NBT_CONN_Y));
        if (pd.contains(NBT_CONN_Z)) beTag.putDouble(NBT_CONN_Z, pd.getDouble(NBT_CONN_Z));
        return stack;
    }

    /** Called by block ticker on the server. */
    public void serverTick(ServerLevel level) {
        if (level == null) return;
        if (tank.isEmpty()) return;

        // Stagger + throttle work to reduce per-tick capability lookups and networking.
        // This dramatically reduces server cost when many tanks exist.
        if (((level.getGameTime() + (worldPosition.asLong() & 0xF)) % TRANSFER_INTERVAL_TICKS) != 0) return;

        // Compute linked input position, if present.
        CompoundTag pd = getPersistentData();
        if (!pd.contains(NBT_CONN_X) || !pd.contains(NBT_CONN_Y) || !pd.contains(NBT_CONN_Z)) return;

        int dx = (int) Math.round(pd.getDouble(NBT_CONN_X));
        int dy = (int) Math.round(pd.getDouble(NBT_CONN_Y));
        int dz = (int) Math.round(pd.getDouble(NBT_CONN_Z));

        BlockPos inputPos = worldPosition.offset(-dx, -dy, -dz);

        // Must be the intended target block (avoid registry lookups each tick).
        var bs = level.getBlockState(inputPos);
        var inputBlock = getInputBlock();
        if (inputBlock == null || bs.getBlock() != inputBlock) return;

        BlockEntity inputBe = level.getBlockEntity(inputPos);
        if (inputBe == null) return;

        inputBe.getCapability(ForgeCapabilities.FLUID_HANDLER).ifPresent(handler -> {
            FluidStack our = tank.getFluid();
            if (our.isEmpty()) return;

            // Check target contents
            FluidStack target = handler.getTanks() > 0 ? handler.getFluidInTank(0) : FluidStack.EMPTY;

            // Only transfer if target empty or same fluid
            if (!target.isEmpty() && !target.isFluidEqual(our)) return;

            int toMove = Math.min(TRANSFER_PER_TICK * TRANSFER_INTERVAL_TICKS, our.getAmount());
            FluidStack offer = new FluidStack(our, toMove);

            int accepted = handler.fill(offer, IFluidHandler.FluidAction.SIMULATE);
            if (accepted <= 0) return;

            accepted = handler.fill(new FluidStack(our, accepted), IFluidHandler.FluidAction.EXECUTE);
            if (accepted <= 0) return;

            tank.drain(accepted, IFluidHandler.FluidAction.EXECUTE);

            setChanged();
            inputBe.setChanged();

            // No per-tick block updates: HUD reads are server-authoritative and clients don't need BE sync every tick.
        });
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(NBT_TANK, tank.writeToNBT(new CompoundTag()));
        // persistentData is already saved by BlockEntity base, but keep linkage here too for safety
        CompoundTag pd = getPersistentData();
        if (pd.contains(NBT_CONN_X)) tag.putDouble(NBT_CONN_X, pd.getDouble(NBT_CONN_X));
        if (pd.contains(NBT_CONN_Y)) tag.putDouble(NBT_CONN_Y, pd.getDouble(NBT_CONN_Y));
        if (pd.contains(NBT_CONN_Z)) tag.putDouble(NBT_CONN_Z, pd.getDouble(NBT_CONN_Z));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains(NBT_TANK, CompoundTag.TAG_COMPOUND)) {
            tank.readFromNBT(tag.getCompound(NBT_TANK));
        }
        // restore linkage into persistentData as well
        if (tag.contains(NBT_CONN_X)) getPersistentData().putDouble(NBT_CONN_X, tag.getDouble(NBT_CONN_X));
        if (tag.contains(NBT_CONN_Y)) getPersistentData().putDouble(NBT_CONN_Y, tag.getDouble(NBT_CONN_Y));
        if (tag.contains(NBT_CONN_Z)) getPersistentData().putDouble(NBT_CONN_Z, tag.getDouble(NBT_CONN_Z));
    }
}
