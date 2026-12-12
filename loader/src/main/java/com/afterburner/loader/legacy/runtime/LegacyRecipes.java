package com.afterburner.loader.legacy.runtime;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.world.item.crafting.RecipeSerializer;

public final class LegacyRecipes {
    private static final Map<Object, RecipeSerializer<?>> RECORDS = new IdentityHashMap<>();
    private static final Map<Object, Object> ORIGINALS = new IdentityHashMap<>();

    private LegacyRecipes() {
    }

    public static RecipeSerializer<?> serializer(final Object value) {
        return value instanceof LegacyRecipeSerializer<?> legacy ? record(legacy) : (RecipeSerializer<?>) value;
    }

    public static boolean isSerializer(final Object value) {
        return value instanceof RecipeSerializer<?> || value instanceof LegacyRecipeSerializer<?>;
    }

    public static Object legacy(final Object value) {
        if (value instanceof RecipeSerializer<?>) {
            synchronized (RECORDS) {
                final Object original = ORIGINALS.get(value);
                if (original != null) {
                    return original;
                }
            }
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static <V> V toGame(final V value) {
        return value instanceof LegacyRecipeSerializer<?> legacy ? (V) record(legacy) : value;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static RecipeSerializer<?> record(final LegacyRecipeSerializer<?> legacy) {
        synchronized (RECORDS) {
            RecipeSerializer<?> record = RECORDS.get(legacy);
            if (record == null) {
                record = new RecipeSerializer(legacy.codec(), legacy.streamCodec());
                RECORDS.put(legacy, record);
                ORIGINALS.put(record, legacy);
            }
            return record;
        }
    }
}
