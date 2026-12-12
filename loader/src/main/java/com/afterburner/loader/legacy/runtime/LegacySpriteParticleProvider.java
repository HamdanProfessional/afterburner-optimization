package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;

public interface LegacySpriteParticleProvider<T extends ParticleOptions> extends ParticleProvider<T> {
    LegacyTextureSheetParticle createParticle(T type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed,
            double zSpeed);

    @Override
    default Particle createParticle(final T type, final ClientLevel level, final double x, final double y, final double z,
            final double xSpeed, final double ySpeed, final double zSpeed, final RandomSource random) {
        try {
            return createParticle(type, level, x, y, z, xSpeed, ySpeed, zSpeed);
        } catch (final RuntimeException | Error e) {
            return LegacyParticleHooks.createFailed(this, e);
        }
    }
}
