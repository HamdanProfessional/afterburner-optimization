package com.afterburner.loader.forge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.resources.RegistryDataLoader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.DetectedVersion;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.KnownPack;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import org.jspecify.annotations.Nullable;

final class LivePacks {
    private static final List<ModFile> FILES = new CopyOnWriteArrayList<>();
    private static final RepositorySource DATA = consumer -> supply(consumer, PackType.SERVER_DATA);
    private static final RepositorySource RESOURCES = consumer -> {
        supply(consumer, PackType.CLIENT_RESOURCES);
        supplyLateClient(consumer);
    };
    private static final List<RepositorySource> LATE_CLIENT_SOURCES = new CopyOnWriteArrayList<>();
    private static final Map<String, Set<String>> HIDDEN = LiveDataFilter.HIDDEN;
    private static final Set<String> HELD_BACK = LiveDataFilter.HELD_BACK;

    private LivePacks() {
    }

    static void init() {
        AddPackFindersEvent.BUS.addListener(event -> event.addRepositorySource(
                event.getPackType() == PackType.SERVER_DATA ? DATA : RESOURCES));
    }

    static void add(final List<ModFile> mods) {
        for (final ModFile mod : mods) {
            HIDDEN.remove(packId(mod));
            HELD_BACK.remove(packId(mod));
        }
        FILES.addAll(mods);
    }

