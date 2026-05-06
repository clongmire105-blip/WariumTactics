package com.grenadeMod.compat.era;

import net.minecraft.util.StringRepresentable;

/**
 * Rotation of Warium's two-tile ERA around the face it is attached to.
 *
 * BOTTOM is Warium's original placement/model orientation.
 * TOP is the old "top-mounted" variant, but without adding a separate block.
 */
public enum ERA2FaceRotation implements StringRepresentable {
    BOTTOM("bottom"),
    RIGHT("right"),
    TOP("top"),
    LEFT("left");

    private final String serializedName;

    ERA2FaceRotation(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public ERA2FaceRotation next() {
        return switch (this) {
            case BOTTOM -> RIGHT;
            case RIGHT -> TOP;
            case TOP -> LEFT;
            case LEFT -> BOTTOM;
        };
    }
}
