package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderOwner;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraftforge.common.crafting.conditions.ICondition;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

final class PackValidator {
    private static final Map<String, RegistryDataLoader.RegistryData<?>> BY_DIRECTORY = new LinkedHashMap<>();
    private static final Set<ResourceKey<? extends Registry<?>>> WORLD = new HashSet<>();
    private static final Set<ResourceKey<? extends Registry<?>>> RELOADABLE = new HashSet<>();

    static {
        final List<RegistryDataLoader.RegistryData<?>> all = new ArrayList<>();
        for (final RegistryDataLoader.RegistryData<?> data : RegistryDataLoader.WORLD_REGISTRIES) {
            WORLD.add(data.key());
            all.add(data);
        }
        for (final RegistryDataLoader.RegistryData<?> data : RegistryDataLoader.DIMENSION_REGISTRIES) {
            WORLD.add(data.key());
            all.add(data);
        }
        for (final RegistryDataLoader.RegistryData<?> data : RegistryDataLoader.RELOADABLE_REGISTRIES) {
            RELOADABLE.add(data.key());
            all.add(data);
        }
        all.sort(Comparator.comparingInt((RegistryDataLoader.RegistryData<?> data) ->
                -Registries.elementsDirPath(data.key()).length()));
        for (final RegistryDataLoader.RegistryData<?> data : all) {
            BY_DIRECTORY.putIfAbsent(Registries.elementsDirPath(data.key()), data);
        }
    }

    private PackValidator() {}

    static void removeInvalid(final PackOutput output, final HolderLookup.Provider registries) {
        settleConditions(output, registries);
        boolean changed = true;
        while (changed) {
            final List<String> rejected = new ArrayList<>();
            for (final Map.Entry<String, byte[]> entry : output.files().entrySet()) {
                final String path = entry.getKey();
                final Target target = target(path);
                if (target == null) {
                    continue;
                }
                final String problem = check(target, entry.getValue(), output, registries);
                if (problem != null) {
                    rejected.add(path);
                    AfterburnerLoader.LOGGER.error("Hot content file {} was left out of the data pack because it "
                            + "would stop the datapack from loading: {}", path, problem);
                }
            }
            rejected.forEach(output.files()::remove);
            changed = !rejected.isEmpty();
        }
    }

    private static void settleConditions(final PackOutput output, final HolderLookup.Provider registries) {
        final List<String> rejected = new ArrayList<>();
        final Map<String, byte[]> rewritten = new LinkedHashMap<>();
        for (final Map.Entry<String, byte[]> entry : output.files().entrySet()) {
            final String path = entry.getKey();
            final Target target = target(path);
            if (target == null || !(parse(entry.getValue()) instanceof JsonObject object)
                    || !object.has(ICondition.DEFAULT_FIELD)) {
                continue;
            }
            final Boolean met = testCondition(object, target, output, registries);
            if (met == null) {
                rejected.add(path);
                AfterburnerLoader.LOGGER.error("Hot content file {} was left out of the data pack because its {} "
                        + "would stop the datapack from loading: {}", path, ICondition.DEFAULT_FIELD,
                        object.get(ICondition.DEFAULT_FIELD));
            } else if (!met && target.data().key().equals(Registries.RECIPE)
                    && com.afterburner.loader.content.ContentRegistration.hasPools()) {
                rewritten.put(path, REMOVED_RECIPE);
                AfterburnerLoader.LOGGER.info("Recipe file {} has a {} that is not met, so it was written as a "
                        + "removed recipe, which keeps the id bound for the advancement that unlocks it",
                        path, ICondition.DEFAULT_FIELD);
            }
        }
        rejected.forEach(output.files()::remove);
        output.files().putAll(rewritten);
    }

    private static final byte[] REMOVED_RECIPE = ("{\"type\":\"" + AfterburnerLoader.MODID + ":removed\"}")
            .getBytes(StandardCharsets.UTF_8);

