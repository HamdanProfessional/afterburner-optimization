package com.afterburner.loader.legacy.runtime;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

public abstract class LegacySimpleJsonResourceReloadListener extends SimplePreparableReloadListener<Map<Identifier, JsonElement>> {
    private static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final String JSON = ".json";

    private final Gson gson;
    private final String directory;

    protected LegacySimpleJsonResourceReloadListener(final Gson gson, final String directory) {
        this.gson = gson;
        this.directory = directory;
    }

    @Override
    protected Map<Identifier, JsonElement> prepare(final ResourceManager manager, final ProfilerFiller profiler) {
        final Map<Identifier, JsonElement> out = new HashMap<>();
        scanDirectory(manager, directory, gson, out);
        return out;
    }

    public static void scanDirectory(final ResourceManager manager, final String directory, final Gson gson,
            final Map<Identifier, JsonElement> output) {
        final String prefix = directory + "/";
        for (final Map.Entry<Identifier, Resource> entry : manager.listResources(directory,
                id -> id.getPath().endsWith(JSON)).entrySet()) {
            final Identifier file = entry.getKey();
            final String path = file.getPath();
            if (!path.startsWith(prefix)) {
                continue;
            }
            final Identifier id = Identifier.fromNamespaceAndPath(file.getNamespace(),
                    path.substring(prefix.length(), path.length() - JSON.length()));
            try (BufferedReader reader = entry.getValue().openAsReader()) {
                final JsonElement json = gson.fromJson(reader, JsonElement.class);
                if (json != null) {
                    output.put(id, json);
                }
            } catch (final IOException | RuntimeException e) {
                LOGGER.error("Couldn't read {} from {}", file, directory, e);
            }
        }
    }

    @Override
    protected abstract void apply(Map<Identifier, JsonElement> map, ResourceManager manager, ProfilerFiller profiler);
}
