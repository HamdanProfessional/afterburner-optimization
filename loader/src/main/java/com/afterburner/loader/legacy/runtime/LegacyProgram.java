package com.afterburner.loader.legacy.runtime;

public class LegacyProgram {
    public enum Type {
        VERTEX("vertex", "vsh"),
        FRAGMENT("fragment", "fsh");

        private final String name;
        private final String extension;

        Type(final String name, final String extension) {
            this.name = name;
            this.extension = extension;
        }

        public String getName() {
            return this.name;
        }

        public String getExtension() {
            return this.extension;
        }
    }

    private final Type type;
    private final String name;
    private int id;

    protected LegacyProgram(final Type type, final int id, final String name) {
        this.type = type;
        this.id = id;
        this.name = name;
    }

    public void attachToShader(final Object shader) {
    }

    public void close() {
    }

    public String getName() {
        return this.name;
    }

    protected int getId() {
        return this.id;
    }

    public static LegacyProgram compileShader(final Type type, final String name, final java.io.InputStream stream,
            final String source, final Object preprocessor) {
        return new LegacyProgram(type, 0, name);
    }

    public Type type() {
        return this.type;
    }
}