    private static @Nullable Boolean testCondition(final JsonObject object, final Target target,
                                                   final PackOutput output, final HolderLookup.Provider registries) {
        final RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE,
                new Lookup(registries, output, target.world()));
        try {
            final DataResult<ICondition> condition = ICondition.CODEC.parse(ops, object.get(ICondition.DEFAULT_FIELD));
            return condition.result().map(c -> c.test(ICondition.IContext.EMPTY, ops)).orElse(null);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private static @Nullable JsonElement parse(final byte[] bytes) {
        try {
            return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (final RuntimeException e) {
            return null;
        }
    }

    static @Nullable String worldRegistryEntry(final String path) {
        final Target target = target(path);
        if (target == null || !target.world()) {
            return null;
        }
        final String namespace = path.substring("data/".length(), path.indexOf('/', "data/".length()));
        final String directory = Registries.elementsDirPath(target.data().key());
        final String rest = path.substring("data/".length() + namespace.length() + 1 + directory.length() + 1,
                path.length() - ".json".length());
        return directory + " " + namespace + ":" + rest;
    }

    private record Target(RegistryDataLoader.RegistryData<?> data, boolean world) {}

    private static Target target(final String path) {
        if (!path.startsWith("data/") || !path.endsWith(".json")) {
            return null;
        }
        final int slash = path.indexOf('/', "data/".length());
        if (slash < 0) {
            return null;
        }
        final String rest = path.substring(slash + 1);
        for (final Map.Entry<String, RegistryDataLoader.RegistryData<?>> entry : BY_DIRECTORY.entrySet()) {
            if (rest.startsWith(entry.getKey() + "/")) {
                return new Target(entry.getValue(), WORLD.contains(entry.getValue().key()));
            }
        }
        return null;
    }

    private static String check(final Target target, final byte[] bytes, final PackOutput output,
                                final HolderLookup.Provider registries) {
        JsonElement json;
        try {
            json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        } catch (final RuntimeException e) {
            return "malformed JSON: " + e.getMessage();
        }
        if (json instanceof JsonObject object && object.has(ICondition.DEFAULT_FIELD)) {
            if (!Boolean.TRUE.equals(testCondition(object, target, output, registries))) {
                return null;
            }
            final JsonObject body = object.deepCopy();
            body.remove(ICondition.DEFAULT_FIELD);
            json = body;
        }
        final RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE,
                new Lookup(registries, output, target.world()));
        try {
            final DataResult<?> result = target.data().elementCodec().parse(ops, json);
            return result.error().map(DataResult.Error::message).orElse(null);
        } catch (final IllegalStateException e) {
            return e.getMessage() != null && e.getMessage().contains("unbound") ? null : String.valueOf(e.getMessage());
        } catch (final RuntimeException e) {
            return e.toString();
        }
    }

    private record Lookup(HolderLookup.Provider registries, PackOutput output, boolean worldFile)
            implements RegistryOps.RegistryInfoLookup {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> Optional<HolderGetter<T>> lookup(final ResourceKey<? extends Registry<? extends T>> registryKey) {
            final Optional<HolderGetter<T>> loaded = (Optional) registries.lookup(registryKey);
            if (loaded.isEmpty()) {
                return Optional.empty();
            }
            final HolderOwner<T> owner = loaded.get();
            final boolean packEntries = RELOADABLE.contains(registryKey) || WORLD.contains(registryKey);
            return Optional.of(new HolderGetter<T>() {
                @Override
                public Optional<Holder.Reference<T>> get(final ResourceKey<T> id) {
                    final Optional<Holder.Reference<T>> found = loaded.flatMap(getter -> getter.get(id));
                    if (found.isPresent() || !packEntries || !output.has(
                            "data/" + id.identifier().getNamespace() + "/" + Registries.elementsDirPath(registryKey)
                                    + "/" + id.identifier().getPath() + ".json")) {
                        return found;
                    }
                    return Optional.of(Holder.Reference.createStandAlone(owner, id));
                }

                @Override
                public Optional<HolderSet.Named<T>> get(final TagKey<T> id) {
                    final Optional<HolderSet.Named<T>> found = loaded.flatMap(getter -> getter.get(id));
                    if (found.isPresent() || !output.has("data/" + id.location().getNamespace() + "/"
                            + Registries.tagsDirPath(registryKey) + "/" + id.location().getPath() + ".json")) {
                        return found;
                    }
                    return Optional.of(HolderSet.emptyNamed(owner, id));
                }
            });
        }
    }
}
