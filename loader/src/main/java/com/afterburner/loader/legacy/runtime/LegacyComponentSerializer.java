package com.afterburner.loader.legacy.runtime;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.RegistryOps;

public final class LegacyComponentSerializer {
    private LegacyComponentSerializer() {
    }

    public static String toJson(final Component component, final HolderLookup.Provider provider) {
        final JsonElement json = ComponentSerialization.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, provider), component)
                .getOrThrow();
        return json.toString();
    }

    public static MutableComponent fromJson(final String json, final HolderLookup.Provider provider) {
        final JsonElement element = JsonParser.parseString(json);
        final Component component = ComponentSerialization.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, provider), element)
                .getOrThrow();
        return component instanceof MutableComponent mutable ? mutable : Component.empty().append(component);
    }

    public static MutableComponent fromJson(final JsonElement element, final HolderLookup.Provider provider) {
        if (element == null) {
            return null;
        }
        final Component component = ComponentSerialization.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, provider), element)
                .getOrThrow();
        return component instanceof MutableComponent mutable ? mutable : Component.empty().append(component);
    }

    public static MutableComponent fromJsonLenient(final String json, final HolderLookup.Provider provider) {
        final com.google.gson.stream.JsonReader reader = new com.google.gson.stream.JsonReader(new java.io.StringReader(json));
        reader.setLenient(true);
        return fromJson(JsonParser.parseReader(reader), provider);
    }
}
