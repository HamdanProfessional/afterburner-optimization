package com.afterburner.loader.forge;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StrictJsonParser;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.crafting.conditions.ConditionCodec;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.common.world.ModifiableStructureInfo;
import net.minecraftforge.common.world.StructureModifier;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.registries.ForgeRegistries;
import org.jspecify.annotations.Nullable;

final class LiveDynamicRegistries {
    private static final Field FROZEN = Access.field(MappedRegistry.class, "frozen");
    private static final Field BY_KEY = Access.field(MappedRegistry.class, "byKey");
    private static final Field BY_VALUE = Access.field(MappedRegistry.class, "byValue");
    private static final Field TO_ID = Access.field(MappedRegistry.class, "toId");
    private static final Field BY_ID = Access.field(MappedRegistry.class, "byId");
    private static final Field FROZEN_TAGS = Access.field(MappedRegistry.class, "frozenTags");
    private static final Method REFRESH_TAGS = Access.method(MappedRegistry.class, "refreshTagsInHolders");
    private static final Field MODIFIED_BIOME = Access.field(ModifiableBiomeInfo.class, "modifiedBiomeInfo");
    private static final Field MODIFIED_STRUCTURE = Access.field(ModifiableStructureInfo.class, "modifiedStructureInfo");
    private static final Field GENERATOR_STATE = Access.field(ChunkMap.class, "chunkGeneratorState");
    private static final Field CHUNK_MAP_RANDOM = Access.field(ChunkMap.class, "randomState");
    private static final Field LEVEL_BIOME_RESOLVER = Access.field(ServerLevel.class, "uncachedBiomeResolver");
    private static final Field LEVEL_STRUCTURE_CHECK = Access.field(ServerLevel.class, "structureCheck");
    private static final Field STRUCTURE_CHECK_RANDOM = Access.field(StructureCheck.class, "randomState");
    private static final Field SERVER_EXECUTOR = Access.field(MinecraftServer.class, "executor");
    private static final Field SERVER_STORAGE = Access.field(MinecraftServer.class, "storageSource");
    private static final String CONDITIONS_NOT_MET = "";

    private static final Set<ResourceKey<? extends Registry<?>>> WORLDGEN = Set.of(
            Registries.BIOME, Registries.CARVER, Registries.FEATURE, Registries.PLACED_FEATURE, Registries.STRUCTURE,
            Registries.STRUCTURE_SET, Registries.PROCESSOR_LIST, Registries.TEMPLATE_POOL,
            Registries.NOISE_SETTINGS, Registries.NOISE, Registries.DENSITY_FUNCTION,
            Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST,
            ForgeRegistries.Keys.BIOME_MODIFIERS, ForgeRegistries.Keys.STRUCTURE_MODIFIERS);
    private static final Set<ResourceKey<? extends Registry<?>>> NOISE = Set.of(
            Registries.NOISE_SETTINGS, Registries.NOISE, Registries.DENSITY_FUNCTION);
    private static final Set<ResourceKey<? extends Registry<?>>> FIXED_WHILE_LOADED = Set.of(
            Registries.DIMENSION_TYPE, Registries.LEVEL_STEM);
    private static final Comparator<ResourceKey<?>> BY_ID_ORDER = Comparator.comparing(key -> key.identifier().toString());

    private static volatile boolean worldgenChanged;
    private static volatile boolean noiseChanged;
    private static final List<ResourceKey<LevelStem>> NEW_DIMENSIONS = new ArrayList<>();

    private LiveDynamicRegistries() {
    }

    record Outcome(Map<Identifier, List<Identifier>> added, int replaced, List<String> warnings, Set<String> appliedFiles,
            List<SyncedEntry> synced) {
        static final Outcome NONE = new Outcome(Map.of(), 0, List.of(), Set.of(), List.of());
    }

    record SyncedEntry(ResourceKey<? extends Registry<?>> registry, Identifier id, Tag value) {
    }

    static Outcome load(final MinecraftServer server, final ResourceManager resources, final Set<String> newPackIds,
            final @Nullable RegistryAccess client) {
        return load(server, resources, newPackIds, client, null, false);
    }

