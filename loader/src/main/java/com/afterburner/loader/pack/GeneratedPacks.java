package com.afterburner.loader.pack;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.Contributions;
import com.afterburner.loader.content.SlotConfig;
import com.afterburner.loader.hot.HotModContainer;
import com.afterburner.loader.hot.HotModManager;
import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.SharedConstants;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;

public final class GeneratedPacks {
    public static final String PACK_ID = AfterburnerLoader.MODID + "/generated";

    public static final long MAX_REMOTE_ASSETS = 64L * 1024 * 1024;

    private static final Tracker DATA = new Tracker("datapack", PackType.SERVER_DATA);
    private static final Tracker RESOURCES = new Tracker("resourcepack", PackType.CLIENT_RESOURCES);

    private static volatile PackOutput remoteAssets = new PackOutput();
    private static final AtomicInteger REMOTE_REVISION = new AtomicInteger();

    private static final String START_MARKER = "server-data-load.pending";
    private static volatile boolean startChecked;

    private static volatile @Nullable String assetsZipSignature;
    private static volatile byte @Nullable [] assetsZip;

    private GeneratedPacks() {}

    public static Path root() {
        return FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("generated");
    }

    public static void init() {
        DATA.prepare();
        RESOURCES.prepare();
        AddPackFindersEvent.BUS.addListener(GeneratedPacks::addPackFinders);
        AddReloadListenerEvent.BUS.addListener(event -> serverDataLoaded());
        ServerAboutToStartEvent.BUS.addListener(event -> rememberStartupWorldFiles());
    }

    private static void beforeServerDataLoad() {
        if (startChecked || FMLEnvironment.dist != Dist.DEDICATED_SERVER) {
            return;
        }
        startChecked = true;
        final Path marker = root().resolve(START_MARKER);
        try {
            Files.createDirectories(root());
            if (Files.exists(marker) && hasGeneratedData()) {
                final Path aside = setAside("datapack-failed-");
                AfterburnerLoader.LOGGER.error("The last server start failed while loading data packs. Afterburner's "
                        + "generated data pack from the previous session may have caused it, so it was moved to {} and "
                        + "the server starts without it. Hot content is regenerated once hot mods load; hot enchantments "
                        + "and other world-registry content apply again from the next restart. Check the hot mod named "
                        + "in the earlier error before then.", aside);
            }
            Files.writeString(marker, java.time.Instant.now().toString());
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.warn("Could not check for a failed previous data pack load", e);
        }
    }

    private static Path setAside(final String prefix) throws IOException {
        final Path aside = root().resolve(prefix
                + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
        Files.move(DATA.directory(), aside);
        DATA.prepare();
        return aside;
    }

    private static boolean slotsChecked;
    private static final java.util.regex.Pattern SLOT_ID = java.util.regex.Pattern.compile(
            java.util.regex.Pattern.quote(AfterburnerLoader.MODID + ":") + "(?:flowing_)?([a-z]+)_(\\d{1,9})(?![\\w/.])");

    private static void setAsideIfSlotsGone() {
        if (slotsChecked) {
            return;
        }
        slotsChecked = true;
        final SlotConfig sizes = ContentRegistration.registeredSizes();
        if (sizes == null) {
            return;
        }
        try {
            final String gone = firstGoneSlot(sizes.asMap());
            if (gone != null) {
                final Path aside = setAside("datapack-stale-");
                AfterburnerLoader.LOGGER.warn("Afterburner's generated data pack from the last session names {}, which no "
                        + "longer exists because a slot pool was made smaller. The pack was moved to {} so it cannot stop "
                        + "the world from loading; hot content is regenerated once hot mods load, and hot enchantments and "
                        + "other world-registry content apply again from the next restart.", gone, aside);
            }
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.warn("Could not check the generated data pack against the slot pools", e);
        }
    }

    private static @Nullable String firstGoneSlot(final Map<String, Integer> pools) throws IOException {
        if (!Files.isDirectory(DATA.directory())) {
            return null;
        }
        final List<Path> files;
        try (java.util.stream.Stream<Path> walk = Files.walk(DATA.directory())) {
            files = walk.filter(file -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".json")).toList();
        }
        for (final Path file : files) {
            final java.util.regex.Matcher matcher = SLOT_ID.matcher(Files.readString(file));
            while (matcher.find()) {
                final String pool = matcher.group(1).equals("bucket") ? "fluid" : matcher.group(1);
                final Integer size = pools.get(pool);
                if (size != null && Integer.parseInt(matcher.group(2)) >= size) {
                    return matcher.group();
                }
            }
        }
        return null;
    }

