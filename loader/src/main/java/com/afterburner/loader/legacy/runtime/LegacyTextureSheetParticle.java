package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.resources.Identifier;

public abstract class LegacyTextureSheetParticle extends SingleQuadParticle {
    private static volatile boolean placeholderFailureLogged;

    protected LegacyTextureSheetParticle(final ClientLevel level, final double x, final double y, final double z) {
        super(level, x, y, z, placeholder());
    }

    protected LegacyTextureSheetParticle(final ClientLevel level, final double x, final double y, final double z, final double xSpeed,
            final double ySpeed, final double zSpeed) {
        super(level, x, y, z, xSpeed, ySpeed, zSpeed, placeholder());
    }

    public void pickSprite(final SpriteSet sprites) {
        this.setSprite(sprites.get(this.random));
    }

    public LegacyParticleRenderType getRenderType() {
        return LegacyParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public ParticleRenderType getGroup() {
        return legacy$renderType() == LegacyParticleRenderType.NO_RENDER ? ParticleRenderType.NO_RENDER
                : ParticleRenderType.SINGLE_QUADS;
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        final LegacyParticleRenderType type = legacy$renderType();
        final boolean translucent = type != LegacyParticleRenderType.TERRAIN_SHEET
                && type != LegacyParticleRenderType.PARTICLE_SHEET_OPAQUE;
        final TextureAtlasSprite texture = this.sprite;
        if (texture != null) {
            final Identifier atlas = texture.atlasLocation();
            if (TextureAtlas.LOCATION_BLOCKS.equals(atlas)) {
                return translucent ? SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN : SingleQuadParticle.Layer.OPAQUE_TERRAIN;
            }
            if (TextureAtlas.LOCATION_ITEMS.equals(atlas)) {
                return translucent ? SingleQuadParticle.Layer.TRANSLUCENT_ITEMS : SingleQuadParticle.Layer.OPAQUE_ITEMS;
            }
        }
        return translucent ? SingleQuadParticle.Layer.TRANSLUCENT : SingleQuadParticle.Layer.OPAQUE;
    }

    private LegacyParticleRenderType legacy$renderType() {
        try {
            final LegacyParticleRenderType type = getRenderType();
            return type == null ? LegacyParticleRenderType.PARTICLE_SHEET_TRANSLUCENT : type;
        } catch (final RuntimeException | Error e) {
            return LegacyParticleHooks.renderTypeFailed(this, e);
        }
    }

    @Override
    protected float getU0() {
        return this.sprite == null ? 0.0F : super.getU0();
    }

    @Override
    protected float getU1() {
        return this.sprite == null ? 0.0F : super.getU1();
    }

    @Override
    protected float getV0() {
        return this.sprite == null ? 0.0F : super.getV0();
    }

    @Override
    protected float getV1() {
        return this.sprite == null ? 0.0F : super.getV1();
    }

    private static TextureAtlasSprite placeholder() {
        try {
            final Minecraft minecraft = Minecraft.getInstance();
            final AtlasManager atlases = minecraft == null ? null : minecraft.getAtlasManager();
            final TextureAtlas atlas = atlases == null ? null : atlases.getAtlasOrThrow(TextureAtlas.LOCATION_PARTICLES);
            final TextureAtlasSprite missing = atlas == null ? null : atlas.missingSprite();
            return missing;
        } catch (final RuntimeException e) {
            if (!placeholderFailureLogged) {
                placeholderFailureLogged = true;
                LegacyEvents.LOGGER.warn("the particle atlas is not ready for a 1.21 particle ({}); it keeps a placeholder until it picks a sprite",
                        e.toString());
            }
            return null;
        }
    }
}
