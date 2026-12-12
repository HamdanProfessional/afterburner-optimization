package com.afterburner.loader.legacy.runtime;

import com.mojang.renderpearl.api.vertex.VertexFormat;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceProvider;

public class LegacyShaderInstance implements AutoCloseable, LegacyShader {
    public final LegacyUniform CHUNK_OFFSET = new LegacyUniform();
    public final LegacyUniform FOG_COLOR = new LegacyUniform();
    public final LegacyUniform FOG_SHAPE = new LegacyUniform();
    public final LegacyUniform MODEL_VIEW_MATRIX = new LegacyUniform();
    public java.util.List<LegacyUniform> uniforms = new java.util.ArrayList<>();

    private final String name;
    private final VertexFormat format;
    private int id;

    public LegacyShaderInstance(final ResourceProvider provider, final Identifier name, final VertexFormat format) {
        this.name = name == null ? "" : name.toString();
        this.format = format;
    }

    public LegacyShaderInstance(final ResourceProvider provider, final String name) {
        this(provider, name, null);
    }

    public LegacyShaderInstance(final ResourceProvider provider, final String name, final VertexFormat format) {
        this.name = name == null ? "" : name;
        this.format = format;
    }

    @Override
    public void close() {
    }

    public void clear() {
    }

    public void apply() {
    }

    public void markDirty() {
    }

    public LegacyUniform getUniform(final String uniformName) {
        return null;
    }

    public LegacyUniform safeGetUniform(final String uniformName) {
        return null;
    }

    public void setDefaultUniforms(final com.mojang.renderpearl.api.pipeline.PrimitiveTopology mode,
            final org.joml.Matrix4f projection, final org.joml.Matrix4f modelView,
            final com.mojang.blaze3d.platform.Window window) {
    }

    public void setSampler(final String sampler, final Object texture) {
    }

    public Object getVertexProgram() {
        return null;
    }

    public Object getFragmentProgram() {
        return null;
    }

    public void attachToProgram() {
    }

    public VertexFormat getVertexFormat() {
        return format;
    }

    public String getName() {
        return name;
    }

    public int getId() {
        return id;
    }
}
