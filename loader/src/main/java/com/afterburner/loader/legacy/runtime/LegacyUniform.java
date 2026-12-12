package com.afterburner.loader.legacy.runtime;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class LegacyUniform {
    public static final int UT_INT1 = 0;
    public static final int UT_INT2 = 1;
    public static final int UT_INT3 = 2;
    public static final int UT_INT4 = 3;
    public static final int UT_FLOAT1 = 4;
    public static final int UT_FLOAT2 = 5;
    public static final int UT_FLOAT3 = 6;
    public static final int UT_FLOAT4 = 7;
    public static final int UT_MAT2 = 8;
    public static final int UT_MAT3 = 9;
    public static final int UT_MAT4 = 10;

    public LegacyUniform(final String name, final int type, final int count, final LegacyShader shader) {
    }

    public LegacyUniform() {
    }

    public void upload() {
    }

    public java.nio.FloatBuffer getFloatBuffer() {
        return java.nio.FloatBuffer.allocate(0);
    }

    public void set(final float value) {
    }

    public void set(final float x, final float y) {
    }

    public void set(final float x, final float y, final float z) {
    }

    public void set(final float x, final float y, final float z, final float w) {
    }

    public void setSafe(final float x, final float y, final float z, final float w) {
    }

    public void setSafe(final int x, final int y, final int z, final int w) {
    }

    public void set(final int value) {
    }

    public void set(final int x, final int y) {
    }

    public void set(final int x, final int y, final int z) {
    }

    public void set(final int x, final int y, final int z, final int w) {
    }

    public void set(final float[] values) {
    }

    public void set(final Vector3f value) {
    }

    public void set(final Vector4f value) {
    }

    public void set(final Matrix4f value) {
    }

    public void set(final Matrix3f value) {
    }

    public void setMat2x2(final float a, final float b, final float c, final float d) {
    }

    public void setMat2x3(final float a, final float b, final float c, final float d, final float e, final float f) {
    }

    public void setMat2x4(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h) {
    }

    public void setMat3x2(final float a, final float b, final float c, final float d, final float e, final float f) {
    }

    public void setMat3x3(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h, final float i) {
    }

    public void setMat3x4(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h, final float i, final float j, final float k, final float l) {
    }

    public void setMat4x2(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h) {
    }

    public void setMat4x3(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h, final float i, final float j, final float k, final float l) {
    }

    public void setMat4x4(final float a, final float b, final float c, final float d, final float e, final float f,
            final float g, final float h, final float i, final float j, final float k, final float l, final float m,
            final float n, final float o, final float p) {
    }
}
