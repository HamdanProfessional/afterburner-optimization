package com.afterburner.loader.forge;

import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

public final class LiveDataFilter {
    static final Map<String, Set<String>> HIDDEN = new ConcurrentHashMap<>();
    static final Set<String> HELD_BACK = ConcurrentHashMap.newKeySet();

    private LiveDataFilter() {
    }

    public static boolean filters(final String packId, final PackType type) {
        return type == PackType.SERVER_DATA && (HELD_BACK.contains(packId) || HIDDEN.containsKey(packId));
    }

    public static boolean hides(final String packId, final PackType type, final Identifier id) {
        if (type != PackType.SERVER_DATA || HIDDEN.isEmpty() && HELD_BACK.isEmpty()) {
            return false;
        }
        return HELD_BACK.contains(packId) || HIDDEN.getOrDefault(packId, Set.of()).contains(id.toString());
    }

    public record Filtered(String packId, PackResources.ResourceOutput output) implements PackResources.ResourceOutput {
        @Override
        public void accept(final Identifier id, final IoSupplier<InputStream> resource) {
            if (!hides(packId, PackType.SERVER_DATA, id)) {
                output.accept(id, resource);
            }
        }
    }
}
