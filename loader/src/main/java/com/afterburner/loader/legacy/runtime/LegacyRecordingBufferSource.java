package com.afterburner.loader.legacy.runtime;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;

public final class LegacyRecordingBufferSource implements LegacyMultiBufferSource {
    private static final int ADD_VERTEX = 0;
    private static final int SET_COLOR_RGBA = 1;
    private static final int SET_COLOR_PACKED = 2;
    private static final int SET_UV = 3;
    private static final int SET_UV1 = 4;
    private static final int SET_UV2 = 5;
    private static final int SET_UV3 = 6;
    private static final int SET_NORMAL = 7;
    private static final int SET_LINE_WIDTH = 8;

    private final Map<RenderType, Recorder> recorders = new LinkedHashMap<>();
    private final List<QueuedItem> items = new ArrayList<>();
    private final SubmitNodeCollector target;

    public LegacyRecordingBufferSource() {
        this(null);
    }

    public LegacyRecordingBufferSource(final SubmitNodeCollector target) {
        this.target = target;
    }

    public SubmitNodeCollector target() {
        return this.target;
    }

    private record QueuedItem(ItemStackRenderState state, PoseStack.Pose pose, int light, int overlay) {
    }

    public void submitItem(final ItemStackRenderState state, final PoseStack.Pose pose, final int light, final int overlay) {
        this.items.add(new QueuedItem(state, pose.copy(), light, overlay));
    }

    @Override
    public VertexConsumer getBuffer(final RenderType type) {
        return this.recorders.computeIfAbsent(type, unused -> new Recorder());
    }

    public void submitTo(final SubmitNodeCollector collector) {
        for (final Map.Entry<RenderType, Recorder> entry : this.recorders.entrySet()) {
            final RenderType type = entry.getKey();
            final Recorder recorder = entry.getValue();
            if (type == null || recorder.isEmpty()) {
                continue;
            }
            collector.submitCustomGeometry(new PoseStack(), type, (pose, consumer) -> recorder.replay(consumer));
        }
        for (final QueuedItem item : this.items) {
            final PoseStack pose = new PoseStack();
            pose.last().set(item.pose());
            item.state().submit(pose, collector, item.light(), item.overlay(), 0);
        }
    }

    private static final class Recorder implements VertexConsumer {
        private int[] data = new int[64];
        private int size;

        boolean isEmpty() {
            return this.size == 0;
        }

        private void start(final int op, final int values) {
            if (this.size + 1 + values > this.data.length) {
                this.data = Arrays.copyOf(this.data, Math.max(this.data.length * 2, this.size + 1 + values));
            }
            this.data[this.size++] = op;
        }

        private void put(final int value) {
            this.data[this.size++] = value;
        }

        private void putFloat(final float value) {
            this.data[this.size++] = Float.floatToRawIntBits(value);
        }

        private float getFloat(final int at) {
            return Float.intBitsToFloat(this.data[at]);
        }

        @Override
        public VertexConsumer addVertex(final float x, final float y, final float z) {
            this.start(ADD_VERTEX, 3);
            this.putFloat(x);
            this.putFloat(y);
            this.putFloat(z);
            return this;
        }

        @Override
        public VertexConsumer setColor(final int red, final int green, final int blue, final int alpha) {
            this.start(SET_COLOR_RGBA, 4);
            this.put(red);
            this.put(green);
            this.put(blue);
            this.put(alpha);
            return this;
        }

        @Override
        public VertexConsumer setColor(final int color) {
            this.start(SET_COLOR_PACKED, 1);
            this.put(color);
            return this;
        }

        @Override
        public VertexConsumer setUv(final float u, final float v) {
            this.start(SET_UV, 2);
            this.putFloat(u);
            this.putFloat(v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(final int u, final int v) {
            this.start(SET_UV1, 2);
            this.put(u);
            this.put(v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(final int u, final int v) {
            this.start(SET_UV2, 2);
            this.put(u);
            this.put(v);
            return this;
        }

        @Override
        public VertexConsumer setUv3(final float u, final float v) {
            this.start(SET_UV3, 2);
            this.putFloat(u);
            this.putFloat(v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(final float x, final float y, final float z) {
            this.start(SET_NORMAL, 3);
            this.putFloat(x);
            this.putFloat(y);
            this.putFloat(z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(final float width) {
            this.start(SET_LINE_WIDTH, 1);
            this.putFloat(width);
            return this;
        }

        void replay(final VertexConsumer consumer) {
            int at = 0;
            while (at < this.size) {
                final int op = this.data[at++];
                switch (op) {
                    case ADD_VERTEX -> {
                        final float x = this.getFloat(at);
                        final float y = this.getFloat(at + 1);
                        final float z = this.getFloat(at + 2);
                        at += 3;
                        consumer.addVertex(x, y, z);
                    }
                    case SET_COLOR_RGBA -> {
                        final int red = this.data[at];
                        final int green = this.data[at + 1];
                        final int blue = this.data[at + 2];
                        final int alpha = this.data[at + 3];
                        at += 4;
                        consumer.setColor(red, green, blue, alpha);
                    }
                    case SET_COLOR_PACKED -> {
                        final int color = this.data[at++];
                        consumer.setColor(color);
                    }
                    case SET_UV -> {
                        final float u = this.getFloat(at);
                        final float v = this.getFloat(at + 1);
                        at += 2;
                        consumer.setUv(u, v);
                    }
                    case SET_UV1 -> {
                        final int u = this.data[at];
                        final int v = this.data[at + 1];
                        at += 2;
                        consumer.setUv1(u, v);
                    }
                    case SET_UV2 -> {
                        final int u = this.data[at];
                        final int v = this.data[at + 1];
                        at += 2;
                        consumer.setUv2(u, v);
                    }
                    case SET_UV3 -> {
                        final float u = this.getFloat(at);
                        final float v = this.getFloat(at + 1);
                        at += 2;
                        consumer.setUv3(u, v);
                    }
                    case SET_NORMAL -> {
                        final float x = this.getFloat(at);
                        final float y = this.getFloat(at + 1);
                        final float z = this.getFloat(at + 2);
                        at += 3;
                        consumer.setNormal(x, y, z);
                    }
                    case SET_LINE_WIDTH -> consumer.setLineWidth(this.getFloat(at++));
                    default -> throw new IllegalStateException("unknown legacy vertex op " + op);
                }
            }
        }
    }
}
