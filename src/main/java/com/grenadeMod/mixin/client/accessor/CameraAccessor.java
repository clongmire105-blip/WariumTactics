package com.grenadeMod.mixin.client.accessor;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Camera.class)
public interface CameraAccessor {
    @Accessor("entity") void rs$setEntity(Entity e);
    @Accessor("position") void rs$setPosition(Vec3 p);
    @Accessor("xRot") void rs$setXRot(float xRot);
    @Accessor("yRot") void rs$setYRot(float yRot);
}
