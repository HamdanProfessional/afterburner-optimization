package com.afterburner.loader.legacy.runtime;

import java.lang.reflect.Type;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;

import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;

public final class LegacyIdentifierSerializer implements JsonDeserializer<Identifier>, JsonSerializer<Identifier> {
    @Override
    public Identifier deserialize(final JsonElement json, final Type type, final JsonDeserializationContext context)
            throws JsonParseException {
        return Identifier.parse(GsonHelper.convertToString(json, "location"));
    }

    @Override
    public JsonElement serialize(final Identifier id, final Type type, final JsonSerializationContext context) {
        return new JsonPrimitive(id.toString());
    }
}
