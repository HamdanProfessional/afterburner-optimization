package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.BufferBuilder;

import net.minecraft.client.renderer.texture.TextureManager;

public interface LegacyParticleRenderType {
    LegacyParticleRenderType TERRAIN_SHEET = new Simple("TERRAIN_SHEET");
    LegacyParticleRenderType PARTICLE_SHEET_OPAQUE = new Simple("PARTICLE_SHEET_OPAQUE");
    LegacyParticleRenderType PARTICLE_SHEET_TRANSLUCENT = new Simple("PARTICLE_SHEET_TRANSLUCENT");
    LegacyParticleRenderType PARTICLE_SHEET_LIT = new Simple("PARTICLE_SHEET_LIT");
    LegacyParticleRenderType CUSTOM = new Simple("CUSTOM");
    LegacyParticleRenderType NO_RENDER = new Simple("NO_RENDER");

    default BufferBuilder begin(final Object tesselator, final TextureManager textureManager) {
        return null;
    }

    final class Simple implements LegacyParticleRenderType {
        private final String name;

        private Simple(final String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return this.name;
        }
    }
}