    private static void serverDataLoaded() {
        if (FMLEnvironment.dist != Dist.DEDICATED_SERVER) {
            return;
        }
        try {
            Files.deleteIfExists(root().resolve(START_MARKER));
        } catch (final IOException e) {
            AfterburnerLoader.LOGGER.warn("Could not remove {}", root().resolve(START_MARKER), e);
        }
    }

    private static boolean hasGeneratedData() throws IOException {
        if (!Files.isDirectory(DATA.directory())) {
            return false;
        }
        try (java.util.stream.Stream<Path> walk = Files.walk(DATA.directory())) {
            return walk.anyMatch(file -> Files.isRegularFile(file) && !file.getFileName().toString().equals("pack.mcmeta"));
        }
    }

    private static void addPackFinders(final AddPackFindersEvent event) {
        final Tracker tracker = event.getPackType() == PackType.SERVER_DATA ? DATA
                : event.getPackType() == PackType.CLIENT_RESOURCES ? RESOURCES : null;
        if (tracker == null) {
            return;
        }
        event.addRepositorySource(consumer -> {
            if (tracker == DATA) {
                setAsideIfSlotsGone();
                beforeServerDataLoad();
            }
            final Pack pack = tracker.createPack();
            if (pack != null) {
                consumer.accept(pack);
            }
        });
    }

    public static void tickServer(final MinecraftServer server) {
        DATA.tick(() -> {
            final PackOutput output = DataGenerator.generate(hotFiles(false), ContentManager.get().allContributions(),
                    "Afterburner hot content data");
            keepTagsOfLiveWorldEntries(output, server.getResourceManager());
            PackValidator.removeInvalid(output, server.reloadableRegistries().lookup());
            return output;
        }, () -> reloadData(server));
    }

    public static void tickClient(final Runnable reload) {
        RESOURCES.tick(() -> ResourceGenerator.generate(clientAssets(), "Afterburner hot content resources"), reload);
    }

    public static List<String> status() {
        final List<String> lines = new ArrayList<>();
        for (final Tracker tracker : List.of(DATA, RESOURCES)) {
            long files = 0;
            try (java.util.stream.Stream<Path> walk = Files.walk(tracker.directory())) {
                files = walk.filter(Files::isRegularFile).count();
            } catch (final IOException | RuntimeException ignored) {
            }
            lines.add(tracker.folder + ": " + files + " files" + (tracker.pending ? ", rebuild pending" : ", up to date")
                    + " (" + tracker.directory() + ")");
        }
        return lines;
    }

    public static void forceRebuild() {
        for (final Tracker tracker : List.of(DATA, RESOURCES)) {
            tracker.signature = null;
            tracker.loadedHash = null;
        }
    }

    private static void reloadData(final MinecraftServer server) {
        final PackRepository repository = server.getPackRepository();
        final List<String> selected = new ArrayList<>(repository.getSelectedIds());
        if (!selected.contains(PACK_ID) && repository.getAvailableIds().contains(PACK_ID)) {
            selected.add(PACK_ID);
        }
        AfterburnerLoader.LOGGER.info("Hot content changed, reloading datapacks");
        final @Nullable PackOutput attempted = DATA.synced;
        addWorldEntries(server, attempted);
        server.reloadResources(selected).whenComplete((ignored, error) -> server.execute(() -> {
            if (error == null) {
                DATA.lastLoaded = attempted;
                com.afterburner.loader.forge.HotWorldEntries.afterReload(server);
                reportNotAdded(server, attempted);
                return;
            }
            AfterburnerLoader.LOGGER.error("Reloading datapacks for hot content failed", error);
            if (DATA.synced == attempted) {
                DATA.restoreLastLoaded();
            }
        }));
    }

