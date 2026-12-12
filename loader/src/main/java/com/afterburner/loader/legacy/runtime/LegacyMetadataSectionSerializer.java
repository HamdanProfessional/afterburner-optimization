package com.afterburner.loader.legacy.runtime;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.JsonOps;

import net.minecraft.server.packs.metadata.MetadataSectionType;

public interface LegacyMetadataSectionSerializer<T> {
    String getMetadataSectionName();

    T fromJson(JsonObject json);

    record OfType<T>(MetadataSectionType<T> type) implements LegacyMetadataSectionSerializer<T> {
        @Override
        public String getMetadataSectionName() {
            return type.name();
        }

        @Override
        public T fromJson(final JsonObject json) {
            return type.codec().parse(JsonOps.INSTANCE, json).result()
                    .orElseThrow(() -> new JsonParseException("Invalid " + type.name() + " metadata section"));
        }
    }
}
