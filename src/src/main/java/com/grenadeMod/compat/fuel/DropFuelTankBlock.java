package com.grenadeMod.compat.fuel;

import com.grenadeMod.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import javax.annotation.Nullable;

/**
 * Drop Fuel Tank block:
 * - Right-click with fluid containers (and buckets via LiquidBlockContainer) to fill/drain
 * - Sneak + right-click to jettison as an item that preserves contents.
 */
public class DropFuelTankBlock extends BaseEntityBlock implements LiquidBlockContainer {

    public DropFuelTankBlock(Properties props) {
        super(props);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DropFuelTankBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) return null;
        return (lvl, pos, st, be) -> {
            if (be instanceof DropFuelTankBlockEntity tankBe) {
                tankBe.serverTick((ServerLevel) lvl);
            }
        };
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
                                 Player player, InteractionHand hand, BlockHitResult hit) {

        if (player.isShiftKeyDown()) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof DropFuelTankBlockEntity tankBe) {
                ItemStack drop = tankBe.toItemStack();
                popResource(level, pos, drop);
                level.removeBlock(pos, false);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        }

        if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // Display current fuel amount like Warium's tanks (e.g., "1500/3000") when right-clicked with non-fluid items.
        if (!level.isClientSide) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof DropFuelTankBlockEntity tankBe) {
                int amt = tankBe.getFluidAmount();
                int cap = DropFuelTankBlockEntity.CAPACITY_MB;
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(amt + "/" + cap), true);
                return InteractionResult.CONSUME;
            }
        }

        return InteractionResult.PASS;
    }

    // --- Bucket support (ForgeBucketItem / BucketItem useOn path) ---

    @Override
    public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof DropFuelTankBlockEntity tankBe)) return false;

        FluidStack cur = tankBe.getFluid();
        if (!cur.isEmpty() && cur.getFluid() != fluid) return false;

        FluidStack toFill = new FluidStack(fluid, 1000);
        return tankBe.fillInternal(toFill, false) == 1000;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluidState) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof DropFuelTankBlockEntity tankBe)) return false;

        Fluid fluid = fluidState.getType();
        FluidStack cur = tankBe.getFluid();
        if (!cur.isEmpty() && cur.getFluid() != fluid) return false;

        FluidStack toFill = new FluidStack(fluid, 1000);
        int filled = tankBe.fillInternal(toFill, true);
        if (filled == 1000) {
            tankBe.setChanged();
            if (level instanceof Level lvl) {
                lvl.sendBlockUpdated(pos, state, state, 3);
            }
            return true;
        }
        return false;
    }
}