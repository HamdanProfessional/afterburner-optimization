package com.afterburner.loader.legacy.runtime;

import java.util.Locale;

import net.minecraft.resources.Identifier;

public record LegacyModelResourceLocation(Identifier id, String variant) {
    public static final String INVENTORY_VARIANT = "inventory";

    public LegacyModelResourceLocation {
        variant = variant.toLowerCase(Locale.ROOT);
    }

    public static LegacyModelResourceLocation vanilla(final String path, final String variant) {
        return new LegacyModelResourceLocation(Identifier.withDefaultNamespace(path), variant);
    }

    public static LegacyModelResourceLocation inventory(final Identifier id) {
        return new LegacyModelResourceLocation(id, INVENTORY_VARIANT);
    }

    public static final String STANDALONE_VARIANT = "standalone";

    public static LegacyModelResourceLocation standalone(final Identifier id) {
        return new LegacyModelResourceLocation(id, STANDALONE_VARIANT);
    }

    public String getVariant() {
        return variant;
    }

    @Override
    public String toString() {
        return id + "#" + variant;
    }
}
