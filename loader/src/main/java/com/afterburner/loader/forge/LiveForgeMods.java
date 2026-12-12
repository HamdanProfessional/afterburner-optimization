package com.afterburner.loader.forge;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.ChannelListManager;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LiveForgeMods {
    public static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/LiveMods");

    private static final long PAUSE_WAIT_SECONDS = 30;
    private static final long PAUSE_HOLD_SECONDS = 300;
    private static @Nullable BlockingQueue<Runnable> heldServerTasks;
    private static final Object HELD_LOCK = new Object();

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Afterburner live mod loader");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Result> LOADED = new ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger QUEUED = new java.util.concurrent.atomic.AtomicInteger();
    private static final List<Pending> PENDING = new ArrayList<>();

    private LiveForgeMods() {
    }

    public record Result(String name, Path source, List<String> modIds, Map<Identifier, List<Identifier>> added, List<String> warnings,
            List<Path> included) {
        public String summary() {
            if (added.isEmpty()) {
                return "no registry entries";
            }
            return added.entrySet().stream()
                    .map(entry -> entry.getValue().size() + " " + entry.getKey().getPath())
                    .collect(Collectors.joining(", "));
        }
    }

    public static void init() {
        LiveModFile.clearStaging();
        LivePacks.init();
    }

    public static Collection<Result> loaded() {
        return List.copyOf(new java.util.LinkedHashSet<>(LOADED.values()));
    }

    public static @Nullable Path sourceOf(final String modId) {
        final Result result = LOADED.get(modId);
        return result == null ? null : result.source();
    }

    public static java.util.Set<Path> liveSources() {
        final java.util.Set<Path> sources = new java.util.HashSet<>();
        LOADED.values().forEach(result -> {
            sources.add(result.source());
            sources.addAll(result.included());
        });
        return sources;
    }

    private static final java.util.Set<Path> CLAIMED = ConcurrentHashMap.newKeySet();

    public static void claim(final Path jar) {
        CLAIMED.add(jar.toAbsolutePath().normalize());
    }

    public static boolean isClaimed(final Path jar) {
        return CLAIMED.contains(jar.toAbsolutePath().normalize());
    }

    public static @Nullable Path keepForNextStart(final Result result) throws java.io.IOException {
        for (final Path included : result.included()) {
            keepForNextStart(included);
        }
        return keepForNextStart(result.source());
    }

    private static @Nullable Path keepForNextStart(final Path source) throws java.io.IOException {
        final Path mods = net.minecraftforge.fml.loading.FMLPaths.MODSDIR.get().toAbsolutePath().normalize();
        if (mods.equals(source.getParent())) {
            return null;
        }
        final Path target = mods.resolve(source.getFileName());
        if (java.nio.file.Files.exists(target)) {
            return null;
        }
        claim(target);
        java.nio.file.Files.copy(source, target);
        return target;
    }

    public static List<Path> dependentsFirst(final Collection<Path> jars) {
        return LiveCompanions.dependentsFirst(jars);
    }

    public static boolean isLiveLoaded(final String modId) {
        return LOADED.containsKey(modId);
    }

    static <T> CompletableFuture<T> exclusive(final java.util.concurrent.Callable<T> task) {
        final CompletableFuture<T> result = new CompletableFuture<>();
        WORKER.execute(() -> {
            try {
                result.complete(task.call());
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result;
    }

    static void replaceSource(final java.util.Set<String> modIds, final Path jar) {
        final Result old = LOADED.get(modIds.iterator().next());
        if (old == null) {
            return;
        }
        final Result updated = new Result(old.name(), jar.toAbsolutePath().normalize(), old.modIds(), old.added(), old.warnings(), old.included());
        for (final String id : old.modIds()) {
            LOADED.replace(id, old, updated);
        }
    }

    public static CompletableFuture<Result> load(final Path jar) {
        return load(jar, List.of());
    }

    public static CompletableFuture<Result> load(final Path jar, final Collection<Path> companions) {
        final CompletableFuture<Result> result = new CompletableFuture<>();
        QUEUED.incrementAndGet();
        WORKER.execute(() -> {
            try {
                loadNow(jar, companions, result, 0);
            } catch (final Throwable t) {
                result.completeExceptionally(asLoadException(t));
            } finally {
                if (QUEUED.decrementAndGet() == 0) {
                    awaitReload(reloadPending());
                    if (FMLEnvironment.dist.isClient()) {
                        LiveClient.hideLoading();
                    }
                }
            }
        });
        return result.whenComplete((loaded, error) -> {
            if (error != null && unwrap(error) instanceof LiveLoadException.AlreadyLoaded) {
                LOGGER.debug("Not loading {} live: {}", jar.getFileName(), unwrap(error).getMessage());
            } else if (error != null) {
                LOGGER.warn("Could not load {} live: {}", jar.getFileName(), unwrap(error).getMessage(),
                        unwrap(error) instanceof LiveLoadException e && e.getCause() == null ? null : unwrap(error));
            }
        });
    }

    private static List<Path> loadNow(final Path jar, final Collection<Path> companions, final CompletableFuture<Result> result,
            final int depth) throws Exception {
        LiveModFile file = LiveModFile.read(jar, companions);
        final List<Path> libraries = depth < 8 ? file.separableLibraries() : List.of();
        if (!libraries.isEmpty()) {
            final List<Path> first = new ArrayList<>();
            for (final Path library : libraries) {
                final CompletableFuture<Result> loaded = new CompletableFuture<>();
                try {
                    first.addAll(loadNow(library, libraries, loaded, depth + 1));
                } catch (final LiveLoadException.AlreadyLoaded e) {
                    continue;
                } catch (final Throwable t) {
                    loaded.completeExceptionally(asLoadException(t));
                }
                if (loaded.isCompletedExceptionally()) {
                    final Throwable error = unwrap(loaded.exceptionNow());
                    throw new LiveLoadException("Could not load " + library.getFileName() + ", which it needs: " + error.getMessage(), error);
                }
            }
            file = LiveModFile.read(jar, companions);
            first.removeAll(file.included);
            file.included.addAll(0, first);
        }
        file.included.forEach(LiveForgeMods::claim);
        if (file.isLanguageProvider()) {
            result.complete(LiveLanguages.register(file));
        } else {
            LOGGER.info("Loading {} into the running game ({})", file.displayName(), String.join(", ", file.modIds()));
            if (FMLEnvironment.dist.isClient()) {
                LiveClient.showLoading(file.displayName());
            }
            final CompletableFuture<Void> applied = new CompletableFuture<>();
            runInGame(new LiveModLoad(file), result, applied);
            applied.get(PAUSE_HOLD_SECONDS + PAUSE_WAIT_SECONDS + 60, TimeUnit.SECONDS);
        }
        final List<Path> covered = new ArrayList<>();
        covered.add(jar);
        covered.addAll(file.included);
        return covered;
    }

    private record Pending(LiveModLoad load, CompletableFuture<Result> result) {
    }

    private static void runInGame(final LiveModLoad load, final CompletableFuture<Result> result, final CompletableFuture<Void> applied) {
        if (FMLEnvironment.dist.isClient()) {
            LiveClient.execute(() -> {
                try {
                    onClientThread(load, result);
                } finally {
                    applied.complete(null);
                }
            });
            return;
        }
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            throw new LiveLoadException("The server isn't running yet");
        }
        server.execute(() -> {
            try {
                apply(load, server, result);
            } finally {
                applied.complete(null);
            }
        });
    }

    private static void onClientThread(final LiveModLoad load, final CompletableFuture<Result> result) {
        final MinecraftServer server = LiveClient.integratedServer();
        final CountDownLatch paused = new CountDownLatch(1);
        final CountDownLatch resume = new CountDownLatch(1);
        final boolean holdServer = server != null && server.isRunning() && !server.isSameThread();
        final Thread loader = Thread.currentThread();
        try {
            if (holdServer) {
                server.execute(() -> {
                    final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
                    synchronized (HELD_LOCK) {
                        heldServerTasks = tasks;
                    }
                    paused.countDown();
                    try {
                        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(PAUSE_HOLD_SECONDS);
                        while (resume.getCount() > 0) {
                            final long left = deadline - System.nanoTime();
                            if (left <= 0) {
                                LOGGER.error("Live mod load took over {}s; the world resumed before it finished. The load was at:{}",
                                        PAUSE_HOLD_SECONDS, stackOf(loader));
                                break;
                            }
                            final Runnable task = tasks.poll(Math.min(left, TimeUnit.MILLISECONDS.toNanos(20)), TimeUnit.NANOSECONDS);
                            if (task != null) {
                                task.run();
                            }
                        }
                    } catch (final InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        synchronized (HELD_LOCK) {
                            heldServerTasks = null;
                        }
                        for (Runnable task = tasks.poll(); task != null; task = tasks.poll()) {
                            task.run();
                        }
                    }
                });
                if (!paused.await(PAUSE_WAIT_SECONDS, TimeUnit.SECONDS)) {
                    result.completeExceptionally(new LiveLoadException("The world did not pause within " + PAUSE_WAIT_SECONDS + "s; try again"));
                    return;
                }
            }
            apply(load, server, result);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            result.completeExceptionally(new LiveLoadException("Interrupted"));
        } finally {
            resume.countDown();
        }
    }

    static void onServerThread(final @Nullable MinecraftServer server, final Runnable task) {
        if (server == null || server.isSameThread()) {
            task.run();
            return;
        }
        final CompletableFuture<Void> done = new CompletableFuture<>();
        final Thread[] runner = new Thread[1];
        final Runnable wrapped = () -> {
            runner[0] = Thread.currentThread();
            try {
                task.run();
                done.complete(null);
            } catch (final Throwable t) {
                done.completeExceptionally(t);
            }
        };
        final boolean queued;
        synchronized (HELD_LOCK) {
            queued = heldServerTasks != null && heldServerTasks.add(wrapped);
        }
        if (!queued) {
            server.execute(wrapped);
        }
        try {
            done.get(PAUSE_HOLD_SECONDS, TimeUnit.SECONDS);
        } catch (final java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(e.getCause());
        } catch (final java.util.concurrent.TimeoutException e) {
            final Thread thread = runner[0];
            LOGGER.error("Work on the server thread took over {}s. It was at:{}", PAUSE_HOLD_SECONDS, thread == null ? " (not started)" : stackOf(thread));
            throw new IllegalStateException("The server thread did not finish within " + PAUSE_HOLD_SECONDS + "s");
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted");
        }
    }

    private static String stackOf(final Thread thread) {
        final StringBuilder text = new StringBuilder();
        for (final StackTraceElement element : thread.getStackTrace()) {
            text.append(System.lineSeparator()).append("	at ").append(element);
        }
        return text.toString();
    }

    private static void apply(final LiveModLoad load, final @Nullable MinecraftServer server, final CompletableFuture<Result> result) {
        final long start = System.nanoTime();
        final boolean client = FMLEnvironment.dist.isClient();
        if (client) {
            LiveNetwork.hold();
        }
        try {
            load.apply(server);
            if (load.paletteGrew) {
                replacePaletteFactories(server);
            }
            LivePacks.add(load.file.mods);
            Map<Identifier, List<Identifier>> added = load.added;
            if (server != null) {
                final LiveDynamicRegistries.Outcome dynamic = loadDynamic(load, server);
                if (!dynamic.added().isEmpty()) {
                    added = new LinkedHashMap<>(load.added);
                    dynamic.added().forEach(added::putIfAbsent);
                }
                if (dynamic.replaced() > 0) {
                    LOGGER.info("{} replaced {} data pack registry entries", load.file.displayName(), dynamic.replaced());
                }
                load.warnings.addAll(dynamic.warnings());
            }
            final Result loaded = new Result(load.file.displayName(), load.file.source.toAbsolutePath().normalize(),
                    List.copyOf(load.file.modIds()), added, load.warnings,
                    load.file.included.stream().map(path -> path.toAbsolutePath().normalize()).toList());
            for (final String id : loaded.modIds()) {
                LOADED.put(id, loaded);
            }
            if (server != null) {
                load.holdWorldTicks();
            }
            synchronized (PENDING) {
                PENDING.add(new Pending(load, result));
            }
        } catch (final Throwable t) {
            result.completeExceptionally(asLoadException(t));
        } finally {
            if (client) {
                LiveNetwork.release();
            }
            load.lap("after");
            LOGGER.info("{}: the game thread was held {} ms ({})", load.file.displayName(),
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), load.phases());
        }
    }

    private static LiveDynamicRegistries.Outcome loadDynamic(final LiveModLoad load, final MinecraftServer server) {
        final PackRepository repository = server.getPackRepository();
        LivePacks.ensureSource(repository, true);
        final List<String> found = LivePacks.newPacks(repository, server);
        if (!found.isEmpty()) {
            LOGGER.info("{} supplies the data packs {}; they load with it", load.file.displayName(), found);
            load.addedPacks.addAll(found);
        }
        try (CloseableResourceManager resources = LivePacks.openServerData(repository, load.addedPacks)) {
            return LiveDynamicRegistries.load(server, resources, new HashSet<>(packIds(load)),
                    FMLEnvironment.dist.isClient() ? LiveClient.clientRegistries() : null);
        } catch (final RuntimeException | LinkageError e) {
            LOGGER.error("Loading the data pack registry entries of {} failed", load.file.displayName(), e);
            load.warnings.add("Its enchantments, trims, structures and other data pack registry entries did not load: "
                    + LiveModLoad.rootMessage(e));
            return LiveDynamicRegistries.Outcome.NONE;
        }
    }

    private static void awaitReload(final CompletableFuture<Void> reload) {
        try {
            reload.get(PAUSE_HOLD_SECONDS, TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (final Exception e) {
            LOGGER.warn("Waiting for the data and resource reload failed", e);
        }
    }

    private static CompletableFuture<Void> reloadPending() {
        final List<Pending> batch;
        synchronized (PENDING) {
            batch = List.copyOf(PENDING);
            PENDING.clear();
        }
        if (batch.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        final CompletableFuture<Void> done = new CompletableFuture<>();
        final List<String> packIds = batch.stream().flatMap(pending -> packIds(pending.load()).stream()).toList();
        final List<String> warnings = new java.util.concurrent.CopyOnWriteArrayList<>();
        final Map<String, String> dataFailures = new ConcurrentHashMap<>();
        final List<ResourceKey<Level>> createdLevels = new java.util.concurrent.CopyOnWriteArrayList<>();
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        final CompletableFuture<Void> data = new CompletableFuture<>();
        if (server != null && server.isRunning()) {
            server.execute(() -> {
                try {
                    reloadServerData(packIds, server, warnings, dataFailures, createdLevels);
                    data.complete(null);
                } catch (final Throwable t) {
                    data.completeExceptionally(t);
                }
            });
        } else {
            data.complete(null);
        }
        done.whenComplete((ignored, error) -> batch.forEach(pending -> pending.load().releaseWorldTicks()));
        final Runnable addFailures = () -> batch.forEach(pending -> packIds(pending.load()).forEach(id -> {
            final String failure = dataFailures.get(id);
            if (failure != null) {
                pending.load().warnings.add("Its recipes, loot tables, advancements and tags did not load: " + failure);
            }
        }));
        if (!FMLEnvironment.dist.isClient()) {
            data.whenComplete((ignored, error) -> replayWorld(server, batch, createdLevels).whenComplete((replayed, replayError) -> {
                addFailures.run();
                finish(batch, warnings, error, done);
            }));
            return done;
        }
        final CompletableFuture<Void> resources = new CompletableFuture<>();
        LiveClient.execute(() -> {
            try {
                LiveClient.announceChannels();
                LiveClient.invalidateCreativeTabs();
                LiveClient.reloadResources(packIds).whenComplete((reloaded, error) -> {
                    if (error == null) {
                        resources.complete(null);
                    } else {
                        resources.completeExceptionally(error);
                    }
                });
            } catch (final Throwable t) {
                resources.completeExceptionally(t);
            }
        });
        CompletableFuture.allOf(data, resources).whenComplete((ignored, unused) -> LiveClient.execute(() -> {
            Throwable error = data.isCompletedExceptionally() ? data.exceptionNow() : resources.isCompletedExceptionally() ? resources.exceptionNow() : null;
            try {
                addFailures.run();
                LiveClient.addLevels(createdLevels);
                LiveClient.invalidateCreativeTabs();
                batch.forEach(pending -> pending.load().replayClientJoin());
            } catch (final Throwable t) {
                error = error != null ? error : t;
            } finally {
                final Throwable reloadError = error;
                replayWorld(server, batch, createdLevels).whenComplete((replayed, replayError) -> finish(batch, warnings, reloadError, done));
            }
        }));
        return done;
    }

    private static CompletableFuture<Void> replayWorld(final @Nullable MinecraftServer server, final List<Pending> batch,
            final List<ResourceKey<Level>> createdLevels) {
        final CompletableFuture<Void> replayed = new CompletableFuture<>();
        if (server == null || !server.isRunning()) {
            batch.forEach(pending -> pending.load().releaseWorldTicks());
            replayed.complete(null);
            return replayed;
        }
        server.execute(() -> {
            try {
                for (final Pending pending : batch) {
                    LiveWorldEvents.replay(server, pending.load(), createdLevels);
                }
            } catch (final Throwable t) {
                LOGGER.warn("Replaying the world to live-loaded mods failed", t);
            } finally {
                batch.forEach(pending -> pending.load().releaseWorldTicks());
                replayed.complete(null);
            }
        });
        return replayed;
    }

    private static void finish(final List<Pending> batch, final List<String> warnings, final @Nullable Throwable reloadError,
            final CompletableFuture<Void> done) {
        try {
            completeAll(batch, warnings, reloadError);
        } finally {
            done.complete(null);
        }
    }

    private static void completeAll(final List<Pending> batch, final List<String> warnings, final @Nullable Throwable reloadError) {
        if (reloadError != null) {
            LOGGER.error("Reloading data and resources for live-loaded mods failed", reloadError);
        }
        for (final Pending pending : batch) {
            final Result loaded = LOADED.get(pending.load().file.modIds().getFirst());
            for (final String warning : warnings) {
                if (!loaded.warnings().contains(warning)) {
                    loaded.warnings().add(warning);
                }
            }
            if (reloadError != null) {
                loaded.warnings().add("Reloading data and resources failed: " + LiveModLoad.rootMessage(reloadError));
            }
            LOGGER.info("Loaded {} live: {}", loaded.name(), loaded.summary());
            for (final String warning : loaded.warnings()) {
                LOGGER.warn("{}: {}", loaded.name(), warning);
            }
            pending.result().complete(loaded);
        }
    }

    private static void reloadServerData(final List<String> packIds, final MinecraftServer server, final List<String> warnings,
            final Map<String, String> dataFailures, final List<ResourceKey<Level>> createdLevels) {
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            ChannelListManager.addChannels(player.connection.getConnection());
            if (!player.connection.getConnection().isMemoryConnection()) {
                final String warning = "Players already connected from other computers must rejoin, with the mod installed, to see its content";
                if (!warnings.contains(warning)) {
                    warnings.add(warning);
                }
            }
        }
        final PackRepository repository = server.getPackRepository();
        LivePacks.ensureSource(repository, true);
        repository.reload();
        final List<String> base = new ArrayList<>(repository.getSelectedIds());
        base.removeAll(packIds);
        final List<String> added = packIds.stream().filter(repository.getAvailableIds()::contains).distinct().toList();
        Throwable error = reloadLeavingOut(server, LivePacks.insertAfterMods(base, added), added, warnings);
        if (error != null && !added.isEmpty()) {
            LOGGER.warn("Reloading data with all new mods failed; trying them one at a time", error);
            LivePacks.holdBack(repository, added, true);
            final List<String> kept = new ArrayList<>();
            for (final String id : added) {
                LivePacks.holdBack(repository, List.of(id), false);
                final List<String> trial = new ArrayList<>(kept);
                trial.add(id);
                final Throwable failure = reloadLeavingOut(server, LivePacks.insertAfterMods(base, trial), List.of(id), warnings);
                if (failure == null) {
                    kept.add(id);
                } else {
                    LivePacks.holdBack(repository, List.of(id), true);
                    LOGGER.warn("Data of {} failed to load", id, failure);
                    dataFailures.put(id, LiveModLoad.rootMessage(failure));
                }
            }
            error = kept.isEmpty() ? reload(server, base, warnings) : null;
        }
        createdLevels.addAll(LiveDynamicRegistries.afterReload(server, warnings));
        if (error != null) {
            throw Access.rethrow(error);
        }
    }

    private static @Nullable Throwable reloadLeavingOut(final MinecraftServer server, final List<String> packs,
            final List<String> added, final List<String> warnings) {
        final Map<String, String> leftOut = new LinkedHashMap<>();
        try {
            for (int round = 0; ; round++) {
                LiveDataErrors.listen();
                Map<ResourceKey<?>, Exception> failed = Map.of();
                final Throwable error;
                try {
                    error = reload(server, packs, warnings);
                } finally {
                    failed = LiveDataErrors.stop();
                }
                if (error == null || failed.isEmpty() || round == 7) {
                    return error;
                }
                boolean hid = false;
                for (final Map.Entry<ResourceKey<?>, Exception> entry : failed.entrySet()) {
                    if (LivePacks.hide(server.getPackRepository(), added, entry.getKey()) != null) {
                        hid = true;
                        leftOut.put(entry.getKey().registry().getPath() + " " + entry.getKey().identifier(),
                                LiveModLoad.rootMessage(entry.getValue()));
                    }
                    for (final String referrer : LivePacks.hideReferrers(server.getPackRepository(), added, entry.getKey(),
                            entry.getValue())) {
                        hid = true;
                        leftOut.put(referrer, "refers to " + entry.getKey().identifier().getPath() + " entries left out");
                    }
                }
                if (!hid) {
                    return error;
                }
                LOGGER.info("Reloading data again without {} entries the game can't read", leftOut.size());
            }
        } finally {
            if (!leftOut.isEmpty()) {
                leftOut.forEach((entry, why) -> LOGGER.warn("Left out data pack entry {} ({})", entry, why));
                final List<String> names = List.copyOf(leftOut.keySet());
                final int shown = Math.min(names.size(), 3);
                final String warning = "Left out " + names.size() + " data " + (names.size() == 1 ? "entry" : "entries")
                        + " the game can't read: " + String.join(", ", names.subList(0, shown))
                        + (names.size() > shown ? " and " + (names.size() - shown) + " more (see the log)" : "");
                if (!warnings.contains(warning)) {
                    warnings.add(warning);
                }
            }
        }
    }

    private static @Nullable Throwable reload(final MinecraftServer server, final List<String> packs, final List<String> warnings) {
        final Object resourcesBefore = Access.get(server, MinecraftServer.class, "resources");
        Throwable error;
        try {
            server.reloadResources(packs).get(PAUSE_HOLD_SECONDS, TimeUnit.SECONDS);
            return null;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return e;
        } catch (final java.util.concurrent.ExecutionException e) {
            error = e.getCause() != null ? e.getCause() : e;
        } catch (final java.util.concurrent.TimeoutException | RuntimeException e) {
            error = e;
        }
        if (Access.get(server, MinecraftServer.class, "resources") != resourcesBefore) {
            LOGGER.warn("The data reloaded, but finishing the reload failed", error);
            final String warning = "Finishing the data reload failed: " + LiveModLoad.rootMessage(error);
            if (!warnings.contains(warning)) {
                warnings.add(warning);
            }
            return null;
        }
        return error;
    }

    private static void replacePaletteFactories(final @Nullable MinecraftServer server) {
        final Field factory = Access.field(Level.class, "palettedContainerFactory");
        if (server != null) {
            for (final ServerLevel level : server.getAllLevels()) {
                Access.set(factory, level, PalettedContainerFactory.create(level.registryAccess()));
            }
        }
        if (FMLEnvironment.dist.isClient()) {
            final Level level = LiveClient.clientLevel();
            if (level != null) {
                Access.set(factory, level, PalettedContainerFactory.create(level.registryAccess()));
            }
        }
    }

    private static List<String> packIds(final LiveModLoad load) {
        final List<String> ids = new ArrayList<>(load.file.mods.stream().map(LivePacks::packId).toList());
        ids.addAll(load.addedPacks);
        return ids;
    }

    private static Throwable unwrap(final Throwable error) {
        Throwable current = error;
        while ((current instanceof java.util.concurrent.CompletionException
                || current instanceof java.util.concurrent.ExecutionException) && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static LiveLoadException asLoadException(final Throwable error) {
        final Throwable cause = unwrap(error);
        if (cause instanceof LiveLoadException e) {
            return e;
        }
        if (cause instanceof java.util.concurrent.TimeoutException) {
            return new LiveLoadException("Loading took too long", cause);
        }
        return new LiveLoadException("Loading failed: " + LiveModLoad.rootMessage(cause), cause);
    }
}
