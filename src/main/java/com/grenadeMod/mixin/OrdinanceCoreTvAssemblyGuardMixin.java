package com.grenadeMod.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents the TV ordinance from launching just because the player completed the
 * physical missile assembly next to an already-powered ordinance core.
 *
 * Warium's OrdinanceCoreBlock calls OrdinanceCorePowerProcedure from neighborChanged
 * whenever the core currently has redstone signal. Placing the TV nose or thruster
 * beside an already-powered core is also a neighbor update, so the TV launch override
 * was treating assembly completion as a fire command. This mixin lets normal redstone
 * / controller neighbor updates still fire the missile, but ignores neighbor updates
 * caused by the TV nose or thruster blocks themselves.
 */
@Mixin(targets = "net.mcreator.crustychunks.block.OrdinanceCoreBlock", remap = false)
public abstract class OrdinanceCoreTvAssemblyGuardMixin {
    private static final ResourceLocation TV_NOSE_ID = new ResourceLocation("wariumtactics", "tv_ordinance_nose_warhead_block");
    private static final ResourceLocation ORDINANCE_THRUSTER_ID = new ResourceLocation("crusty_chunks", "ordinance_thruster");
    private static final ResourceLocation ORDINANCE_FINS_ID = new ResourceLocation("crusty_chunks", "ordinance_fins");

    @Inject(
            method = "m_6861_",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_277086_(Lnet/minecraft/core/BlockPos;)I"),
            cancellable = true
    )
    private void wariumtactics$doNotLaunchTvMissileFromAssemblyUpdate(BlockState coreState,
                                                                       Level level,
                                                                       BlockPos corePos,
                                                                       Block changedBlock,
                                                                       BlockPos changedPos,
                                                                       boolean moving,
                                                                       CallbackInfo ci) {
        if (level == null || level.isClientSide || coreState == null || corePos == null || changedPos == null) return;
        if (!isCompleteTvAssembly(level, coreState, corePos)) return;

        Direction launchDir = getLaunchDirection(coreState);
        BlockPos headPos = corePos.relative(launchDir);
        BlockPos rearPos = corePos.relative(launchDir.getOpposite());

        ResourceLocation changedId = changedBlock == null ? null : ForgeRegistries.BLOCKS.getKey(changedBlock);
        boolean changedAssemblyPart = changedPos.equals(headPos)
                || changedPos.equals(rearPos)
                || TV_NOSE_ID.equals(changedId)
                || ORDINANCE_THRUSTER_ID.equals(changedId);

        if (changedAssemblyPart) {
            // Allow the core's super.neighborChanged work to have already happened,
            // but skip Warium's powered-launch call for this assembly update.
            ci.cancel();
        }
    }

    private static boolean isCompleteTvAssembly(Level level, BlockState coreState, BlockPos corePos) {
        Direction launchDir = getLaunchDirection(coreState);
        BlockState headState = level.getBlockState(corePos.relative(launchDir));
        BlockState rearState = level.getBlockState(corePos.relative(launchDir.getOpposite()));

        ResourceLocation headId = ForgeRegistries.BLOCKS.getKey(headState.getBlock());
        ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(rearState.getBlock());

        return TV_NOSE_ID.equals(headId)
                && (ORDINANCE_THRUSTER_ID.equals(rearId) || ORDINANCE_FINS_ID.equals(rearId))
                && matchesOrientation(coreState, headState);
    }

    private static Direction getLaunchDirection(BlockState coreState) {
        if (coreState != null && coreState.hasProperty(BlockStateProperties.ATTACH_FACE) && coreState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            AttachFace face = coreState.getValue(BlockStateProperties.ATTACH_FACE);
            Direction horiz = coreState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (face == AttachFace.FLOOR) return Direction.UP;
            if (face == AttachFace.CEILING) return Direction.DOWN;
            return horiz;
        }
        return Direction.UP;
    }

    private static boolean matchesOrientation(BlockState core, BlockState head) {
        if (core == null || head == null) return true;
        if (!core.hasProperty(BlockStateProperties.ATTACH_FACE) || !core.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        if (!head.hasProperty(BlockStateProperties.ATTACH_FACE) || !head.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        AttachFace coreFace = core.getValue(BlockStateProperties.ATTACH_FACE);
        if (coreFace != head.getValue(BlockStateProperties.ATTACH_FACE)) return false;
        return coreFace != AttachFace.WALL
                || core.getValue(BlockStateProperties.HORIZONTAL_FACING) == head.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }
}
