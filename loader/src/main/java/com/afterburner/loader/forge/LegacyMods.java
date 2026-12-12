package com.afterburner.loader.forge;

import com.afterburner.loader.Config;
import com.afterburner.loader.legacy.ClassModel;
import com.afterburner.loader.legacy.LegacyJar;
import com.afterburner.loader.legacy.LegacyReport;
import com.afterburner.loader.legacy.Rules;
import com.afterburner.loader.legacy.runtime.LegacyNotices;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

public final class LegacyMods {
    private record Seen(long size, long modified) {
    }

    private static final Map<Path, Seen> HANDLED = new HashMap<>();
    private static final Map<Path, Seen> WAITING = new HashMap<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Afterburner legacy mod translation");
        thread.setDaemon(true);
        return thread;
    });
    private static final class Task {
        private boolean queueing = true;
        private boolean applied;
    }

    private static int inFlight;
    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Runnable> whenApplied = new ArrayList<>();
    private static boolean started;
    private static Rules rules;
    private static ClassModel model;

    static {
        LegacyNotices.chat(message -> ModsFolderWatcher.tell(Component.literal(message).withStyle(ChatFormatting.YELLOW)));
    }

    private LegacyMods() {
    }

    public static Path folder() {
        return FMLPaths.MODSDIR.get().resolve("legacy").toAbsolutePath().normalize();
    }

    private static Path cache() {
        return FMLPaths.GAMEDIR.get().resolve(".afterburner").resolve("legacy-cache");
    }

    public static synchronized void poll() {
        if (!Config.legacyMods) {
            return;
        }
        if (FMLEnvironment.dist.isClient() && !LiveClient.settledForLegacyLoad()) {
            return;
        }
        final Path dir = folder();
        if (!started) {
            try {
                Files.createDirectories(dir);
            } catch (final IOException e) {
                LiveForgeMods.LOGGER.debug("Could not make {}", dir, e);
            }
        }
        final Map<Path, Seen> now = list(dir);
        HANDLED.keySet().retainAll(now.keySet());
        WAITING.keySet().retainAll(now.keySet());
        final List<Path> ready = new ArrayList<>();
        for (final Map.Entry<Path, Seen> entry : now.entrySet()) {
            final Path jar = entry.getKey();
            final Seen seen = entry.getValue();
            if (seen.equals(HANDLED.get(jar))) {
                continue;
            }
            if (!started || seen.equals(WAITING.get(jar))) {
                WAITING.remove(jar);
                HANDLED.put(jar, seen);
                ready.add(jar);
            } else {
                WAITING.put(jar, seen);
            }
        }
        started = true;
        submit(ready);
    }

    public static void loadPendingNow(final Runnable whenDone) {
        if (!Config.legacyMods) {
            whenDone.run();
            return;
        }
        final Runnable callback = () -> LiveClient.execute(() -> {
            try {
                whenDone.run();
            } finally {
                LiveClient.quietHotContent(false);
            }
        });
        final boolean idle;
        synchronized (LegacyMods.class) {
            final Path dir = folder();
            if (!started) {
                try {
                    Files.createDirectories(dir);
                } catch (final IOException e) {
                    LiveForgeMods.LOGGER.debug("Could not make {}", dir, e);
                }
            }
            final Map<Path, Seen> now = list(dir);
            HANDLED.keySet().retainAll(now.keySet());
            WAITING.keySet().retainAll(now.keySet());
            final List<Path> ready = new ArrayList<>();
            for (final Map.Entry<Path, Seen> entry : now.entrySet()) {
                final Path jar = entry.getKey();
                final Seen seen = entry.getValue();
                if (seen.equals(HANDLED.get(jar))) {
                    continue;
                }
                WAITING.remove(jar);
                HANDLED.put(jar, seen);
                ready.add(jar);
            }
            started = true;
            submit(ready);
            idle = allAppliedLocked();
            if (!idle) {
                LiveClient.quietHotContent(true);
                whenApplied.add(callback);
            }
        }
        if (idle) {
            callback.run();
        }
    }

    public static boolean hasPending() {
        if (!Config.legacyMods) {
            return false;
        }
        synchronized (LegacyMods.class) {
            if (inFlight > 0) {
                return true;
            }
            for (final Map.Entry<Path, Seen> entry : list(folder()).entrySet()) {
                if (!entry.getValue().equals(HANDLED.get(entry.getKey()))) {
                    return true;
                }
            }
            return false;
        }
    }

    private static void submit(final List<Path> jars) {
        if (jars.isEmpty()) {
            return;
        }
        if (FMLEnvironment.dist.isClient()) {
            LiveClient.exitWithRenderThread();
        }
        final Task task = new Task();
        TASKS.add(task);
        inFlight++;
        WORKER.execute(() -> {
            final Loads loads;
            try {
                loads = translateAndLoad(jars);
            } catch (final Throwable t) {
                LiveForgeMods.LOGGER.warn("Translating mods/legacy failed", t);
                queued(task, false);
                finishTask(task);
                return;
            }
            queued(task, loads.queued());
            loads.done().whenComplete((ignored, error) -> {
                applied(task);
                finishTask(task);
            });
        });
    }

    private static void queued(final Task task, final boolean loads) {
        final List<Runnable> callbacks;
        synchronized (LegacyMods.class) {
            task.queueing = false;
            task.applied = !loads;
            callbacks = readyLocked();
        }
        callbacks.forEach(Runnable::run);
    }

    public static void loadsApplied() {
        final List<Runnable> callbacks;
        synchronized (LegacyMods.class) {
            for (final Task task : TASKS) {
                if (!task.queueing) {
                    task.applied = true;
                }
            }
            callbacks = readyLocked();
        }
        callbacks.forEach(Runnable::run);
    }

    private static void applied(final Task task) {
        final List<Runnable> callbacks;
        synchronized (LegacyMods.class) {
            task.applied = true;
            callbacks = readyLocked();
        }
        callbacks.forEach(Runnable::run);
    }

    private static List<Runnable> readyLocked() {
        if (!allAppliedLocked()) {
            return List.of();
        }
        final List<Runnable> callbacks = List.copyOf(whenApplied);
        whenApplied.clear();
        return callbacks;
    }

    private static boolean allAppliedLocked() {
        for (final Task task : TASKS) {
            if (!task.applied) {
                return false;
            }
        }
        return true;
    }

    private static void finishTask(final Task task) {
        final List<Runnable> callbacks;
        synchronized (LegacyMods.class) {
            TASKS.remove(task);
            inFlight--;
            callbacks = readyLocked();
        }
        callbacks.forEach(Runnable::run);
    }

    private static Map<Path, Seen> list(final Path dir) {
        final Map<Path, Seen> jars = new LinkedHashMap<>();
        if (!Files.isDirectory(dir)) {
            return jars;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(path -> path.getFileName().toString().endsWith(".jar") && Files.isRegularFile(path)).sorted().forEach(path -> {
                try {
                    jars.put(path.toAbsolutePath().normalize(), new Seen(Files.size(path), Files.getLastModifiedTime(path).toMillis()));
                } catch (final IOException ignored) {
                }
            });
        } catch (final IOException e) {
            LiveForgeMods.LOGGER.debug("Could not list {}", dir, e);
        }
        return jars;
    }

    private record Loads(CompletableFuture<Void> done, boolean queued) {
    }

    private static Loads translateAndLoad(final List<Path> jars) {
        final List<Path> translated = new ArrayList<>();
        final LegacyReport report = new LegacyReport();
        final long start = System.nanoTime();
        try {
            if (rules == null) {
                rules = Rules.bundled(extraRules());
                model = new ClassModel(LegacyMods::gameClass);
                for (final String problem : rules.problems()) {
                    LiveForgeMods.LOGGER.warn("Legacy rules: {}", problem);
                }
            }
            final LegacyJar converter = new LegacyJar(rules, model, report)
                    .removeMembersFor(FMLEnvironment.dist.isClient() ? "DEDICATED_SERVER" : "CLIENT");
            for (final Path jar : jars) {
                try {
                    learn(Files.readAllBytes(jar));
                } catch (final IOException | RuntimeException e) {
                }
            }
            for (final Path jar : jars) {
                if (!LegacyJar.isLegacyForgeMod(jar)) {
                    report.mod(jar.getFileName().toString(), true).problems.add("not a Forge 1.21.x mod: put it into mods/ instead");
                    continue;
                }
                try {
                    final Path target = cache().resolve(converter.cacheName(jar));
                    converter.convert(jar, target);
                    translated.add(target);
                } catch (final IOException | RuntimeException e) {
                    report.mod(jar.getFileName().toString(), true).problems.add("could not translate: " + e);
                    LiveForgeMods.LOGGER.warn("Could not translate {}", jar.getFileName(), e);
                }
            }
            report.fired(converter.translator().fired());
            Files.writeString(folder().resolve("report.txt"), report.text(40), StandardCharsets.UTF_8);
        } catch (final IOException | RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Translating mods/legacy failed", e);
        }
        LiveForgeMods.LOGGER.info("Translated {} of {} jar(s) in mods/legacy in {} ms", translated.size(), jars.size(),
                (System.nanoTime() - start) / 1_000_000);
        LiveForgeMods.LOGGER.info("Loader access transformer {}", accessTransformerApplied() ? "applied"
                : "NOT applied: 1.21 mods that opened game members with their own will fail on them");
        for (final LegacyReport.Mod mod : report.mods()) {
            if (mod.top) {
                LiveForgeMods.LOGGER.info("  {}: {}", mod.file, mod.status);
                ModsFolderWatcher.tell(Component.literal("1.21 mod " + mod.file + ": " + mod.status).withStyle(
                        mod.status.contains("can't load") || !mod.problems.isEmpty() ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            }
        }
        final List<CompletableFuture<Void>> loads = new ArrayList<>();
        for (final Path jar : LiveForgeMods.dependentsFirst(translated)) {
            loads.add(load(jar, translated.stream().filter(other -> !other.equals(jar)).toList()));
        }
        return new Loads(CompletableFuture.allOf(loads.toArray(CompletableFuture[]::new)), !loads.isEmpty());
    }

    private static CompletableFuture<Void> load(final Path jar, final List<Path> companions) {
        final CompletableFuture<Void> done = new CompletableFuture<>();
        LiveForgeMods.load(jar, companions).whenComplete((result, error) -> {
            try {
                if (error == null) {
                    ModsFolderWatcher.tell(Component.literal("Loaded 1.21 mod " + result.name() + " (" + result.summary() + ")")
                            .withStyle(ChatFormatting.GREEN));
                    for (final String warning : result.warnings()) {
                        ModsFolderWatcher.tell(Component.literal(" ! " + warning).withStyle(ChatFormatting.YELLOW));
                    }
                    return;
                }
                final Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
                if (cause instanceof LiveLoadException.AlreadyLoaded) {
                    ModsFolderWatcher.tell(Component.literal("1.21 mod " + jar.getFileName() + ": " + cause.getMessage())
                            .withStyle(ChatFormatting.GRAY));
                    return;
                }
                if (cause instanceof LiveLoadException.NeedsRestart) {
                    ModsFolderWatcher.tell(Component.literal("1.21 mod " + jar.getFileName() + " waits for a restart: " + cause.getMessage())
                            .withStyle(ChatFormatting.YELLOW));
                    return;
                }
                ModsFolderWatcher.tell(Component.literal("Could not load 1.21 mod " + jar.getFileName() + ": " + cause.getMessage())
                        .withStyle(ChatFormatting.RED));
            } finally {
                done.complete(null);
            }
        });
        return done;
    }

    private static void learn(final byte[] jar) throws IOException {
        try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(jar))) {
            for (java.util.zip.ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                final String name = entry.getName();
                if (name.endsWith(".class") && !name.endsWith("module-info.class") && !name.startsWith("META-INF/versions/")) {
                    try {
                        model.addLegacy(zip.readAllBytes(), rules);
                    } catch (final RuntimeException e) {
                    }
                } else if (LegacyJar.isNestedJar(name)) {
                    learn(zip.readAllBytes());
                }
            }
        }
    }

    private static String extraRules() {
        final Path file = folder().resolve("rules.txt");
        try {
            return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
        } catch (final IOException e) {
            LiveForgeMods.LOGGER.warn("Could not read {}", file, e);
            return null;
        }
    }

    private static byte[] gameClass(final String internalName) {
        final String resource = internalName + ".class";
        for (final ClassLoader loader : new ClassLoader[] {GameLayer.gameClassLoader(), LegacyMods.class.getClassLoader(),
                ClassLoader.getSystemClassLoader()}) {
            try (InputStream in = loader.getResourceAsStream(resource)) {
                if (in != null) {
                    return in.readAllBytes();
                }
            } catch (final IOException ignored) {
            }
        }
        if (internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/")) {
            return null;
        }
        try {
            final Class<?> type = Class.forName(internalName.replace('/', '.'), false, GameLayer.gameClassLoader());
            try (InputStream in = type.getResourceAsStream("/" + resource)) {
                return in == null ? null : in.readAllBytes();
            }
        } catch (final ClassNotFoundException | LinkageError | IOException ignored) {
            return null;
        }
    }

    private static boolean accessTransformerApplied() {
        try {
            return java.lang.reflect.Modifier.isPublic(net.minecraft.util.SortedArraySet.class
                    .getDeclaredConstructor(int.class, java.util.Comparator.class).getModifiers());
        } catch (final NoSuchMethodException | RuntimeException e) {
            return false;
        }
    }
}
