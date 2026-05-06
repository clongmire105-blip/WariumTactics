package com.grenadeMod.client.particle;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

@OnlyIn(Dist.CLIENT)
public class HydraWpSmokeScreenParticle extends TextureSheetParticle {
    public static final int FIXED_LIFETIME_TICKS = 200;
    private final SpriteSet spriteSet;

    protected HydraWpSmokeScreenParticle(ClientLevel level, double x, double y, double z,
                                         double vx, double vy, double vz, SpriteSet spriteSet, float sizeMultiplier) {
        super(level, x, y, z);
        this.spriteSet = spriteSet;
        this.setSize(3.0F * sizeMultiplier, 45.0F * sizeMultiplier);
        this.quadSize *= 25.0F * sizeMultiplier;
        this.lifetime = FIXED_LIFETIME_TICKS;
        this.friction = 0.05F;
        this.hasPhysics = true;
        this.xd = vx * 0.5D;
        this.yd = vy * 0.5D;
        this.zd = vz * 0.5D;
        this.setSpriteFromAge(spriteSet);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        super.tick();
        this.setSpriteFromAge(this.spriteSet);
    }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet spriteSet;

        public Provider(SpriteSet spriteSet) {
            this.spriteSet = spriteSet;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new HydraWpSmokeScreenParticle(level, x, y, z, vx, vy, vz, this.spriteSet, 1.0F);
        }
    }

    public static class SmallProvider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet spriteSet;

        public SmallProvider(SpriteSet spriteSet) {
            this.spriteSet = spriteSet;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new HydraWpSmokeScreenParticle(level, x, y, z, vx, vy, vz, this.spriteSet, 0.5F);
        }
    }
}
