package com.afterburner.loader.legacy.runtime;

import com.mojang.blaze3d.vertex.VertexConsumer;

public class LegacyVertexMultiConsumer implements VertexConsumer {
    private final VertexConsumer[] delegates;

    private LegacyVertexMultiConsumer(final VertexConsumer[] delegates) {
        this.delegates = delegates;
    }

    public static VertexConsumer create() {
        return new LegacyVertexMultiConsumer(new VertexConsumer[0]);
    }

    public static VertexConsumer create(final VertexConsumer first) {
        return first == null ? create() : first;
    }

    public static VertexConsumer create(final VertexConsumer first, final VertexConsumer second) {
        return new LegacyVertexMultiConsumer(withoutNulls(first, second));
    }

    public static VertexConsumer create(final VertexConsumer... consumers) {
        return new LegacyVertexMultiConsumer(withoutNulls(consumers));
    }

    private static VertexConsumer[] withoutNulls(final VertexConsumer... consumers) {
        if (consumers == null) {
            return new VertexConsumer[0];
        }
        int count = 0;
        for (final VertexConsumer consumer : consumers) {
            if (consumer != null) {
                count++;
            }
        }
        final VertexConsumer[] kept = new VertexConsumer[count];
        int at = 0;
        for (final VertexConsumer consumer : consumers) {
            if (consumer != null) {
                kept[at++] = consumer;
            }
        }
        return kept;
    }

    private VertexConsumer each(final java.util.function.Consumer<VertexConsumer> call) {
        for (final VertexConsumer delegate : this.delegates) {
            call.accept(delegate);
        }
        return this;
    }

    @Override
    public VertexConsumer addVertex(final float x, final float y, final float z) {
        return each(delegate -> delegate.addVertex(x, y, z));
    }

    @Override
    public VertexConsumer setColor(final int red, final int green, final int blue, final int alpha) {
        return each(delegate -> delegate.setColor(red, green, blue, alpha));
    }

    @Override
    public VertexConsumer setColor(final int color) {
        return each(delegate -> delegate.setColor(color));
    }

    @Override
    public VertexConsumer setUv(final float u, final float v) {
        return each(delegate -> delegate.setUv(u, v));
    }

    @Override
    public VertexConsumer setUv1(final int u, final int v) {
        return each(delegate -> delegate.setUv1(u, v));
    }

    @Override
    public VertexConsumer setUv2(final int u, final int v) {
        return each(delegate -> delegate.setUv2(u, v));
    }

    @Override
    public VertexConsumer setUv3(final float u, final float v) {
        return each(delegate -> delegate.setUv3(u, v));
    }

    @Override
    public VertexConsumer setNormal(final float x, final float y, final float z) {
        return each(delegate -> delegate.setNormal(x, y, z));
    }

    @Override
    public VertexConsumer setLineWidth(final float width) {
        return each(delegate -> delegate.setLineWidth(width));
    }

    public static final class Double extends LegacyVertexMultiConsumer {
        public final VertexConsumer first;
        public final VertexConsumer second;

        public Double(final VertexConsumer first, final VertexConsumer second) {
            super(withoutNulls(first, second));
            this.first = first;
            this.second = second;
        }
    }
}
