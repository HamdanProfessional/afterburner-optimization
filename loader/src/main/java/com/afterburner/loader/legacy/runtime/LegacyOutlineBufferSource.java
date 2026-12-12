package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.rendertype.RenderType;

public class LegacyOutlineBufferSource implements LegacyMultiBufferSource {
    protected final LegacyMultiBufferSource delegate;

    public LegacyOutlineBufferSource(final LegacyMultiBufferSource.BufferSource bufferSource) {
        this.delegate = bufferSource;
    }

    @Override
    public VertexConsumer getBuffer(final RenderType type) {
        return LegacyNullVertexConsumer.INSTANCE;
    }

    public void setColor(final int red, final int green, final int blue, final int alpha) {
    }

    public void endOutlineBatch() {
    }

    public static final class EntityOutlineGenerator implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int color;

        public EntityOutlineGenerator(final VertexConsumer delegate, final int color) {
            this.delegate = delegate;
            this.color = color;
        }

        public VertexConsumer delegate() {
            return delegate;
        }

        public int color() {
            return color;
        }

        @Override
        public VertexConsumer addVertex(final float x, final float y, final float z) {
            delegate.addVertex(x, y, z).setColor(color);
            return this;
        }

        @Override
        public VertexConsumer setColor(final int red, final int green, final int blue, final int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setColor(final int color) {
            return this;
        }

        @Override
        public VertexConsumer setUv(final float u, final float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(final int u, final int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(final int u, final int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv3(final float u, final float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(final float x, final float y, final float z) {
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(final float width) {
            return this;
        }
    }
}