    static Outcome load(final MinecraftServer server, final ResourceManager resources, final Set<String> newPackIds,
            final @Nullable RegistryAccess client, final java.util.function.@Nullable Predicate<String> onlyFiles,
            final boolean forRemote) {
        final Session session = new Session(server, resources, newPackIds, client, onlyFiles, forRemote);
        for (final RegistryDataLoader.RegistryData<?> data : RegistryDataLoader.getWorldAndDimensionRegistries()) {
            session.collect(data);
        }
        return session.run();
    }

    private static final class Session {
        private final MinecraftServer server;
        private final ResourceManager resources;
        private final Set<String> newPackIds;
        private final @Nullable RegistryAccess client;
        private final List<Target<?>> targets = new ArrayList<>();
        private final Set<ResourceKey<?>> accepted = new HashSet<>();
        private final Map<ResourceKey<?>, String> failures = new LinkedHashMap<>();
        private final List<ResourceKey<?>> held = new ArrayList<>();
        private Map<ResourceKey<?>, Holder.Reference<?>> serverHolders = new HashMap<>();
        private Map<ResourceKey<?>, Holder.Reference<?>> clientHolders = new HashMap<>();
        private final java.util.function.@Nullable Predicate<String> onlyFiles;
        private final boolean forRemote;
        private final Set<String> appliedFiles = new java.util.LinkedHashSet<>();
        private final List<SyncedEntry> synced = new ArrayList<>();

        Session(final MinecraftServer server, final ResourceManager resources, final Set<String> newPackIds,
                final @Nullable RegistryAccess client, final java.util.function.@Nullable Predicate<String> onlyFiles,
                final boolean forRemote) {
            this.server = server;
            this.resources = resources;
            this.newPackIds = newPackIds;
            this.client = client;
            this.onlyFiles = onlyFiles;
            this.forRemote = forRemote;
        }

        <T> void collect(final RegistryDataLoader.RegistryData<T> data) {
            final Optional<Registry<T>> live = server.registryAccess().lookup(data.key());
            if (live.isEmpty() || !(live.get() instanceof MappedRegistry<T> registry)) {
                return;
            }
            final FileToIdConverter lister = FileToIdConverter.registry(data.key());
            Target<T> target = null;
            for (final Map.Entry<Identifier, Resource> file : lister.listMatchingResources(resources).entrySet()) {
                if (!newPackIds.contains(file.getValue().sourcePackId())) {
                    continue;
                }
                final String path = "data/" + file.getKey().getNamespace() + "/" + file.getKey().getPath();
                if (onlyFiles != null && !onlyFiles.test(path)) {
                    continue;
                }
                final ResourceKey<T> key = ResourceKey.create(data.key(), lister.fileToId(file.getKey()));
                if (FIXED_WHILE_LOADED.contains(data.key()) && registry.containsKey(key)) {
                    held.add(key);
                }
                if (target == null) {
                    target = new Target<>(data, registry, clientRegistry(data, registry), networkCodec(data.key()));
                }
                target.files.put(key, file.getValue());
                target.paths.put(key, path);
            }
            if (target != null) {
                targets.add(target);
                accepted.addAll(target.files.keySet());
            }
        }

        private <T> @Nullable MappedRegistry<T> clientRegistry(final RegistryDataLoader.RegistryData<T> data, final Registry<T> server) {
            if (client == null || networkCodec(data.key()) == null) {
                return null;
            }
            final Optional<Registry<T>> registry = client.lookup(data.key());
            return registry.isPresent() && registry.get() != server && registry.get() instanceof MappedRegistry<T> mapped ? mapped : null;
        }