    static @Nullable Identifier hide(final PackRepository repository, final Collection<String> packIds, final ResourceKey<?> key) {
        if (key.registry().equals(Registries.ROOT_REGISTRY_NAME)) {
            return null;
        }
        final Identifier file = FileToIdConverter.registry(ResourceKey.createRegistryKey(key.registry())).idToFile(key.identifier());
        Identifier hid = null;
        for (final String id : packIds) {
            final Pack pack = repository.getPack(id);
            if (pack == null || !isLive(id) || HIDDEN.getOrDefault(id, Set.of()).contains(file.toString()) || !provides(pack, file)) {
                continue;
            }
            HIDDEN.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).add(file.toString());
            hid = file;
        }
        return hid;
    }

    static void holdBack(final PackRepository repository, final Collection<String> packIds, final boolean held) {
        if (held) {
            HELD_BACK.addAll(packIds);
        } else {
            HELD_BACK.removeAll(packIds);
        }
        repository.reload();
    }

    private static final Pattern UNBOUND = Pattern.compile("Unbound values in registry (.*?)\\]: \\[(.*)\\]", Pattern.DOTALL);
    private static final Pattern JSON_STRING = Pattern.compile("\"([^\"\\\\]*)\"");

    static List<String> hideReferrers(final PackRepository repository, final Collection<String> packIds,
            final ResourceKey<?> key, final Throwable error) {
        if (!key.registry().equals(Registries.ROOT_REGISTRY_NAME)) {
            return List.of();
        }
        final Set<String> missing = new HashSet<>();
        String registry = "";
        for (Throwable cause = error; cause != null && missing.isEmpty(); cause = cause.getCause()) {
            final Matcher unbound = UNBOUND.matcher(String.valueOf(cause.getMessage()));
            if (unbound.find()) {
                registry = unbound.group(1);
                for (final String id : unbound.group(2).split(", ")) {
                    missing.add(id);
                    if (id.startsWith("minecraft:")) {
                        missing.add(id.substring("minecraft:".length()));
                    }
                }
            }
        }
        final List<String> hid = new ArrayList<>();
        if (missing.isEmpty()) {
            return hid;
        }
        final String unboundRegistry = registry;
        final boolean worldData = RegistryDataLoader.RELOADABLE_REGISTRIES.stream()
                .noneMatch(data -> unboundRegistry.endsWith(" / " + data.key().identifier()));
        final List<RegistryDataLoader.RegistryData<?>> registries = (worldData
                ? Stream.of(RegistryDataLoader.WORLD_REGISTRIES, RegistryDataLoader.DIMENSION_REGISTRIES)
                : Stream.of(RegistryDataLoader.WORLD_REGISTRIES, RegistryDataLoader.DIMENSION_REGISTRIES, RegistryDataLoader.RELOADABLE_REGISTRIES))
                .flatMap(List::stream).toList();
        for (final String id : packIds) {
            final Pack pack = repository.getPack(id);
            if (pack == null || !isLive(id)) {
                continue;
            }
            final Set<String> found = new HashSet<>();
            final List<PackResources> opened = pack.open().toList();
            try {
                for (final PackResources resources : opened) {
                    for (final RegistryDataLoader.RegistryData<?> data : registries) {
                        final FileToIdConverter files = FileToIdConverter.registry(data.key());
                        final String probe = files.idToFile(Identifier.fromNamespaceAndPath("minecraft", "x")).getPath();
                        final String directory = probe.substring(0, probe.lastIndexOf('/'));
                        for (final String namespace : resources.getNamespaces(PackType.SERVER_DATA)) {
                            resources.listResources(PackType.SERVER_DATA, namespace, directory, (file, supplier) -> {
                                if (file.getPath().endsWith(".json") && !found.contains(file.toString())
                                        && refersTo(supplier, missing)) {
                                    found.add(file.toString());
                                    hid.add(data.key().identifier().getPath() + " " + files.fileToId(file));
                                }
                            });
                        }
                    }
                }
            } finally {
                opened.forEach(PackResources::close);
            }
            if (!found.isEmpty()) {
                HIDDEN.computeIfAbsent(id, k -> ConcurrentHashMap.newKeySet()).addAll(found);
            }
        }
        return hid;
    }

    private static boolean refersTo(final IoSupplier<InputStream> supplier, final Set<String> ids) {
        try (InputStream in = supplier.get()) {
            final Matcher string = JSON_STRING.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            while (string.find()) {
                if (ids.contains(string.group(1))) {
                    return true;
                }
            }
            return false;
        } catch (final IOException e) {
            return false;
        }
    }

    static boolean any() {
        return !FILES.isEmpty();
    }

    private static boolean isLive(final String packId) {
        return FILES.stream().anyMatch(mod -> packId(mod).equals(packId));
    }

    private static boolean provides(final Pack pack, final Identifier file) {
        final List<PackResources> opened = pack.open().toList();
        try {
            return opened.stream().anyMatch(resources -> resources.getResource(PackType.SERVER_DATA, file) != null);
        } finally {
            opened.forEach(PackResources::close);
        }
    }

    static CloseableResourceManager openServerData(final PackRepository repository, final Collection<String> extra) {
        final Map<String, Pack> packs = new LinkedHashMap<>();
        for (final Pack pack : repository.getSelectedPacks()) {
            packs.put(pack.getId(), pack);
        }
        final List<String> live = new ArrayList<>();
        for (final String id : extra) {
            final Pack pack = repository.getPack(id);
            if (pack != null && !packs.containsKey(id)) {
                packs.put(id, pack);
                live.add(id);
            }
        }
        for (final ModFile mod : FILES) {
            final String id = packId(mod);
            if (!packs.containsKey(id) && !HELD_BACK.contains(id)) {
                final Pack pack = create(mod, PackType.SERVER_DATA, false);
                if (pack != null) {
                    packs.put(id, pack);
                    live.add(id);
                }
            }
        }
        final List<String> order = insertAfterMods(packs.keySet().stream().filter(id -> !live.contains(id)).toList(), live);
        return new MultiPackResourceManager(PackType.SERVER_DATA, order.stream().map(packs::get).flatMap(Pack::open).toList());
    }

    static List<String> insertAfterMods(final List<String> selected, final List<String> add) {
        final List<String> result = new ArrayList<>(selected);
        result.removeAll(add);
        int at = result.isEmpty() ? 0 : 1;
        for (int i = 0; i < result.size(); i++) {
            final String id = result.get(i);
            if (id.startsWith("mod:") || id.equals("mod_resources") || id.equals("mod_data") || id.equals("vanilla")) {
                at = i + 1;
            }
        }
        result.addAll(at, add.stream().distinct().toList());
        return result;
    }

    static List<String> newPacks(final PackRepository repository, final net.minecraft.server.MinecraftServer server) {
        final Set<String> before = new java.util.HashSet<>(repository.getAvailableIds());
        repository.reload();
        final var world = server.getWorldData();
        final Collection<String> disabled = world.getDataConfiguration().dataPacks().getDisabled();
        final List<String> found = new ArrayList<>();
        for (final Pack pack : repository.getAvailablePacks()) {
            final String id = pack.getId();
            if (before.contains(id) || id.startsWith("mod:") || disabled.contains(id)) {
                continue;
            }
            if ((pack.isRequired() || pack.getPackSource().shouldAddAutomatically())
                    && pack.getRequestedFeatures().isSubsetOf(world.enabledFeatures())) {
                found.add(id);
            }
        }
        return found;
    }

    static String packId(final ModFile mod) {
        return "mod:" + mod.getModInfos().getFirst().getModId();
    }

    private static String versions(final ModFile mod) {
        return mod.getModInfos().stream().map(info -> info.getVersion().toString()).collect(java.util.stream.Collectors.joining(","));
    }

    static void ensureSource(final PackRepository repository, final boolean data) {
        final Set<RepositorySource> sources = Access.get(repository, PackRepository.class, "sources");
        final RepositorySource source = data ? DATA : RESOURCES;
        if (!sources.contains(source)) {
            repository.addPackFinder(source);
        }
    }

    static void addClientSource(final RepositorySource source) {
        if (!LATE_CLIENT_SOURCES.contains(source)) {
            LATE_CLIENT_SOURCES.add(source);
        }
    }

    static int removeClientSources(final ModuleLayer layer) {
        final List<RepositorySource> gone = LATE_CLIENT_SOURCES.stream()
                .filter(source -> source.getClass().getModule().getLayer() == layer).toList();
        LATE_CLIENT_SOURCES.removeAll(gone);
        return gone.size();
    }

    private static void supplyLateClient(final java.util.function.Consumer<Pack> consumer) {
        for (final RepositorySource source : LATE_CLIENT_SOURCES) {
            try {
                source.loadPacks(consumer);
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("A resource pack source of a mod loaded live failed", e);
            }
        }
    }

    private static void supply(final java.util.function.Consumer<Pack> consumer, final PackType type) {
        for (final ModFile mod : FILES) {
            if (type == PackType.SERVER_DATA && HELD_BACK.contains(packId(mod))) {
                continue;
            }
            final Pack pack = create(mod, type, true);
            if (pack != null) {
                consumer.accept(pack);
            }
        }
    }

    private static @Nullable Pack create(final ModFile mod, final PackType type, final boolean report) {
        final PathPackResources.PathResourcesSupplier supplier = new PathPackResources.PathResourcesSupplier(mod.findResource(""));
        final PackLocationInfo info = new PackLocationInfo(packId(mod), Component.literal(mod.getFileName()), PackSource.DEFAULT,
                Optional.of(new KnownPack("forge", packId(mod), versions(mod))));
        final Pack.Metadata metadata = Pack.readPackMetadata(info, supplier, DetectedVersion.BUILT_IN.packVersion(type), type);
        if (metadata == null) {
            if (!report) {
                return null;
            }
            LiveForgeMods.LOGGER.warn("{} has no usable pack.mcmeta; its {} are not loaded", mod.getFileName(),
                    type == PackType.SERVER_DATA ? "recipes, tags and loot tables" : "textures, models and translations");
            return null;
        }
        return new Pack(info, type == PackType.SERVER_DATA ? hiding(supplier, packId(mod)) : supplier, metadata,
                new PackSelectionConfig(true, Pack.Position.BOTTOM, false));
    }

    private static Pack.ResourcesSupplier hiding(final Pack.ResourcesSupplier supplier, final String packId) {
        return new Pack.ResourcesSupplier() {
            @Override
            public PackMetadataResources openMetadata(final PackLocationInfo info) {
                return supplier.openMetadata(info);
            }

            @Override
            public java.util.stream.Stream<PackResources> openResources(final PackLocationInfo info, final Pack.Metadata metadata) {
                final Set<String> hidden = HIDDEN.get(packId);
                final java.util.stream.Stream<PackResources> packs = supplier.openResources(info, metadata);
                return hidden == null || hidden.isEmpty() ? packs : packs.map(pack -> new HidingPack(pack, hidden));
            }
        };
    }

    private record HidingPack(PackResources pack, Set<String> hidden) implements PackResources {
        @Override
        public @Nullable IoSupplier<java.io.InputStream> getResource(final PackType type, final Identifier id) {
            return type == PackType.SERVER_DATA && hidden.contains(id.toString()) ? null : pack.getResource(type, id);
        }

        @Override
        public void listResources(final PackType type, final String namespace, final String path, final ResourceOutput output) {
            pack.listResources(type, namespace, path, (id, resource) -> {
                if (type != PackType.SERVER_DATA || !hidden.contains(id.toString())) {
                    output.accept(id, resource);
                }
            });
        }

        @Override
        public Set<String> getNamespaces(final PackType type) {
            return pack.getNamespaces(type);
        }

        @Override
        public PackLocationInfo location() {
            return pack.location();
        }

        @Override
        public @Nullable IoSupplier<java.io.InputStream> getRootResource(final String... path) {
            return pack.getRootResource(path);
        }

        @Override
        public <T> @Nullable T getMetadataSection(final MetadataSectionType<T> type) throws java.io.IOException {
            return pack.getMetadataSection(type);
        }

        @Override
        public String packId() {
            return pack.packId();
        }

        @Override
        public Optional<KnownPack> knownPackInfo() {
            return pack.knownPackInfo();
        }

        @Override
        public void close() {
            pack.close();
        }

        @Override
        public boolean isHidden() {
            return pack.isHidden();
        }

        @Override
        public java.util.Collection<PackResources> getChildren() {
            final java.util.Collection<PackResources> children = pack.getChildren();
            return children == null ? null : children.stream().<PackResources>map(child -> new HidingPack(child, hidden)).toList();
        }
    }
}
