package com.afterburner.loader.legacy.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class LegacyItemProperties {
    private static final Map<Identifier, LegacyItemPropertyFunction> GENERIC = new ConcurrentHashMap<>();
    private static final Map<Item, Map<Identifier, LegacyItemPropertyFunction>> BY_ITEM = new ConcurrentHashMap<>();

    private LegacyItemProperties() {
    }

    public static void register(final Item item, final Identifier id, final LegacyItemPropertyFunction property) {
        BY_ITEM.computeIfAbsent(item, key -> new ConcurrentHashMap<>()).put(id, property);
    }

    public static void register(final Item item, final Identifier id, final LegacyClampedItemPropertyFunction property) {
        register(item, id, (LegacyItemPropertyFunction) property);
    }

    public static LegacyClampedItemPropertyFunction registerGeneric(final Identifier id,
            final LegacyClampedItemPropertyFunction property) {
        GENERIC.put(id, property);
        return property;
    }

    public static LegacyItemPropertyFunction getProperty(final ItemStack stack, final Identifier id) {
        final Map<Identifier, LegacyItemPropertyFunction> own = BY_ITEM.get(stack.getItem());
        final LegacyItemPropertyFunction property = own == null ? null : own.get(id);
        return property != null ? property : GENERIC.get(id);
    }

    public static LegacyItemPropertyFunction registerGeneric(final Identifier id, final LegacyItemPropertyFunction property) {
        GENERIC.put(id, property);
        return property;
    }
}