        Outcome run() {
            if (targets.isEmpty()) {
                return Outcome.NONE;
            }
            for (int attempt = 0; attempt < 64; attempt++) {
                serverHolders = new HashMap<>();
                clientHolders = new HashMap<>();
                final Map<ResourceKey<?>, String> failed = new LinkedHashMap<>();
                final RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, lookup(server.registryAccess(), false));
                for (final Target<?> target : targets) {
                    decode(target, ops, failed);
                }
                if (client != null || forRemote) {
                    final RegistryOps<Tag> encode = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
                    final RegistryOps<Tag> decode = client == null ? null : RegistryOps.create(NbtOps.INSTANCE, lookup(client, true));
                    for (final Target<?> target : targets) {
                        toClient(target, encode, decode, failed);
                    }
                }
                if (failed.isEmpty()) {
                    break;
                }
                failures.putAll(failed);
                accepted.removeAll(failed.keySet());
            }
            final Map<Identifier, List<Identifier>> added = new LinkedHashMap<>();
            int replaced = 0;
            for (final Target<?> target : targets) {
                replaced += commit(target, added);
            }
            return new Outcome(added, replaced, warnings(), Set.copyOf(appliedFiles), List.copyOf(synced));
        }

        private List<String> warnings() {
            final List<String> warnings = new ArrayList<>();
            final List<String> lines = new ArrayList<>();
            failures.forEach((key, message) -> {
                if (!CONDITIONS_NOT_MET.equals(message)) {
                    lines.add(key.registry().getPath() + " " + key.identifier() + " (" + shorten(message) + ")");
                }
            });
            if (!lines.isEmpty()) {
                final int shown = Math.min(lines.size(), 4);
                warnings.add("Left out " + String.join("; ", lines.subList(0, shown))
                        + (lines.size() > shown ? "; and " + (lines.size() - shown) + " more (see the log)" : ""));
                lines.forEach(line -> LiveForgeMods.LOGGER.warn("Left out data pack entry {}", line));
            }
            final List<String> rebuilt = held.stream().filter(accepted::contains).map(key -> key.registry().getPath() + " "
                    + key.identifier()).toList();
            if (!rebuilt.isEmpty()) {
                warnings.add("Rebuilding the dimensions its changes to " + String.join(", ", rebuilt) + " apply to (players there"
                        + " wait in another dimension for a moment)");
            }
            return warnings;
        }

        private <T> void decode(final Target<T> target, final RegistryOps<JsonElement> ops, final Map<ResourceKey<?>, String> failed) {
            target.values.clear();
            target.infos.clear();
            final var codec = ConditionCodec.wrap(target.data.elementCodec());
            for (final Map.Entry<ResourceKey<T>, Resource> file : target.files.entrySet()) {
                final ResourceKey<T> key = file.getKey();
                if (!accepted.contains(key)) {
                    continue;
                }
                try (Reader reader = file.getValue().openAsReader()) {
                    final JsonElement json = StrictJsonParser.parse(reader);
                    final Optional<T> value = codec.parse(ops, json).getOrThrow();
                    if (value.isEmpty()) {
                        failed.put(key, CONDITIONS_NOT_MET);
                        continue;
                    }
                    ForgeHooks.onJsonDataParsed(target.data.elementCodec(), key.identifier(), value.get());
                    target.values.put(key, value.get());
                    final var knownPack = file.getValue().knownPackInfo();
                    target.infos.put(key, new RegistrationInfo(knownPack,
                            knownPack.isPresent() && knownPack.get().isVanilla() ? Lifecycle.stable() : Lifecycle.experimental()));
                } catch (final Exception | LinkageError e) {
                    failed.put(key, LiveModLoad.rootMessage(e));
                }
            }
        }

        private <T> void toClient(final Target<T> target, final RegistryOps<Tag> encode, final @Nullable RegistryOps<Tag> decode,
                final Map<ResourceKey<?>, String> failed) {
            target.clientValues.clear();
            target.remoteValues.clear();
            final boolean local = target.clientRegistry != null && decode != null;
            if (target.networkCodec == null || !local && !forRemote) {
                return;
            }
            for (final Map.Entry<ResourceKey<T>, T> entry : target.values.entrySet()) {
                try {
                    final Tag tag = target.networkCodec.encodeStart(encode, entry.getValue()).getOrThrow();
                    if (forRemote) {
                        target.remoteValues.put(entry.getKey(), tag);
                    }
                    if (local) {
                        target.clientValues.put(entry.getKey(), target.networkCodec.parse(decode, tag).getOrThrow());
                    }
                } catch (final Exception | LinkageError e) {
                    failed.put(entry.getKey(), "the client could not read it: " + LiveModLoad.rootMessage(e));
                }
            }
        }

