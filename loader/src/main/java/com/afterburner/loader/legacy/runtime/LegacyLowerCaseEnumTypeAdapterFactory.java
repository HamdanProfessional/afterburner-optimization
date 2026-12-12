package com.afterburner.loader.legacy.runtime;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

public class LegacyLowerCaseEnumTypeAdapterFactory implements TypeAdapterFactory {
    @Override
    @SuppressWarnings("unchecked")
    public <T> TypeAdapter<T> create(final Gson gson, final TypeToken<T> type) {
        final Class<T> raw = (Class<T>) type.getRawType();
        if (!raw.isEnum()) {
            return null;
        }
        final Map<String, T> byName = new HashMap<>();
        for (final T constant : raw.getEnumConstants()) {
            byName.put(toLowercase(constant), constant);
        }
        return new TypeAdapter<>() {
            @Override
            public void write(final JsonWriter out, final T value) throws IOException {
                if (value == null) {
                    out.nullValue();
                } else {
                    out.value(toLowercase(value));
                }
            }

            @Override
            public T read(final JsonReader in) throws IOException {
                if (in.peek() == JsonToken.NULL) {
                    in.nextNull();
                    return null;
                }
                return byName.get(in.nextString());
            }
        };
    }

    String toLowercase(final Object value) {
        return value instanceof Enum<?> constant ? constant.name().toLowerCase(Locale.ROOT) : value.toString().toLowerCase(Locale.ROOT);
    }
}
