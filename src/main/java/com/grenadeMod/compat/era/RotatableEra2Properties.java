package com.grenadeMod.compat.era;

import net.minecraft.world.level.block.state.properties.EnumProperty;

public final class RotatableEra2Properties {
    /**
     * Extra blockstate property injected into crusty_chunks:era_2.
     */
    public static final EnumProperty<ERA2FaceRotation> FACE_ROTATION =
            EnumProperty.create("face_rotation", ERA2FaceRotation.class);

    private RotatableEra2Properties() {
    }
}
