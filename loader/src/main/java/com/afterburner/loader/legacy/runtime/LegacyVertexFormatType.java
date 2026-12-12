package com.afterburner.loader.legacy.runtime;

public enum LegacyVertexFormatType {
    FLOAT(4),
    UBYTE(1),
    BYTE(1),
    USHORT(2),
    SHORT(2),
    UINT(4),
    INT(4);

    private final int size;

    LegacyVertexFormatType(final int size) {
        this.size = size;
    }

    public int size() {
        return this.size;
    }

    public int glType() {
        return this.size;
    }
}