        private RegistryOps.RegistryInfoLookup lookup(final RegistryAccess access, final boolean forClient) {
            return pendingLookup(access, accepted, forClient ? clientHolders : serverHolders);
        }

        private <T> int commit(final Target<T> target, final Map<Identifier, List<Identifier>> added) {
            for (final ResourceKey<T> key : List.copyOf(target.values.keySet())) {
                if (held.contains(key)) {
                    appliedFiles.add(target.paths.get(key));
                    target.remoteValues.remove(key);
                    LiveDimensions.hold(target.registry, target.clientRegistry, key, target.values.remove(key),
                            target.clientValues.remove(key), target.infos.getOrDefault(key, RegistrationInfo.BUILT_IN));
                }
            }
            if (target.values.isEmpty()) {
                return 0;
            }
            final int replaced = commitTo(target.registry, target.values, serverHolders, target.infos, added);
            if (target.clientRegistry != null && !target.clientValues.isEmpty()) {
                commitTo(target.clientRegistry, target.clientValues, clientHolders, target.infos, null);
            }
            for (final ResourceKey<T> key : target.values.keySet()) {
                appliedFiles.add(target.paths.get(key));
                final Tag remote = target.remoteValues.get(key);
                if (remote != null) {
                    synced.add(new SyncedEntry(target.data.key(), key.identifier(), remote));
                }
            }
            if (WORLDGEN.contains(target.data.key())) {
                worldgenChanged = true;
            }
            if (NOISE.contains(target.data.key())) {
                noiseChanged = true;
            }
            if (target.data.key().equals(Registries.LEVEL_STEM)) {
                for (final ResourceKey<T> key : target.values.keySet()) {
                    @SuppressWarnings("unchecked")
                    final ResourceKey<LevelStem> stem = (ResourceKey<LevelStem>) (ResourceKey<?>) key;
                    synchronized (NEW_DIMENSIONS) {
                        NEW_DIMENSIONS.add(stem);
                    }
                }
            }
            return replaced;
        }
    }

    private static final class Target<T> {
        final RegistryDataLoader.RegistryData<T> data;
        final MappedRegistry<T> registry;
        final @Nullable MappedRegistry<T> clientRegistry;
        final @Nullable Codec<T> networkCodec;
        final Map<ResourceKey<T>, Resource> files = new TreeMap<>(BY_ID_ORDER);
        final Map<ResourceKey<T>, T> values = new LinkedHashMap<>();
        final Map<ResourceKey<T>, T> clientValues = new LinkedHashMap<>();
        final Map<ResourceKey<T>, Tag> remoteValues = new LinkedHashMap<>();
        final Map<ResourceKey<T>, RegistrationInfo> infos = new HashMap<>();
        final Map<ResourceKey<T>, String> paths = new HashMap<>();

        Target(final RegistryDataLoader.RegistryData<T> data, final MappedRegistry<T> registry,
                final @Nullable MappedRegistry<T> clientRegistry, final @Nullable Codec<T> networkCodec) {
            this.data = data;
            this.registry = registry;
            this.clientRegistry = clientRegistry;
            this.networkCodec = networkCodec;
        }
    }

    static @Nullable String applyRemote(final RegistryAccess client, final List<SyncedEntry> entries) {
        final Set<ResourceKey<?>> pending = new HashSet<>();
        final Map<ResourceKey<? extends Registry<?>>, List<SyncedEntry>> byRegistry = new LinkedHashMap<>();
        for (final SyncedEntry entry : entries) {
            pending.add(ResourceKey.create(registryKey(entry.registry()), entry.id()));
            byRegistry.computeIfAbsent(entry.registry(), key -> new ArrayList<>()).add(entry);
        }
        final Map<ResourceKey<?>, Holder.Reference<?>> holders = new HashMap<>();
        final RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, pendingLookup(client, pending, holders));
        final List<Runnable> commits = new ArrayList<>();
        for (final Map.Entry<ResourceKey<? extends Registry<?>>, List<SyncedEntry>> group : byRegistry.entrySet()) {
            final String problem = decodeRemote(client, group.getKey(), group.getValue(), ops, holders, commits);
            if (problem != null) {
                return problem;
            }
        }
        commits.forEach(Runnable::run);
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> ResourceKey<? extends Registry<T>> registryKey(final ResourceKey<? extends Registry<?>> key) {
        return (ResourceKey<? extends Registry<T>>) (ResourceKey<?>) key;
    }

    private static <T> @Nullable String decodeRemote(final RegistryAccess client, final ResourceKey<? extends Registry<?>> rawKey,
            final List<SyncedEntry> group, final RegistryOps<Tag> ops, final Map<ResourceKey<?>, Holder.Reference<?>> holders,
            final List<Runnable> commits) {
        final ResourceKey<? extends Registry<T>> key = registryKey(rawKey);
        final Codec<T> codec = networkCodec(key);
        final Optional<Registry<T>> found = client.lookup(key);
        if (codec == null || found.isEmpty() || !(found.get() instanceof MappedRegistry<T> registry)) {
            return "this game has no synchronized registry " + rawKey.identifier();
        }
        final Map<ResourceKey<T>, T> values = new LinkedHashMap<>();
        for (final SyncedEntry entry : group) {
            try {
                values.put(ResourceKey.create(key, entry.id()), codec.parse(ops, entry.value()).getOrThrow());
            } catch (final Exception | LinkageError e) {
                return key.identifier().getPath() + " " + entry.id() + " could not be read: " + LiveModLoad.rootMessage(e);
            }
        }
        commits.add(() -> commitTo(registry, values, holders, Map.of(), null));
        return null;
    }

    private static RegistryOps.RegistryInfoLookup pendingLookup(final RegistryAccess access, final Set<ResourceKey<?>> pending,
            final Map<ResourceKey<?>, Holder.Reference<?>> holders) {
        final Map<ResourceKey<?>, Optional<? extends HolderGetter<?>>> cache = new HashMap<>();
        return new RegistryOps.RegistryInfoLookup() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> Optional<HolderGetter<T>> lookup(final ResourceKey<? extends Registry<? extends T>> key) {
                return (Optional<HolderGetter<T>>) cache.computeIfAbsent(key, k -> pendingGetter(access, key, pending, holders));
            }
        };
    }

    private static <T> Optional<HolderGetter<T>> pendingGetter(final RegistryAccess access, final ResourceKey<? extends Registry<? extends T>> key,
            final Set<ResourceKey<?>> pending, final Map<ResourceKey<?>, Holder.Reference<?>> holders) {
        final Optional<Registry<T>> found = access.lookup(key);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        final Registry<T> registry = found.get();
        return Optional.of(new HolderLookup.RegistryLookup.Delegate<T>() {
            @Override
            public HolderLookup.RegistryLookup<T> parent() {
                return registry;
            }

            @Override
            @SuppressWarnings("unchecked")
            public Optional<Holder.Reference<T>> get(final ResourceKey<T> id) {
                final Optional<Holder.Reference<T>> existing = registry.get(id);
                if (existing.isPresent() || !pending.contains(id)) {
                    return existing;
                }
                return Optional.of((Holder.Reference<T>) holders.computeIfAbsent(id, k -> Holder.Reference.createStandAlone(registry, id)));
            }

            @Override
            public Optional<HolderSet.Named<T>> get(final TagKey<T> id) {
                final Optional<HolderSet.Named<T>> existing = registry.get(id);
                return existing.isPresent() ? existing : Optional.of(tagFor(registry, id));
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> @Nullable Codec<T> networkCodec(final ResourceKey<? extends Registry<T>> key) {
        for (final RegistryDataLoader.RegistryData<?> data : RegistryDataLoader.SYNCHRONIZED_REGISTRIES) {
            if (data.key().equals(key)) {
                return (Codec<T>) data.elementCodec();
            }
        }
        return null;
    }

    private static <T> HolderSet.Named<T> tagFor(final Registry<T> registry, final TagKey<T> id) {
        if (!(registry instanceof MappedRegistry<T>)) {
            return HolderSet.emptyNamed(registry, id);
        }
        final Map<TagKey<T>, HolderSet.Named<T>> tags = Access.get(FROZEN_TAGS, registry);
        synchronized (tags) {
            HolderSet.Named<T> tag = tags.get(id);
            if (tag == null) {
                tag = new HolderSet.Named<>(registry, id);
                tag.bind(List.of());
                tags.put(id, tag);
            }
            return tag;
        }
    }

    @SuppressWarnings("unchecked")
    static <T> int commitTo(final MappedRegistry<T> registry, final Map<ResourceKey<T>, T> values,
            final Map<ResourceKey<?>, Holder.Reference<?>> placeholders, final Map<ResourceKey<T>, RegistrationInfo> infos,
            final @Nullable Map<Identifier, List<Identifier>> added) {
        final boolean wasFrozen = Access.getBoolean(FROZEN, registry);
        Access.setBoolean(FROZEN, registry, false);
        int replaced = 0;
        try {
            final Map<ResourceKey<T>, Holder.Reference<T>> byKey = Access.get(BY_KEY, registry);
            for (final Map.Entry<ResourceKey<T>, T> entry : values.entrySet()) {
                final Holder.Reference<T> existing = byKey.get(entry.getKey());
                if (existing != null && existing.isBound()) {
                    replace(registry, existing, entry.getValue());
                    replaced++;
                    continue;
                }
                final Holder.Reference<T> placeholder = (Holder.Reference<T>) placeholders.get(entry.getKey());
                if (existing == null && placeholder != null) {
                    byKey.put(entry.getKey(), placeholder);
                }
                registry.register(entry.getKey(), entry.getValue(),
                        infos.getOrDefault(entry.getKey(), RegistrationInfo.BUILT_IN));
                if (added != null) {
                    added.computeIfAbsent(registry.key().identifier(), k -> new ArrayList<>()).add(entry.getKey().identifier());
                }
            }
        } finally {
            Access.setBoolean(FROZEN, registry, wasFrozen);
            LiveRegistries.resetComponentLookup(registry, Access.get(BY_ID, registry));
            try {
                Access.invoke(REFRESH_TAGS, registry);
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.debug("Could not refresh the tags of {}", registry.key().identifier(), e);
            }
        }
        return replaced;
    }

    private static <T> void replace(final MappedRegistry<T> registry, final Holder.Reference<T> holder, final T value) {
        final T old = holder.value();
        final Map<T, Holder.Reference<T>> byValue = Access.get(BY_VALUE, registry);
        final Reference2IntMap<T> toId = Access.get(TO_ID, registry);
        final int id = toId.removeInt(old);
        byValue.remove(old);
        holder.bindValue(value);
        byValue.put(value, holder);
        toId.put(value, id);
    }

    static List<ResourceKey<Level>> afterReload(final MinecraftServer server, final List<String> warnings) {
        if (worldgenChanged) {
            worldgenChanged = false;
            final boolean noise = noiseChanged;
            noiseChanged = false;
            try {
                rerunModifiers(server.registryAccess());
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.error("Applying biome and structure modifiers again failed", e);
                warnings.add("Applying biome and structure modifiers again failed: " + LiveModLoad.rootMessage(e));
            }
            for (final ServerLevel level : server.getAllLevels()) {
                try {
                    rebuildGeneration(server, level, noise);
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Rebuilding world generation of {} failed", level.dimension().identifier(), e);
                    warnings.add("New structures and features may not generate in " + level.dimension().identifier()
                            + ": " + LiveModLoad.rootMessage(e));
                }
            }
        }
        final List<ResourceKey<LevelStem>> stems;
        synchronized (NEW_DIMENSIONS) {
            stems = List.copyOf(NEW_DIMENSIONS);
            NEW_DIMENSIONS.clear();
        }
        final List<ResourceKey<Level>> created = new ArrayList<>();
        for (final ResourceKey<LevelStem> stem : stems) {
            try {
                final ResourceKey<Level> level = createLevel(server, stem);
                if (level != null) {
                    created.add(level);
                }
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.error("Creating dimension {} failed", stem.identifier(), e);
                warnings.add("Could not create dimension " + stem.identifier() + ": " + LiveModLoad.rootMessage(e));
            }
        }
        created.addAll(LiveDimensions.start(server, warnings));
        return created;
    }

    private static void rerunModifiers(final RegistryAccess registries) {
        final List<BiomeModifier> biomeModifiers = registries.lookupOrThrow(ForgeRegistries.Keys.BIOME_MODIFIERS)
                .listElements().map(Holder::value).toList();
        final List<StructureModifier> structureModifiers = registries.lookupOrThrow(ForgeRegistries.Keys.STRUCTURE_MODIFIERS)
                .listElements().map(Holder::value).toList();
        registries.lookupOrThrow(Registries.BIOME).listElements().forEach(biome -> {
            final ModifiableBiomeInfo info = biome.value().modifiableBiomeInfo();
            Access.set(MODIFIED_BIOME, info, null);
            info.applyBiomeModifiers(biome, biomeModifiers);
        });
        registries.lookupOrThrow(Registries.STRUCTURE).listElements().forEach(structure -> {
            final ModifiableStructureInfo info = structure.value().modifiableStructureInfo();
            Access.set(MODIFIED_STRUCTURE, info, null);
            info.applyStructureModifiers(structure, structureModifiers);
        });
    }

    private static void rebuildGeneration(final MinecraftServer server, final ServerLevel level, final boolean noise) {
        final ServerChunkCache chunks = level.getChunkSource();
        if (noise && chunks.getGenerator() instanceof NoiseBasedChunkGenerator generator) {
            final RandomState random = RandomState.create(server.registryAccess().lookupOrThrow(Registries.NOISE), level.getSeed(),
                    generator.generatorSettings().value());
            Access.set(CHUNK_MAP_RANDOM, chunks.chunkMap, random);
            Access.set(LEVEL_BIOME_RESOLVER, level, generator.getBiomeSource().createUncachedResolver(random));
            Access.set(STRUCTURE_CHECK_RANDOM, Access.get(LEVEL_STRUCTURE_CHECK, level), random);
        }
        chunks.getGenerator().refreshFeaturesPerStep();
        final ChunkGeneratorStructureState state = chunks.getGenerator().createState(
                server.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET), chunks.randomState(), level.getSeed());
        Access.set(GENERATOR_STATE, chunks.chunkMap, state);
        state.ensureStructuresGenerated();
    }

    private static @Nullable ResourceKey<Level> createLevel(final MinecraftServer server, final ResourceKey<LevelStem> stemKey) {
        if (server.getLevel(ResourceKey.create(Registries.DIMENSION, stemKey.identifier())) != null) {
            return null;
        }
        final ServerLevel level = createLevel(server, stemKey,
                new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()), ImmutableList.of(), false);
        return level == null ? null : level.dimension();
    }

    static @Nullable ServerLevel createLevel(final MinecraftServer server, final ResourceKey<LevelStem> stemKey, final ServerLevelData data,
            final List<CustomSpawner> spawners, final boolean tickTime) {
        final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, stemKey.identifier());
        final LevelStem stem = server.registryAccess().lookupOrThrow(Registries.LEVEL_STEM).getValue(stemKey);
        if (stem == null) {
            return null;
        }
        final Executor executor = Access.get(SERVER_EXECUTOR, server);
        final LevelStorageSource.LevelStorageAccess storage = Access.get(SERVER_STORAGE, server);
        final long biomeZoomSeed = BiomeManager.obfuscateSeed(server.getWorldGenSettings().options().seed());
        final ServerLevel level = new ServerLevel(server, executor, storage, data, dimension, stem,
                server.getWorldData().isDebugWorld(), biomeZoomSeed, spawners, tickTime);
        @SuppressWarnings("deprecation")
        final Map<ResourceKey<Level>, ServerLevel> levels = server.forgeGetWorldMap();
        synchronized (server) {
            levels.put(dimension, level);
        }
        server.markWorldsDirty();
        ForgeEventFactory.onLevelLoad(level);
        level.getWorldBorder().setAbsoluteMaxSize(server.getAbsoluteMaxWorldSize());
        server.getPlayerList().addWorldborderListener(level);
        LiveForgeMods.LOGGER.info("Created dimension {}", dimension.identifier());
        return level;
    }

    private static String shorten(final String message) {
        final String line = message.lines().findFirst().orElse("").strip();
        return line.length() > 160 ? line.substring(0, 157) + "..." : line;
    }
}
