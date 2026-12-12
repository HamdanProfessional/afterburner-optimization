package com.afterburner.loader.legacy.runtime;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;

public abstract class LegacyAbstractPackResources extends AbstractPackMetadataResources implements PackResources {
    protected LegacyAbstractPackResources(final PackLocationInfo location) {
        super(location);
    }

    public static <T> @Nullable T getMetadataFromStream(final LegacyMetadataSectionSerializer<T> serializer, final InputStream stream) {
        final MetadataSectionType<T> type = LegacyHooks.metadataType(serializer);
        final JsonObject json;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            json = GsonHelper.parse(reader);
        } catch (final Exception e) {
            LegacyEvents.LOGGER.error("Couldn't load {} metadata", type.name(), e);
            return null;
        }
        if (!json.has(type.name())) {
            return null;
        }
        try {
            return type.codec().parse(JsonOps.INSTANCE, GsonHelper.getAsJsonObject(json, type.name())).getOrThrow(JsonParseException::new);
        } catch (final Exception e) {
            LegacyEvents.LOGGER.error("Couldn't load {} metadata", type.name(), e);
            return null;
        }
    }
}
