package com.afterburner.loader.legacy.runtime;

import java.lang.invoke.MethodHandle;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.util.RandomSource;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;

public final class LegacyParticleHooks {
    private static final Set<Class<?>> BROKEN = ConcurrentHashMap.newKeySet();

    private LegacyParticleHooks() {
    }

    public static Particle createParticle(final ParticleProvider<?> provider, final ParticleOptions type, final ClientLevel level,
            final double x, final double y, final double z, final double xSpeed, final double ySpeed, final double zSpeed,
            final RandomSource random, final MethodHandle old) {
        try {
            return (Particle) old.invoke(provider, type, level, x, y, z, xSpeed, ySpeed, zSpeed);
        } catch (final RuntimeException | Error e) {
            return createFailed(provider, e);
        } catch (final Throwable e) {
            throw new RuntimeException(e);
        }
    }

    public static <T extends ParticleOptions> void registerSprite(final RegisterParticleProvidersEvent event, final ParticleType<T> type,
            final LegacySpriteParticleProvider<T> provider) {
        event.registerSpriteSet(type, spriteSet -> new ParticleProvider<T>() {
            @Override
            public Particle createParticle(final T particleType, final ClientLevel level, final double x, final double y, final double z,
                    final double xSpeed, final double ySpeed, final double zSpeed, final RandomSource random) {
                final Particle particle = provider.createParticle(particleType, level, x, y, z, xSpeed, ySpeed, zSpeed, random);
                if (particle instanceof LegacyTextureSheetParticle legacy) {
                    legacy.pickSprite(spriteSet);
                }
                return particle;
            }
        });
    }

    public static void setColor(final Particle particle, final float red, final float green, final float blue) {
        if (particle instanceof SingleQuadParticle quad) {
            quad.setColor(red, green, blue);
        }
    }

    public static TextureAtlasSprite firstSprite(final SpriteSet sprites) {
        return sprites.get(0, 0);
    }

    public static LegacyParticleRenderType renderType(final Particle particle) {
        if (particle instanceof LegacyTextureSheetParticle legacy) {
            try {
                final LegacyParticleRenderType type = legacy.getRenderType();
                return type == null ? LegacyParticleRenderType.PARTICLE_SHEET_TRANSLUCENT : type;
            } catch (final RuntimeException | Error e) {
                return renderTypeFailed(legacy, e);
            }
        }
        return LegacyParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static ParticleRenderType group(final Particle particle) {
        if (particle instanceof LegacyTextureSheetParticle legacy) {
            return legacy.getGroup();
        }
        return ParticleRenderType.NO_RENDER;
    }

    public static void render(final Particle particle, final VertexConsumer consumer, final Camera camera, final float partialTick) {
    }

    public static void renderRotatedQuad(final SingleQuadParticle particle, final VertexConsumer consumer, final Quaternionf rotation,
            final float x, final float y, final float z, final float scale) {
    }

    static Particle createFailed(final Object provider, final Throwable error) {
        final Throwable gap = gap(error);
        if (gap == null) {
            rethrow(error);
        }
        if (BROKEN.add(provider.getClass())) {
            LegacyEvents.LOGGER.warn("1.21 particle provider {} uses something 26.3 lacks ({}); it creates no particle",
                    provider.getClass().getName(), LegacyNotices.reason(gap));
        }
        return null;
    }

    static LegacyParticleRenderType renderTypeFailed(final Object particle, final Throwable error) {
        final Throwable gap = gap(error);
        if (gap == null) {
            rethrow(error);
        }
        if (BROKEN.add(particle.getClass())) {
            LegacyEvents.LOGGER.warn("1.21 particle {} asks for a render type 26.3 cannot read ({}); it is drawn translucent",
                    particle.getClass().getName(), LegacyNotices.reason(gap));
        }
        return LegacyParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    private static Throwable gap(final Throwable error) {
        if (error instanceof LinkageError linkage) {
            return LegacyListenerGuard.gap(linkage) ? linkage : null;
        }
        if (error instanceof RuntimeException runtime) {
            final LinkageError wrapped = LegacyListenerGuard.wrappedGap(runtime);
            return wrapped != null ? wrapped : LegacyHooks.leftOutEntry(runtime) ? runtime : null;
        }
        return null;
    }

    private static void rethrow(final Throwable error) {
        if (error instanceof RuntimeException runtime) {
            throw runtime;
        }
        if (error instanceof Error fatal) {
            throw fatal;
        }
        throw new RuntimeException(error);
    }
}
