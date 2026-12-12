package com.afterburner.loader.hot;

import com.afterburner.loader.Config;
import com.afterburner.loader.api.HotMod;
import com.afterburner.loader.content.HotCalls;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class HotModManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final HotModManager INSTANCE = new HotModManager();

    private final Map<String, HotModContainer> loaded = new LinkedHashMap<>();
    private volatile List<HotModContainer> published = List.of();
    private final java.util.concurrent.atomic.AtomicInteger revision = new java.util.concurrent.atomic.AtomicInteger();
    private final Map<Path, String> loadedPaths = new HashMap<>();
    private final Map<Path, Long> failed = new HashMap<>();
    private final Map<Path, Long> suppressed = new HashMap<>();
    private final Map<Path, Long> loadedFingerprints = new HashMap<>();
    private final Map<Path, String> loadedHashes = new HashMap<>();
    private final Map<Path, Long> pendingChanges = new HashMap<>();
    private volatile java.util.function.BiConsumer<String, Boolean> reloadNotifier = (id, success) -> { };
    private final HotModCommandRegistry commands = new HotModCommandRegistry(this);
    private volatile MinecraftServer server;
    private volatile KeybindService keybindService;
    private volatile boolean scanning;
    private volatile long lastScanStart = System.nanoTime();
    private final java.util.concurrent.atomic.AtomicBoolean scanQueued = new java.util.concurrent.atomic.AtomicBoolean();
    private volatile java.util.concurrent.Executor clientExecutor;

    private HotModManager() {
        clearSnapshots();
    }

    static Path snapshotDirectory() {
        return FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("cache").resolve("hotmods");
    }

    private static Path snapshot(final Path jar, final String id) throws IOException {
        final Path directory = snapshotDirectory();
        Files.createDirectories(directory);
        final Path copy = directory.resolve(id.replaceAll("[^A-Za-z0-9_.-]", "_") + "-" + System.nanoTime() + ".jar");
        Files.copy(jar, copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return copy;
    }

    private static void clearSnapshots() {
        final Path directory = snapshotDirectory();
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(file -> file.getFileName().toString().endsWith(".jar")).forEach(file -> {
                try {
                    Files.deleteIfExists(file);
                } catch (final IOException ignored) {
                }
            });
        } catch (final IOException e) {
            LOGGER.debug("Could not clear hot mod snapshots", e);
        }
    }

    public static HotModManager get() {
        return INSTANCE;
    }

    public HotModCommandRegistry commands() {
        return commands;
    }

    public MinecraftServer server() {
        return server;
    }

    public synchronized void onServerStarted(final MinecraftServer server) {
        this.server = server;
        commands.setServer(server);
        if (Config.autoLoadHotMods) {
            loadAll();
        }
    }

    public synchronized void onServerStopping() {
        unloadAll();
        server = null;
        commands.setServer(null);
    }

    public void onRegisterCommands(final CommandDispatcher<CommandSourceStack> dispatcher) {
        commands.onRegisterCommands(dispatcher);
    }

    public void startScanning() {
        if (scanning) {
            return;
        }
        scanning = true;
        final java.util.concurrent.ScheduledExecutorService timer = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "Afterburner mods folder scan");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleWithFixedDelay(this::requestScan, 250, 250, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    private void requestScan() {
        final long now = System.nanoTime();
        if (now - lastScanStart < java.util.concurrent.TimeUnit.SECONDS.toNanos(Math.max(1, Config.scanIntervalSeconds))
                || !scanQueued.compareAndSet(false, true)) {
            return;
        }
        final Runnable task = () -> {
            try {
                scan();
                com.afterburner.loader.forge.ModsFolderWatcher.poll();
                com.afterburner.loader.forge.LegacyMods.poll();
            } catch (final Throwable t) {
                LOGGER.error("Scanning mods/ failed", t);
            } finally {
                scanQueued.set(false);
            }
        };
        try {
            final MinecraftServer current = server;
            final java.util.concurrent.Executor client = clientExecutor;
            if (current != null) {
                current.execute(task);
            } else if (client != null) {
                client.execute(task);
            } else {
                scanQueued.set(false);
                return;
            }
            lastScanStart = now;
        } catch (final RuntimeException e) {
            scanQueued.set(false);
        }
    }

    public void setClientExecutor(final java.util.concurrent.Executor executor) {
        this.clientExecutor = executor;
    }

    public void onServerTick(final MinecraftServer server) {
        for (final HotModContainer mod : snapshot()) {
            if (!mod.isLoaded()) {
                continue;
            }
            try {
                mod.instance().onServerTick(server);
            } catch (final Throwable t) {
                HotCalls.reportHook(mod.id(), "onServerTick", t);
            }
        }
    }

    public void onPlayerJoin(final ServerPlayer player) {
        for (final HotModContainer mod : snapshot()) {
            if (!mod.isLoaded()) {
                continue;
            }
            try {
                mod.instance().onWorldJoin(player);
            } catch (final Throwable t) {
                LOGGER.error("Hot mod {} threw in onWorldJoin", mod.id(), t);
            }
        }
    }

    public void onPlayerLeave(final ServerPlayer player) {
        for (final HotModContainer mod : snapshot()) {
            if (!mod.isLoaded()) {
                continue;
            }
            try {
                mod.instance().onWorldLeave(player);
            } catch (final Throwable t) {
                LOGGER.error("Hot mod {} threw in onWorldLeave", mod.id(), t);
            }
        }
    }

    public void tickClientMods() {
        for (final HotModContainer mod : snapshot()) {
            if (!mod.isLoaded()) {
                continue;
            }
            try {
                mod.instance().onClientTick();
            } catch (final Throwable t) {
                HotCalls.reportHook(mod.id(), "onClientTick", t);
            }
        }
    }

    public synchronized int loadAll() {
        return loadAllInternal(message -> LOGGER.error(message));
    }

    private int loadAllInternal(final Consumer<String> errors) {
        final Path dir = modsDirectory();
        final List<Path> candidates = candidates(dir);
        final Map<Path, HotModDescriptor> descriptors = new LinkedHashMap<>();
        final Map<Path, Long> stamps = new HashMap<>();

        for (final Path candidate : candidates) {
            if (loadedPaths.containsKey(candidate)) {
                continue;
            }
            final long modified = fingerprint(candidate);
            final Long failure = failed.get(candidate);
            if (failure != null && failure == modified) {
                continue;
            }
            final Long block = suppressed.get(candidate);
            if (block != null && block == modified) {
                continue;
            }
            try {
                descriptors.put(candidate, HotModDescriptor.read(candidate));
                stamps.put(candidate, modified);
            } catch (final HotModException e) {
                failed.put(candidate, modified);
                errors.accept("Skipping " + candidate.getFileName() + ": " + e.getMessage());
            }
        }

        int count = 0;
        for (final Path path : order(descriptors)) {
            final HotModDescriptor descriptor = descriptors.get(path);
            if (!canLoadOnThisSide(descriptor)) {
                LOGGER.debug("Skipping {}: side '{}' does not match this instance",
                        descriptor.id(), descriptor.side());
                continue;
            }
            try {
                load(path, descriptor);
                count++;
            } catch (final HotModException e) {
                failed.put(path, stamps.get(path));
                errors.accept("Failed to load " + path.getFileName() + ": " + e.getMessage());
            }
        }
        return count;
    }

    public synchronized HotModContainer loadPath(final String rawPath) throws HotModException {
        final Path path = resolvePath(rawPath);
        if (!Files.exists(path)) {
            throw new HotModException("No such file or folder: " + path);
        }
        return load(path);
    }

    public synchronized HotModContainer load(final Path source) throws HotModException {
        final Path path = source.toAbsolutePath().normalize();
        final HotModDescriptor descriptor = HotModDescriptor.read(path);
        return load(path, descriptor);
    }

    private HotModContainer load(final Path path, final HotModDescriptor descriptor) throws HotModException {
        if (!Files.isRegularFile(path) && !Files.isDirectory(path)) {
            throw new HotModException("Not a jar or folder: " + path);
        }
        failed.remove(path);
        suppressed.remove(path);
        if (!canLoadOnThisSide(descriptor)) {
            throw new HotModException("Hot mod '" + descriptor.id() + "' is marked as side '"
                    + descriptor.side() + "' and cannot load on this instance");
        }
        if (loaded.containsKey(descriptor.id())) {
            throw new HotModException("A hot mod with id '" + descriptor.id() + "' is already loaded");
        }
        if (loadedPaths.containsKey(path)) {
            throw new HotModException("Already loaded from " + path);
        }
        for (final String dependency : descriptor.requires()) {
            if (!loaded.containsKey(dependency)) {
                throw new HotModException("Missing required hot mod '" + dependency + "'");
            }
        }

        HotModClassLoader classLoader = null;
        HotModContainer container = null;
        HotModContextImpl context = null;
        final Thread thread = Thread.currentThread();
        final ClassLoader previous = thread.getContextClassLoader();

        final long fingerprint = fingerprint(path);
        final String contentHash = contentHash(path);
        try {
            if (Files.isRegularFile(path)) {
                classLoader = new HotModClassLoader(snapshot(path, descriptor.id()), true, HotModManager.class.getClassLoader());
            } else {
                classLoader = new HotModClassLoader(path, false, HotModManager.class.getClassLoader());
            }
            thread.setContextClassLoader(classLoader);

            final Class<?> type = Class.forName(descriptor.entrypoint(), true, classLoader);
            if (!HotMod.class.isAssignableFrom(type)) {
                throw new HotModException(descriptor.entrypoint()
                        + " does not implement com.afterburner.loader.api.HotMod");
            }

            final HotMod instance = (HotMod) type.getDeclaredConstructor().newInstance();
            container = new HotModContainer(descriptor, path, classLoader, instance);
            context = new HotModContextImpl(this, container);
            container.setContext(context);
            instance.onLoad(context);

            loaded.put(descriptor.id(), container);
            publish();
            loadedPaths.put(path, descriptor.id());
            loadedFingerprints.put(path, fingerprint);
            if (contentHash != null) {
                loadedHashes.put(path, contentHash);
            }
            pendingChanges.remove(path);
            LOGGER.info("Loaded hot mod {} v{} from {}", descriptor.id(), descriptor.version(), path);

            final MinecraftServer currentServer = server;
            if (currentServer != null) {
                for (final ServerPlayer player : currentServer.getPlayerList().getPlayers()) {
                    try {
                        instance.onWorldJoin(player);
                    } catch (final Throwable t) {
                        LOGGER.error("Hot mod {} threw in onWorldJoin while loading", descriptor.id(), t);
                    }
                }
            }
            return container;
        } catch (final HotModException e) {
            cleanupFailed(container, context, classLoader);
            throw e;
        } catch (final Throwable t) {
            cleanupFailed(container, context, classLoader);
            final Throwable cause = t.getCause() == null ? t : t.getCause();
            throw new HotModException("Failed to initialize " + descriptor.id() + ": " + cause, t);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private void cleanupFailed(final HotModContainer container, final HotModContextImpl context,
                               final HotModClassLoader classLoader) {
        if (container != null) {
            container.markUnloaded();
        }
        if (context != null) {
            try {
                context.unregisterAllEvents();
            } catch (final Throwable t) {
                LOGGER.warn("Cleanup: could not unregister event listeners", t);
            }
        }
        if (context != null) {
            try {
                context.disposeServices();
            } catch (final Throwable t) {
                LOGGER.warn("Cleanup: could not remove content and services", t);
            }
        }
        if (container != null) {
            for (final String name : List.copyOf(container.commands().keySet())) {
                try {
                    commands.unregister(container, name);
                } catch (final Throwable t) {
                    LOGGER.warn("Cleanup: could not remove command /{}", name, t);
                }
            }
            if (keybindService != null) {
                keybindService.unregisterMod(container.id());
            }
        }
        if (classLoader != null) {
            try {
                classLoader.close();
            } catch (final IOException e) {
                LOGGER.warn("Cleanup: could not close classloader", e);
            }
        }
    }

    public synchronized void unload(final String id) throws HotModException {
        unloadInternal(id, true);
    }

    private void unloadInternal(final String id, final boolean suppressAutoReload) throws HotModException {
        final HotModContainer container = loaded.remove(id);
        publish();
        if (container == null) {
            throw new HotModException("No hot mod loaded with id '" + id + "'");
        }
        loadedPaths.remove(container.source());
        loadedFingerprints.remove(container.source());
        loadedHashes.remove(container.source());
        pendingChanges.remove(container.source());
        container.markUnloaded();
        if (suppressAutoReload) {
            suppressed.put(container.source(), fingerprint(container.source()));
        }
        unloadContainer(container);
    }

    public synchronized void unloadAll() {
        for (final String id : List.copyOf(loaded.keySet())) {
            try {
                unloadInternal(id, false);
            } catch (final Throwable t) {
                LOGGER.error("Failed to unload hot mod {}", id, t);
            }
        }
    }

    private void unloadContainer(final HotModContainer container) {
        try {
            container.instance().onUnload();
        } catch (final Throwable t) {
            LOGGER.error("Hot mod {} threw in onUnload", container.id(), t);
        }

        try {
            container.context().unregisterAllEvents();
        } catch (final Throwable t) {
            LOGGER.error("Hot mod {}: could not unregister event listeners", container.id(), t);
        }

        try {
            container.context().disposeServices();
        } catch (final Throwable t) {
            LOGGER.error("Hot mod {}: could not remove its content and services", container.id(), t);
        }

        for (final String name : List.copyOf(container.commands().keySet())) {
            try {
                commands.unregister(container, name);
            } catch (final Throwable t) {
                LOGGER.error("Hot mod {}: could not remove command /{}", container.id(), name, t);
            }
        }

        if (keybindService != null) {
            keybindService.unregisterMod(container.id());
        }
        container.markUnloaded();
        HotCalls.reset(container.id() + ":");

        try {
            container.classLoader().close();
        } catch (final IOException e) {
            LOGGER.warn("Hot mod {}: could not close classloader", container.id(), e);
        }

        LOGGER.info("Unloaded hot mod {}", container.id());
    }

    public synchronized void reload(final String id) throws HotModException {
        final HotModContainer existing = loaded.get(id);
        if (existing == null) {
            throw new HotModException("No hot mod loaded with id '" + id + "'");
        }
        final Path source = existing.source();
        unload(id);
        try {
            load(source);
        } catch (final HotModException e) {
            throw new HotModException("Reload failed for '" + id + "': " + e.getMessage(), e);
        }
    }

    public synchronized int reloadAll(final Consumer<String> errors) {
        final List<Path> sources = new ArrayList<>();
        for (final HotModContainer container : loaded.values()) {
            sources.add(container.source());
        }

        unloadAll();
        failed.clear();

        int count = 0;
        for (final Path source : sources) {
            try {
                load(source);
                count++;
            } catch (final HotModException e) {
                errors.accept("Reload failed for " + source.getFileName() + ": " + e.getMessage());
            }
        }
        return count + loadAllInternal(errors);
    }

    public synchronized List<HotModContainer> snapshot() {
        return List.copyOf(loaded.values());
    }

    public List<HotModContainer> loadedMods() {
        return published;
    }

    public int revision() {
        return revision.get();
    }

    private void publish() {
        published = List.copyOf(loaded.values());
        revision.incrementAndGet();
    }

    public synchronized List<String> ids() {
        return List.copyOf(loaded.keySet());
    }

    public synchronized HotModContainer get(final String id) {
        return loaded.get(id);
    }

    public Path modsDirectory() {
        return HotModFiles.directory();
    }

    public KeybindService keybindService() {
        return keybindService;
    }

    public void setKeybindService(final KeybindService keybindService) {
        this.keybindService = keybindService;
    }

    private boolean canLoadOnThisSide(final HotModDescriptor descriptor) {
        return switch (descriptor.side()) {
            case "client" -> FMLEnvironment.dist == Dist.CLIENT;
            case "server" -> server != null;
            default -> true;
        };
    }

    private synchronized void scan() {
        if (Config.reloadChangedHotMods) {
            reloadChanged();
        }
        if (Config.autoLoadHotMods) {
            loadAll();
        }
    }

    public void setReloadNotifier(final java.util.function.BiConsumer<String, Boolean> notifier) {
        this.reloadNotifier = java.util.Objects.requireNonNull(notifier);
    }

    private void reloadChanged() {
        for (final HotModContainer container : List.copyOf(loaded.values())) {
            final Path source = container.source();
            final Long atLoad = loadedFingerprints.get(source);
            final long now = fingerprint(source);
            final boolean removed = now == Long.MIN_VALUE && !Files.exists(source);
            if (atLoad == null || now == atLoad || (now == Long.MIN_VALUE && !removed)) {
                pendingChanges.remove(source);
                continue;
            }
            final Long previous = pendingChanges.put(source, now);
            if (previous == null || previous != now) {
                continue;
            }
            pendingChanges.remove(source);
            if (removed) {
                LOGGER.info("{} was removed, unloading hot mod {}", source.getFileName(), container.id());
                try {
                    unloadInternal(container.id(), false);
                } catch (final HotModException e) {
                    LOGGER.error("Could not unload removed hot mod {}: {}", container.id(), e.getMessage());
                }
                continue;
            }
            final String hash = contentHash(source);
            if (hash != null && hash.equals(loadedHashes.get(source))) {
                loadedFingerprints.put(source, now);
                continue;
            }
            LOGGER.info("{} changed on disk, reloading hot mod {}", source.getFileName(), container.id());
            boolean success = true;
            try {
                reload(container.id());
            } catch (final HotModException e) {
                success = false;
                LOGGER.error("Automatic reload of {} failed: {}", container.id(), e.getMessage());
            }
            try {
                notifyOperators(container.id(), success);
                reloadNotifier.accept(container.id(), success);
            } catch (final RuntimeException e) {
                LOGGER.debug("Reload notifier failed", e);
            }
        }
    }

    private void notifyOperators(final String id, final boolean success) {
        final MinecraftServer current = server;
        if (current == null) {
            return;
        }
        final net.minecraft.network.chat.Component message = net.minecraft.network.chat.Component.literal(
                        "[Afterburner] " + (success ? "Reloaded changed hot mod " : "Failed to reload changed hot mod ") + id)
                .withStyle(success ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.RED);
        for (final ServerPlayer player : current.getPlayerList().getPlayers()) {
            if (current.isSingleplayerOwner(player.nameAndId())) {
                continue;
            }
            if (net.minecraft.commands.Commands.LEVEL_GAMEMASTERS.check(player.createCommandSourceStack().permissions())) {
                player.sendSystemMessage(message);
            }
        }
    }

    static String contentHash(final Path path) {
        try {
            final java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            if (Files.isDirectory(path)) {
                try (Stream<Path> files = Files.walk(path, 32)) {
                    for (final Path file : (Iterable<Path>) files.filter(Files::isRegularFile).sorted()::iterator) {
                        digest.update(path.relativize(file).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        digest.update(Files.readAllBytes(file));
                    }
                }
            } else {
                try (java.io.InputStream in = Files.newInputStream(path)) {
                    final byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) > 0) {
                        digest.update(buffer, 0, read);
                    }
                }
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (final IOException | java.security.NoSuchAlgorithmException | RuntimeException e) {
            return null;
        }
    }

    static long fingerprint(final Path path) {
        try {
            if (Files.isDirectory(path)) {
                try (java.util.stream.Stream<Path> files = Files.walk(path, 32)) {
                    long hash = 17;
                    for (final Path file : (Iterable<Path>) files.filter(Files::isRegularFile).sorted()::iterator) {
                        hash = hash * 31 + file.toString().hashCode();
                        hash = hash * 31 + Files.getLastModifiedTime(file).toMillis();
                        hash = hash * 31 + Files.size(file);
                    }
                    return hash;
                }
            }
            return Files.getLastModifiedTime(path).toMillis() * 31 + Files.size(path);
        } catch (final IOException | RuntimeException e) {
            return Long.MIN_VALUE;
        }
    }

    private Path resolvePath(final String raw) throws HotModException {
        String value = raw.trim();
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            value = value.substring(1, value.length() - 1);
        }
        try {
            Path path = Paths.get(value);
            if (path.isAbsolute()) {
                return path.normalize();
            }
            final Path inMods = modsDirectory().resolve(value);
            if (Files.exists(inMods)) {
                return inMods.normalize();
            }
            return FMLPaths.GAMEDIR.get().resolve(value).normalize();
        } catch (final RuntimeException e) {
            throw new HotModException("Invalid path '" + raw + "'", e);
        }
    }

    private static List<Path> candidates(final Path dir) {
        final List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(path -> !path.getFileName().toString().startsWith("."))
                    .filter(HotModFiles::isHotMod)
                    .sorted()
                    .forEach(out::add);
        } catch (final IOException e) {
            LOGGER.error("Could not scan {}", dir, e);
        }
        return out;
    }

    private static List<Path> order(final Map<Path, HotModDescriptor> descriptors) {
        final Map<String, Path> byId = new HashMap<>();
        for (final Map.Entry<Path, HotModDescriptor> entry : descriptors.entrySet()) {
            byId.putIfAbsent(entry.getValue().id(), entry.getKey());
        }

        final List<Path> ordered = new ArrayList<>();
        final Set<String> done = new HashSet<>();
        final Set<String> stack = new LinkedHashSet<>();

        for (final Path path : descriptors.keySet()) {
            visit(path, descriptors, byId, ordered, done, stack);
        }
        return ordered;
    }

    private static void visit(final Path path, final Map<Path, HotModDescriptor> descriptors,
                              final Map<String, Path> byId, final List<Path> ordered,
                              final Set<String> done, final Set<String> stack) {
        final HotModDescriptor descriptor = descriptors.get(path);
        if (descriptor == null || done.contains(descriptor.id())) {
            return;
        }
        if (!stack.add(descriptor.id())) {
            LOGGER.error("Hot mod dependency cycle involving '{}'", descriptor.id());
            return;
        }

        for (final String dependency : descriptor.requires()) {
            final Path dependencyPath = byId.get(dependency);
            if (dependencyPath != null) {
                visit(dependencyPath, descriptors, byId, ordered, done, stack);
            }
        }

        stack.remove(descriptor.id());
        done.add(descriptor.id());
        ordered.add(path);
    }
}
