package com.afterburner.loader.legacy.runtime;

public class LegacyVertexBuffer implements AutoCloseable {
    private final Object usage;
    private Object format;

    public LegacyVertexBuffer(final Object usage) {
        this.usage = usage;
    }

    public void upload(final com.mojang.blaze3d.vertex.MeshData mesh) {
    }

    public void uploadIndexBuffer(final Object result) {
    }

    public void bind() {
    }

    public static void unbind() {
    }

    public void draw() {
    }

    public void drawWithShader(final org.joml.Matrix4f projection, final org.joml.Matrix4f modelView,
            final LegacyShaderInstance shader) {
    }

    @Override
    public void close() {
    }

    public com.mojang.renderpearl.api.vertex.VertexFormat getFormat() {
        return null;
    }

    public boolean isInvalid() {
        return true;
    }

    public enum Usage {
        STATIC,
        DYNAMIC
    }
}
