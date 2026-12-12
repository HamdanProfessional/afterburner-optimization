package com.afterburner.loader.legacy.runtime;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;

public final class LegacyPackMetadata {
    private static final MethodType ERASED = MethodType.methodType(Object.class, Object.class, Object.class);

    private LegacyPackMetadata() {
    }

    public static Object getMetadataSection(final PackMetadataResources self, final MetadataSectionType<?> type,
            final MethodHandle old) throws IOException {
        final Object first = ask(old, self, LegacyHooks.metadataSerializer(type));
        if (first != null || type != PackMetadataSection.CLIENT_TYPE && type != PackMetadataSection.SERVER_TYPE) {
            return first;
        }
        try {
            return ask(old, self, PackMetadataSection.FALLBACK_TYPE);
        } catch (final LinkageError e) {
            return null;
        }
    }

    private static Object ask(final MethodHandle old, final Object self, final Object serializer) throws IOException {
        try {
            return MethodHandles.explicitCastArguments(old, ERASED).invokeExact(self, serializer);
        } catch (final RuntimeException | Error | IOException e) {
            throw e;
        } catch (final Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
