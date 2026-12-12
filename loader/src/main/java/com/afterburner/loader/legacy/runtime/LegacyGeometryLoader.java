package com.afterburner.loader.legacy.runtime;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

@FunctionalInterface
public interface LegacyGeometryLoader<T extends LegacyUnbakedGeometry<T>> {
    T read(JsonObject json, JsonDeserializationContext context) throws JsonParseException;
}