    private static @Nullable Map<String, Integer> liveWorldFiles;
    private static @Nullable PackOutput livePack;
    private static Set<String> reportedNotAdded = Set.of();
    private static Set<String> reportedRemoved = Set.of();

    private static void rememberStartupWorldFiles() {
        reportedNotAdded = Set.of();
        reportedRemoved = Set.of();
        try {
            livePack = PackOutput.read(DATA.directory());
            liveWorldFiles = worldFiles(livePack);
        } catch (final IOException e) {
            livePack = null;
            liveWorldFiles = null;
            AfterburnerLoader.LOGGER.warn("Could not read the generated data pack the server starts with", e);
        }
    }

    private static final java.util.regex.Pattern TAG_REFERENCE =
            java.util.regex.Pattern.compile("\"#([a-z0-9_.-]+):([a-z0-9_./-]+)\"");

    private static void keepTagsOfLiveWorldEntries(final PackOutput output,
                                                   final net.minecraft.server.packs.resources.ResourceManager resources) {
        final PackOutput startup = livePack;
        if (startup == null) {
            return;
        }
        final java.util.ArrayDeque<String> pending = new java.util.ArrayDeque<>();
        startup.files().forEach((path, bytes) -> {
            if (PackValidator.worldRegistryEntry(path) != null) {
                pending.add(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            }
        });
        final Set<String> seen = new java.util.HashSet<>();
        final Set<String> kept = new TreeSet<>();
        while (!pending.isEmpty()) {
            final java.util.regex.Matcher reference = TAG_REFERENCE.matcher(pending.poll());
            while (reference.find()) {
                final String namespace = reference.group(1);
                final String tagPath = reference.group(2);
                if (!seen.add(namespace + ":" + tagPath)) {
                    continue;
                }
                final String prefix = "data/" + namespace + "/tags/";
                final String suffix = "/" + tagPath + ".json";
                for (final Map.Entry<String, byte[]> file : startup.files().entrySet()) {
                    final String path = file.getKey();
                    if (path.startsWith(prefix) && path.endsWith(suffix) && path.length() > prefix.length() + suffix.length()
                            && !output.has(path) && !providedByAnotherPack(resources, path)) {
                        output.bytes(path, file.getValue());
                        kept.add(path);
                        pending.add(new String(file.getValue(), java.nio.charset.StandardCharsets.UTF_8));
                    }
                }
            }
        }
        if (!kept.isEmpty()) {
            AfterburnerLoader.LOGGER.info("Kept {} tag file(s) that world-registry entries in the game still use; "
                    + "they go away after the next restart: {}", kept.size(), kept);
        }
    }

    private static boolean providedByAnotherPack(final net.minecraft.server.packs.resources.ResourceManager resources,
                                                 final String path) {
        final int slash = path.indexOf('/', "data/".length());
        final net.minecraft.resources.Identifier location = net.minecraft.resources.Identifier.tryBuild(
                path.substring("data/".length(), slash), path.substring(slash + 1));
        return location != null && resources.getResourceStack(location).stream()
                .anyMatch(resource -> !PACK_ID.equals(resource.sourcePackId()));
    }

    private static Map<String, Integer> worldFiles(final PackOutput output) {
        final Map<String, Integer> files = new TreeMap<>();
        output.files().forEach((path, bytes) -> {
            if (PackValidator.worldRegistryEntry(path) != null) {
                files.put(path, Arrays.hashCode(bytes));
            }
        });
        return files;
    }

    private static void addWorldEntries(final MinecraftServer server, final @Nullable PackOutput next) {
        final Map<String, Integer> live = liveWorldFiles;
        final PackOutput pack = livePack;
        if (live == null || pack == null || next == null) {
            return;
        }
        final Set<String> changed = new TreeSet<>();
        worldFiles(next).forEach((path, hash) -> {
            if (!hash.equals(live.get(path))) {
                changed.add(path);
            }
        });
        if (changed.isEmpty()) {
            return;
        }
        final com.afterburner.loader.forge.HotWorldEntries.Applied applied =
                com.afterburner.loader.forge.HotWorldEntries.apply(server, PACK_ID, changed);
        final List<String> names = new ArrayList<>();
        for (final String path : applied.files()) {
            final byte[] bytes = next.get(path);
            if (bytes != null) {
                live.put(path, Arrays.hashCode(bytes));
                pack.bytes(path, bytes);
                names.add(PackValidator.worldRegistryEntry(path));
            }
        }
        if (!names.isEmpty()) {
            java.util.Collections.sort(names);
            AfterburnerLoader.LOGGER.info("Added hot world-registry content to the running game ({} new, {} changed): {}",
                    applied.entries(), applied.replaced(), String.join(", ", names));
        }
        for (final String warning : applied.warnings()) {
            AfterburnerLoader.LOGGER.warn("Hot world-registry content: {}", warning);
        }
    }

    private static void reportNotAdded(final MinecraftServer server, final @Nullable PackOutput loaded) {
        final Map<String, Integer> live = liveWorldFiles;
        if (live == null || loaded == null) {
            return;
        }
        final Map<String, Integer> now = worldFiles(loaded);
        final Set<String> notAdded = new TreeSet<>();
        now.forEach((path, hash) -> {
            if (!hash.equals(live.get(path))) {
                notAdded.add(PackValidator.worldRegistryEntry(path));
            }
        });
        final Set<String> removed = new TreeSet<>();
        for (final String path : live.keySet()) {
            if (!now.containsKey(path)) {
                removed.add(PackValidator.worldRegistryEntry(path));
            }
        }
        if (!removed.equals(reportedRemoved)) {
            reportedRemoved = removed;
            if (!removed.isEmpty()) {
                AfterburnerLoader.LOGGER.info("Hot world-registry content no hot mod provides any more stays in the game "
                        + "until the next restart: {}", String.join(", ", removed));
            }
        }
        if (notAdded.equals(reportedNotAdded)) {
            return;
        }
        reportedNotAdded = notAdded;
        if (notAdded.isEmpty()) {
            return;
        }
        final String list = String.join(", ", notAdded);
        AfterburnerLoader.LOGGER.warn("Hot content could not be added to the running game (see the warnings above): {}", list);
        final Component message = Component.literal("[Afterburner] Hot content could not be added to the running game, "
                + "see the log: " + list).withStyle(net.minecraft.ChatFormatting.YELLOW);
        for (final net.minecraft.server.level.ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (net.minecraft.commands.Commands.LEVEL_GAMEMASTERS.check(player.createCommandSourceStack().permissions())) {
                player.sendSystemMessage(message);
            }
        }
    }

    public static String signature() {
        return ContentManager.get().contentRevision() + "|" + REMOTE_REVISION.get() + "|"
                + HotModManager.get().revision();
    }

    private static PackOutput hotFiles(final boolean assets) {
        final PackOutput merged = new PackOutput();
        for (final HotModContainer container : HotModManager.get().loadedMods()) {
            final HotModFiles.Contents contents = HotModFiles.read(container.codeSource());
            merged.addAll(assets ? contents.assets() : contents.data());
        }
        if (assets) {
            for (final Contributions contribution : ContentManager.get().allContributions()) {
                for (final java.util.Map.Entry<String, JsonElement> entry : contribution.assetJson().entrySet()) {
                    merged.mergeJson("assets/" + entry.getKey(), entry.getValue());
                }
            }
        }
        return merged;
    }

    private static PackOutput clientAssets() {
        final PackOutput assets = new PackOutput();
        assets.addAll(remoteAssets);
        assets.addAll(hotFiles(true));
        return assets;
    }

    public static synchronized byte[] serverAssetsZip() throws IOException {
        final String signature = signature();
        final byte[] cached = assetsZip;
        if (cached != null && signature.equals(assetsZipSignature)) {
            return cached;
        }
        final byte[] zip = hotFiles(true).zip();
        assetsZip = zip;
        assetsZipSignature = signature;
        return zip;
    }

    public static void setRemoteAssets(final PackOutput assets) {
        remoteAssets = assets;
        REMOTE_REVISION.incrementAndGet();
    }

    public static void clearRemoteAssets() {
        if (!remoteAssets.files().isEmpty()) {
            setRemoteAssets(new PackOutput());
        }
    }

    private static final class Tracker {
        private final String folder;
        private final PackType type;
        private volatile @Nullable String signature;
        private int ticksSinceChange;
        private volatile boolean pending;
        private volatile @Nullable String loadedHash;
        private volatile @Nullable PackOutput lastLoaded;
        private volatile @Nullable PackOutput synced;

        private Tracker(final String folder, final PackType type) {
            this.folder = folder;
            this.type = type;
        }

        Path directory() {
            return root().resolve(folder);
        }

        void prepare() {
            final Path dir = directory();
            try {
                Files.createDirectories(dir);
                final Path meta = dir.resolve("pack.mcmeta");
                if (!Files.isRegularFile(meta)) {
                    final int format = type == PackType.SERVER_DATA ? PackMeta.DATA_FORMAT : PackMeta.RESOURCE_FORMAT;
                    Files.writeString(meta, PackOutput.GSON.toJson(PackMeta.json("Afterburner hot content", format)));
                }
                lastLoaded = PackOutput.read(dir);
                synced = lastLoaded;
                loadedHash = lastLoaded.hash();
            } catch (final IOException e) {
                AfterburnerLoader.LOGGER.error("Could not prepare the generated {} at {}", folder, dir, e);
            }
        }

        @Nullable Pack createPack() {
            final Path dir = directory();
            if (!Files.isRegularFile(dir.resolve("pack.mcmeta"))) {
                prepare();
            }
            final PackLocationInfo location = new PackLocationInfo(PACK_ID,
                    Component.literal("Afterburner Hot Content"), PackSource.BUILT_IN, Optional.empty());
            final Pack.ResourcesSupplier resources = new PathPackResources.PathResourcesSupplier(dir);
            final Pack.Metadata metadata = Pack.readPackMetadata(location, resources,
                    SharedConstants.getCurrentVersion().packVersion(type), type);
            if (metadata == null) {
                AfterburnerLoader.LOGGER.error("The generated {} has no valid pack.mcmeta", folder);
                return null;
            }
            final Pack.Metadata hidden = new Pack.Metadata(metadata.description(), metadata.compatibility(),
                    metadata.requestedFeatures(), metadata.overlays(), true);
            return new Pack(location, resources, hidden, new PackSelectionConfig(true, Pack.Position.TOP, false));
        }

        void restoreLastLoaded() {
            final PackOutput previous = lastLoaded;
            if (previous == null) {
                return;
            }
            try {
                previous.syncTo(directory());
                synced = previous;
                loadedHash = previous.hash();
                AfterburnerLoader.LOGGER.error("The generated {} was put back to the version that last loaded. It is "
                        + "rebuilt when hot content changes again.", folder);
            } catch (final IOException | RuntimeException e) {
                AfterburnerLoader.LOGGER.error("Could not restore the generated {}", folder, e);
            }
        }

        void tick(final java.util.function.Supplier<PackOutput> generator, final Runnable reload) {
            final String current = signature();
            if (!current.equals(signature)) {
                signature = current;
                ticksSinceChange = 0;
                pending = true;
                return;
            }
            if (!pending || ++ticksSinceChange < Math.max(1, com.afterburner.loader.Config.packDebounceTicks)) {
                return;
            }
            pending = false;
            try {
                final PackOutput output = generator.get();
                final String hash = output.hash();
                if (hash.equals(loadedHash)) {
                    return;
                }
                output.syncTo(directory());
                synced = output;
                loadedHash = hash;
                reload.run();
            } catch (final IOException | RuntimeException e) {
                AfterburnerLoader.LOGGER.error("Could not generate the Afterburner {}", folder, e);
            }
        }
    }
}
