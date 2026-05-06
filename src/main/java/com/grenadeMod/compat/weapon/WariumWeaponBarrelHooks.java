package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Helpers for extending Warium's hardcoded MG/HMG/LMG/Minigun barrel logic.
 *
 * Stock Warium fire procedures only check the first block in front of the weapon for a barrel tag,
 * then use a hardcoded forward offset of 2 blocks for projectile/sound/particle origin.
 *
 * We keep the stock behavior for one barrel, but when BOTH the first and second forward blocks match
 * the relevant barrel tag, we extend the effective muzzle offset from 2 -> 3. This allows layouts like:
 *
 *   gun -> engine -> propeller
 *
 * where the shot exits beyond the propeller instead of spawning inside it.
 */
public final class WariumWeaponBarrelHooks {

    private static final TagKey<Block> MG_BARREL = BlockTags.create(new ResourceLocation("crusty_chunks", "mgbarrel"));
    private static final TagKey<Block> MINIGUN_BARREL = BlockTags.create(new ResourceLocation("crusty_chunks", "minigunbarrel"));

    private WariumWeaponBarrelHooks() {}

    public static int mgBarrelOffsetOrOriginal(int original,
                                               LevelAccessor level,
                                               double x,
                                               double y,
                                               double z,
                                               BlockState state) {
        return extendedOffsetOrOriginal(original, level, x, y, z, state, MG_BARREL);
    }

    public static int minigunBarrelOffsetOrOriginal(int original,
                                                    LevelAccessor level,
                                                    double x,
                                                    double y,
                                                    double z,
                                                    BlockState state) {
        return extendedOffsetOrOriginal(original, level, x, y, z, state, MINIGUN_BARREL);
    }

    private static int extendedOffsetOrOriginal(int original,
                                                LevelAccessor level,
                                                double x,
                                                double y,
                                                double z,
                                                BlockState state,
                                                TagKey<Block> barrelTag) {
        // Only touch Warium's hardcoded "2 blocks forward from the gun" muzzle offsets.
        // Other constants should stay as-is.
        if (original != 2) return original;

        Direction facing = getFacing(state);
        if (facing == null) return original;

        BlockPos base = BlockPos.containing(x, y, z);
        BlockState first = level.getBlockState(base.relative(facing, 1));
        if (!first.is(barrelTag)) {
            return original;
        }

        BlockState second = level.getBlockState(base.relative(facing, 2));
        return second.is(barrelTag) ? 3 : original;
    }

    private static Direction getFacing(BlockState state) {
        // Warium's weapon blocks expose a "facing" direction property.
        // Resolve it generically so we do not need to depend on each concrete block class.
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty dirProp && "facing".equals(property.getName())) {
                return state.getValue(dirProp);
            }
        }
        return null;
    }
}
