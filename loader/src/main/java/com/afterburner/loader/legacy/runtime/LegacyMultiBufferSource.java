package com.afterburner.loader.legacy.runtime;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.rendertype.RenderType;

public interface LegacyMultiBufferSource {
    static BufferSource immediate(final ByteBufferBuilder buffer) {
        return new BufferSource(buffer, new LinkedHashMap<>());
    }

    static BufferSource immediateWithBuffers(final SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers,
            final ByteBufferBuilder sharedBuffer) {
        return new BufferSource(sharedBuffer, fixedBuffers);
    }

    VertexConsumer getBuffer(RenderType type);

    class BufferSource implements LegacyMultiBufferSource {
        protected final ByteBufferBuilder sharedBuffer;
        protected final SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers;
        protected final Map<RenderType, BufferBuilder> startedBuilders = new LinkedHashMap<>();
        protected RenderType lastSharedType;

        public BufferSource(final ByteBufferBuilder sharedBuffer,
                final SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers) {
            this.sharedBuffer = sharedBuffer;
            this.fixedBuffers = fixedBuffers;
        }

        @Override
        public VertexConsumer getBuffer(final RenderType type) {
            return LegacyNullVertexConsumer.INSTANCE;
        }

        public void endLastBatch() {
        }

        public void endBatch() {
        }

        public void endBatch(final RenderType type) {
        }
    }
}
