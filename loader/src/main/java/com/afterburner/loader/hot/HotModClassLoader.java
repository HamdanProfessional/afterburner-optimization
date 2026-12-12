package com.afterburner.loader.hot;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;

public final class HotModClassLoader extends URLClassLoader {
    private static final String[] PARENT_FIRST = {
            "java.",
            "javax.",
            "jdk.",
            "sun.",
            "com.sun.",
            "org.slf4j.",
            "org.apache.logging.",
            "com.google.",
            "com.mojang.",
            "io.netty.",
            "org.lwjgl.",
            "net.minecraft.",
            "net.minecraftforge.",
            "com.afterburner.loader."
    };

    static {
        registerAsParallelCapable();
    }

    private final Path codeSource;
    private final boolean snapshot;

    public HotModClassLoader(final Path codeSource, final boolean snapshot, final ClassLoader parent) throws IOException {
        super(new URL[]{codeSource.toUri().toURL()}, parent);
        this.codeSource = codeSource;
        this.snapshot = snapshot;
    }

    public Path codeSource() {
        return codeSource;
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            if (snapshot) {
                try {
                    java.nio.file.Files.deleteIfExists(codeSource);
                } catch (final IOException ignored) {
                }
            }
        }
    }

    @Override
    protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null) {
                if (isParentFirst(name)) {
                    type = getParent().loadClass(name);
                } else {
                    try {
                        type = findClass(name);
                    } catch (final ClassNotFoundException ignored) {
                        type = getParent().loadClass(name);
                    }
                }
            }
            if (resolve) {
                resolveClass(type);
            }
            return type;
        }
    }

    private static boolean isParentFirst(final String name) {
        for (final String prefix : PARENT_FIRST) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
