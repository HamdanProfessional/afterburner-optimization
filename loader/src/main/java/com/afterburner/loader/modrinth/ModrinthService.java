package com.afterburner.loader.modrinth;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.hot.HotModContainer;
import com.afterburner.loader.hot.HotModException;
import com.afterburner.loader.hot.HotModManager;
import com.afterburner.loader.forge.LiveForgeMods;
import com.afterburner.loader.forge.LiveUpdate;
import com.afterburner.loader.forge.LiveLoadException;
import com.afterburner.loader.modrinth.ModrinthApi.Dependency;
import com.afterburner.loader.modrinth.ModrinthApi.ModrinthException;
import com.afterburner.loader.modrinth.ModrinthApi.Project;
import com.afterburner.loader.modrinth.ModrinthApi.SearchHit;
import com.afterburner.loader.modrinth.ModrinthApi.SearchPage;
import com.afterburner.loader.pack.GlobalDatapacks;
import com.afterburner.loader.modrinth.ModrinthApi.Version;
import com.afterburner.loader.modrinth.ModrinthApi.VersionFile;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModFileInfo;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ModrinthService {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final ModrinthService INSTANCE = new ModrinthService();
    private static final String COMMAND = "/afterburner modrinth ";
    private static final int SEARCH_RESULTS = 8;

    public interface Feedback {
        void info(Component message);

        void error(Component message);

        default void restartDue(final Component message) {
            info(message);
        }
    }

    private enum Folder {
        MODS("mods"), HOTMODS("mods"), DATAPACKS("datapacks");

        final String label;

        Folder(final String label) {
            this.label = label;
        }
    }

    private record Installed(Path path, Folder folder, String sha1, @Nullable Version version) {
        @Nullable String projectId() {
            return version == null ? null : version.projectId();
        }
    }

    private record Hashed(long size, long modified, String sha1) {}

    private record Step(Project project, Version version, VersionFile file, @Nullable Installed replacing, boolean root) {}

    private static final class Plan {
        final List<Step> steps = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        final Set<String> optional = new LinkedHashSet<>();
        final List<String> notes = new ArrayList<>();
        final Map<String, Path> ready = new HashMap<>();
        final Set<String> provided = new HashSet<>();
        final Set<String> lookedUp = new HashSet<>();
    }

    public record ServerMod(String modId, String name, @Nullable String version) {
        public String label() {
            return version == null || version.isBlank() ? name : name + " " + version;
        }
    }

    public record ServerInstall(List<String> installed, List<String> notFound, boolean restart) {
        public boolean canJoin() {
            return notFound.isEmpty() && !restart;
        }
    }

    private record Match(Project project, Version version, VersionFile file, Path jar, List<String> modIds) {}

    private enum Kind { HOT_MOD, FORGE_MOD, NOT_FORGE }

    private record JarInfo(Kind kind, List<String> modIds, List<String> requires, String loaders) {}

    private static final Set<String> PLATFORM_IDS = Set.of("forge", "minecraft", "fml", "javafml", "lowcodefml", "mclanguage");

    public record InstalledMod(@Nullable String projectId, @Nullable String slug, String title, @Nullable String version,
                               String folder, String fileName, boolean active, @Nullable String update) {
        public boolean fromModrinth() {
            return projectId != null;
        }
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Afterburner Modrinth");
        thread.setDaemon(true);
        return thread;
    });
    private final ExecutorService reader = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "Afterburner Modrinth Search");
        thread.setDaemon(true);
        return thread;
    });
    private final java.util.concurrent.atomic.AtomicInteger jobs = new java.util.concurrent.atomic.AtomicInteger();
    private final Set<Path> changedMods = ConcurrentHashMap.newKeySet();
    private final Map<Path, Hashed> hashes = new ConcurrentHashMap<>();
    private final Map<String, Optional<Version>> versionsByHash = new ConcurrentHashMap<>();
    private final Map<String, Project> projects = new ConcurrentHashMap<>();
    private volatile @Nullable ModrinthApi api;
    private volatile List<String> searchSlugs = List.of();
    private volatile List<String> installedSlugs = List.of();
    private boolean helperStarted;

    private ModrinthService() {}

    public static ModrinthService get() {
        return INSTANCE;
    }

    private ModrinthApi api() {
        ModrinthApi current = api;
        if (current == null) {
            current = new ModrinthApi();
            api = current;
        }
        return current;
    }

    public List<String> searchSuggestions() {
        return searchSlugs;
    }

    public List<String> installedSuggestions() {
        return installedSlugs;
    }

    public static String gameVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    public boolean busy() {
        return jobs.get() > 0;
    }

    public boolean restartNeeded() {
        return !changedMods.isEmpty();
    }

    private void noteModChange(final Path jar) {
        final Path path = norm(jar);
        boolean present = Files.exists(path);
        try {
            present &= !pendingDeletes().contains(path);
        } catch (final IOException e) {
            LOGGER.debug("Could not read the pending deletes", e);
        }
        if (present != loadedModFiles().contains(path)) {
            changedMods.add(path);
        } else {
            changedMods.remove(path);
        }
    }

    public CompletableFuture<SearchPage> find(final String query, final ModrinthApi.Filters filters, final int offset,
                                              final int limit) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return api().search(query.trim(), gameVersion(), offset, limit, filters);
            } catch (final IOException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, reader);
    }

    public CompletableFuture<List<InstalledMod>> installedMods(final boolean checkUpdates) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final List<Installed> installed = scanInstalled();
                final Map<String, Version> latest = checkUpdates
                        ? latestVersions(installed.stream().filter(i -> i.version() != null).toList(), gameVersion())
                        : Map.of();
                final Set<Path> loaded = loadedModFiles();
                final Set<Path> hotLoaded = new HashSet<>();
                for (final HotModContainer container : HotModManager.get().snapshot()) {
                    hotLoaded.add(norm(container.source()));
                }
                final List<InstalledMod> mods = new ArrayList<>();
                for (final Installed inst : installed) {
                    final boolean active = inst.folder() == Folder.DATAPACKS
                            || (inst.folder() == Folder.HOTMODS ? hotLoaded : loaded).contains(norm(inst.path()));
                    final Project project = inst.projectId() == null ? null : projects.get(inst.projectId());
                    final Version newest = latest.get(inst.sha1());
                    final String update = newest != null && inst.version() != null
                            && !newest.id().equals(inst.version().id()) && newer(newest, inst.version())
                            ? newest.versionNumber() : null;
                    mods.add(new InstalledMod(inst.projectId(), project == null ? null : project.slug(),
                            title(inst.projectId(), inst.path()), inst.version() == null ? null : inst.version().versionNumber(),
                            inst.folder().label, inst.path().getFileName().toString(), active, update));
                }
                mods.sort(Comparator.comparing((InstalledMod m) -> !m.fromModrinth())
                        .thenComparing(m -> m.title().toLowerCase(Locale.ROOT)));
                return mods;
            } catch (final IOException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, reader);
    }

    public CompletableFuture<Void> search(final String query, final Feedback out) {
        return submit(out, () -> {
            final String game = gameVersion();
            final List<SearchHit> hits = api().search(query, game, 0, SEARCH_RESULTS, ModrinthApi.Filters.DEFAULT).hits();
            if (hits.isEmpty()) {
                out.info(Component.literal("No Forge mods or datapacks for Minecraft " + game + " on Modrinth match '" + query + "'"));
                return;
            }
            searchSlugs = hits.stream().map(SearchHit::slug).toList();
            out.info(Component.literal("Modrinth, Forge mods and datapacks for Minecraft " + game + " (click one to install it):")
                    .withStyle(ChatFormatting.GOLD));
            for (final SearchHit hit : hits) {
                final String description = hit.description() == null ? "" : hit.description();
                final MutableComponent hover = Component.literal(hit.title()).withStyle(ChatFormatting.BOLD)
                        .append(Component.literal("\n" + description).withStyle(ChatFormatting.RESET))
                        .append(Component.literal("\nBy " + hit.author() + ", " + count(hit.downloads()) + " downloads"
                                + "\nClient: " + hit.clientSide() + ", server: " + hit.serverSide()
                                + "\nClick to fill in: " + COMMAND + "install " + hit.slug()).withStyle(ChatFormatting.GRAY));
                out.info(Component.empty()
                        .append(Component.literal(hit.title()).withStyle(ChatFormatting.GREEN))
                        .append(Component.literal(" " + hit.slug()).withStyle(ChatFormatting.DARK_GRAY))
                        .append(hit.isDatapack() ? Component.literal(hit.isMod() ? " [mod + datapack]" : " [datapack]")
                                .withStyle(ChatFormatting.DARK_GREEN) : Component.empty())
                        .append(Component.literal(" " + count(hit.downloads()) + " - " + shorten(description, 70))
                                .withStyle(ChatFormatting.GRAY))
                        .withStyle(style -> style
                                .withClickEvent(new ClickEvent.SuggestCommand(COMMAND + "install " + hit.slug()))
                                .withHoverEvent(new HoverEvent.ShowText(hover))));
            }
        });
    }

    public CompletableFuture<Void> install(final String query, final @Nullable String versionArg, final Feedback out) {
        return submit(out, () -> {
            final String game = gameVersion();
            final Project root = api().project(query);
            if (root == null) {
                throw new ModrinthException("Modrinth has no project '" + query + "'. Look for it with " + COMMAND
                        + "search " + query);
            }
            remember(root);
            if (!"mod".equals(root.projectType()) && !ModrinthApi.DATAPACK_LOADER.equals(root.projectType())) {
                throw new ModrinthException(root.title() + " is a " + root.projectType() + "; only mods and datapacks install from here");
            }
            final List<Installed> installed = scanInstalled();
            final Map<String, Installed> byProject = byProject(installed);
            final Installed current = byProject.get(root.id());
            if (current != null && versionArg == null) {
                out.info(Component.literal(root.title() + " " + current.version().versionNumber() + " is already installed ("
                        + current.folder().label + "/" + current.path().getFileName() + "). For a newer version use "
                        + COMMAND + "update " + root.slug()));
                return;
            }
            final Plan plan = new Plan();
            resolve(root, null, versionArg, true, byProject, plan, game, root.title());
            apply(plan, out);
        });
    }

    public CompletableFuture<ServerInstall> installServerMods(final List<ServerMod> mods, final Feedback out) {
        jobs.incrementAndGet();
        return CompletableFuture.supplyAsync(() -> {
            try {
                return doInstallServerMods(mods, out);
            } catch (final Exception e) {
                throw new java.util.concurrent.CompletionException(e);
            } finally {
                jobs.decrementAndGet();
            }
        }, worker);
    }

    private ServerInstall doInstallServerMods(final List<ServerMod> mods, final Feedback out) throws Exception {
        final String game = gameVersion();
        final Path staging = dataDir().resolve("downloads");
        Files.createDirectories(staging);
        final Map<String, Installed> byProject = byProject(scanInstalled());
        final Plan plan = new Plan();
        final List<String> installed = new ArrayList<>();
        final List<String> notFound = new ArrayList<>();
        final Set<String> covered = new HashSet<>();
        boolean restart = false;
        try {
            for (final ServerMod mod : mods) {
                if (covered.contains(mod.modId()) || ModList.isLoaded(mod.modId()) || LiveForgeMods.isLiveLoaded(mod.modId())) {
                    continue;
                }
                out.info(Component.literal("Looking for " + mod.label() + " on Modrinth").withStyle(ChatFormatting.GRAY));
                final Match match = findServerMod(mod, game, staging);
                if (match == null) {
                    notFound.add(mod.label());
                    out.error(Component.literal("Modrinth has no Forge " + game + " build of " + mod.label()));
                    continue;
                }
                covered.addAll(match.modIds());
                final Installed present = byProject.get(match.project().id());
                if (present != null) {
                    Files.deleteIfExists(match.jar());
                    out.info(Component.literal(match.project().title() + " is already in " + present.folder().label + "/"
                            + present.path().getFileName() + " and runs after a restart").withStyle(ChatFormatting.YELLOW));
                    restart = true;
                    continue;
                }
                plan.ready.put(match.file().url(), match.jar());
                resolve(match.project(), match.version(), null, true, byProject, plan, game, match.project().title());
                installed.add(match.project().title() + " " + match.version().versionNumber());
            }
            if (!plan.steps.isEmpty()) {
                restart |= apply(plan, out);
            }
        } finally {
            for (final Path left : plan.ready.values()) {
                Files.deleteIfExists(left);
            }
        }
        return new ServerInstall(installed, notFound, restart);
    }

    private @Nullable Match findServerMod(final ServerMod mod, final String game, final Path staging) throws IOException {
        final Map<String, Project> candidates = new LinkedHashMap<>();
        final Project direct = api().project(mod.modId());
        if (direct != null && "mod".equals(direct.projectType())) {
            remember(direct);
            candidates.put(direct.id(), direct);
        }
        final Set<String> queries = new LinkedHashSet<>(List.of(mod.name(), mod.modId()));
        for (final String query : queries) {
            if (query.isBlank()) {
                continue;
            }
            for (final SearchHit hit : api().search(query, game, 5)) {
                if (candidates.size() >= 6) {
                    break;
                }
                if (!candidates.containsKey(hit.projectId())) {
                    final Project project = projectFor(hit.projectId());
                    if (project != null && "mod".equals(project.projectType())) {
                        candidates.put(project.id(), project);
                    }
                }
            }
        }
        for (final Project project : candidates.values()) {
            final List<Version> versions = api().versions(project.id(), game);
            final Version version = serverVersion(versions, mod.version());
            final VersionFile file = version == null ? null : version.mainFile();
            if (file == null) {
                continue;
            }
            final Path part = staging.resolve(UUID.randomUUID() + ".part");
            api().download(file, part);
            final JarInfo info = inspect(part);
            if (info.kind() == Kind.FORGE_MOD && info.modIds().contains(mod.modId())) {
                return new Match(project, version, file, part, info.modIds());
            }
            Files.deleteIfExists(part);
        }
        return null;
    }

    private static @Nullable Version serverVersion(final List<Version> versions, final @Nullable String wanted) {
        if (wanted != null && !wanted.isBlank() && !wanted.contains("$") && !wanted.startsWith("0.0NONE")) {
            for (final Version version : versions) {
                if (version.versionNumber().equalsIgnoreCase(wanted)) {
                    return version;
                }
            }
            final String lower = wanted.toLowerCase(Locale.ROOT);
            for (final Version version : versions) {
                if (version.versionNumber().toLowerCase(Locale.ROOT).contains(lower)) {
                    return version;
                }
            }
        }
        return pick(versions);
    }

    public CompletableFuture<Void> update(final @Nullable String query, final boolean install, final Feedback out) {
        return submit(out, () -> {
            final String game = gameVersion();
            final List<Installed> everything = scanInstalled();
            final Map<String, Installed> byProject = byProject(everything);
            List<Installed> installed = everything.stream().filter(i -> i.version() != null).toList();
            if (query != null) {
                final Project project = findInstalledProject(query, installed);
                installed = installed.stream().filter(i -> project.id().equals(i.projectId())).toList();
                if (installed.isEmpty()) {
                    throw new ModrinthException(project.title() + " is not installed");
                }
            }
            if (installed.isEmpty()) {
                out.info(Component.literal("No installed mods or datapacks came from Modrinth"));
                return;
            }
            final Map<String, Version> latest = latestVersions(installed, game);
            fetchProjects(installed.stream().map(Installed::projectId).toList());
            final Plan plan = new Plan();
            int upToDate = 0;
            for (final Installed inst : installed) {
                final Version newest = latest.get(inst.sha1());
                if (newest == null || newest.id().equals(inst.version().id()) || !newer(newest, inst.version())) {
                    upToDate++;
                    continue;
                }
                final Project project = projects.get(inst.projectId());
                if (project == null || plan.seen.contains(project.id())) {
                    continue;
                }
                final int mark = plan.steps.size();
                try {
                    resolve(project, newest, null, true, byProject, plan, game, project.title());
                } catch (final ModrinthException e) {
                    plan.steps.subList(mark, plan.steps.size()).clear();
                    plan.notes.add("Skipped " + project.title() + ": " + e.getMessage());
                }
            }
            if (plan.steps.isEmpty()) {
                final Installed only = installed.getFirst();
                out.info(Component.literal(query == null
                        ? "All " + upToDate + " mods from Modrinth are up to date"
                        : title(only.projectId(), only.path()) + " " + only.version().versionNumber() + " is up to date"));
                for (final String note : plan.notes) {
                    out.info(Component.literal(note).withStyle(ChatFormatting.YELLOW));
                }
                return;
            }
            if (!install) {
                out.info(Component.literal(plan.steps.size() + (plan.steps.size() == 1 ? " update" : " updates")
                        + " on Modrinth (click one to install it):").withStyle(ChatFormatting.GOLD));
                for (final Step step : plan.steps) {
                    final String change = step.replacing() == null || step.replacing().version() == null
                            ? " " + step.version().versionNumber() + " (newly needed)"
                            : " " + step.replacing().version().versionNumber() + " -> " + step.version().versionNumber();
                    out.info(Component.empty()
                            .append(Component.literal(step.project().title()).withStyle(ChatFormatting.GREEN))
                            .append(Component.literal(change).withStyle(ChatFormatting.GRAY))
                            .withStyle(style -> style.withClickEvent(new ClickEvent.SuggestCommand(
                                    COMMAND + (step.replacing() == null ? "install " : "update ") + step.project().slug()))));
                }
                for (final String note : plan.notes) {
                    out.info(Component.literal(note).withStyle(ChatFormatting.YELLOW));
                }
                out.info(Component.literal("Install them all with " + COMMAND + "update all")
                        .withStyle(style -> style.withColor(ChatFormatting.GOLD)
                                .withClickEvent(new ClickEvent.SuggestCommand(COMMAND + "update all"))));
                return;
            }
            apply(plan, out);
        });
    }

    public CompletableFuture<Void> remove(final String query, final Feedback out) {
        return submit(out, () -> {
            final List<Installed> installed = scanInstalled();
            List<Installed> targets = installed.stream()
                    .filter(i -> i.path().getFileName().toString().equalsIgnoreCase(query)).toList();
            final String name;
            if (targets.isEmpty()) {
                final Project project = findInstalledProject(query, installed);
                targets = installed.stream().filter(i -> project.id().equals(i.projectId())).toList();
                if (targets.isEmpty()) {
                    throw new ModrinthException(project.title() + " is not installed");
                }
                name = project.title();
                final List<String> dependents = installed.stream()
                        .filter(i -> i.version() != null && !project.id().equals(i.projectId()))
                        .filter(i -> i.version().dependencyList().stream().anyMatch(d -> "required".equals(d.dependencyType())
                                && project.id().equals(d.projectId())))
                        .map(i -> title(i.projectId(), i.path())).distinct().toList();
                if (!dependents.isEmpty()) {
                    out.error(Component.literal("Note: " + String.join(", ", dependents) + " need " + name
                            + " and will fail to load without it"));
                }
            } else {
                name = targets.getFirst().path().getFileName().toString();
            }
            final IModFileInfo self = ModList.getModFileById(AfterburnerLoader.MODID);
            if (self != null && targets.stream().anyMatch(t -> norm(t.path()).equals(norm(self.getFile().getFilePath())))) {
                throw new ModrinthException("Afterburner Loader does not remove itself; delete its jar by hand");
            }
            final Set<Path> loaded = loadedModFiles();
            for (final Installed target : targets) {
                if (target.folder() == Folder.HOTMODS) {
                    final String id = onServerThread(() -> {
                        final HotModContainer container = hotModAt(target.path());
                        if (container != null) {
                            HotModManager.get().unload(container.id());
                        }
                        Files.deleteIfExists(target.path());
                        return container == null ? null : container.id();
                    });
                    out.info(Component.literal("Removed " + name + (id == null ? "" : " and unloaded hot mod '" + id + "'")));
                } else if (target.folder() == Folder.DATAPACKS) {
                    removeDatapack(target, name, out);
                } else if (deleteOrSchedule(target.path())) {
                    noteModChange(target.path());
                    out.info(Component.literal("Removed " + name + " (mods/" + target.path().getFileName() + ")"
                            + (loaded.contains(norm(target.path())) ? "; it stays loaded until the game restarts" : "")));
                } else {
                    noteModChange(target.path());
                    out.info(Component.literal("Removed " + name + ". The game holds mods/" + target.path().getFileName()
                            + " open, so it is deleted when the game closes; restart to finish"));
                }
            }
        });
    }

    private void removeDatapack(final Installed target, final String name, final Feedback out) throws IOException {
        GlobalDatapacks.hide(target.path());
        final MinecraftServer server = HotModManager.get().server();
        String world = "";
        if (server != null) {
            try {
                onServerThread(() -> {
                    GlobalDatapacks.removeLive(server);
                    return null;
                }, 660);
                world = "; the open world no longer uses its recipes, loot and functions (biomes, structures and other world "
                        + "content stay until the world is reopened)";
            } catch (final Exception e) {
                LOGGER.warn("Reloading data without {} failed", target.path(), e);
                world = "; the open world keeps using it until it is reopened";
            }
        }
        final boolean deleted = deleteOrSchedule(target.path());
        out.info(Component.literal("Removed " + name + " (datapacks/" + target.path().getFileName() + ")"
                + (deleted ? "" : ", deleted when the game closes") + world));
    }

    public CompletableFuture<Void> listInstalled(final Feedback out) {
        return submit(out, () -> {
            final List<Installed> installed = scanInstalled();
            final List<Installed> known = installed.stream().filter(i -> i.version() != null).toList();
            fetchProjects(known.stream().map(Installed::projectId).toList());
            final Set<Path> loaded = loadedModFiles();
            final Set<Path> hotLoaded = new HashSet<>();
            for (final HotModContainer container : HotModManager.get().snapshot()) {
                hotLoaded.add(norm(container.source()));
            }
            out.info(Component.literal(known.size() + " installed mods and datapacks came from Modrinth"
                    + (installed.size() > known.size() ? ", " + (installed.size() - known.size()) + " other files did not" : "")
                    + ":").withStyle(ChatFormatting.GOLD));
            final List<Installed> sorted = new ArrayList<>(known);
            sorted.sort(Comparator.comparing(i -> title(i.projectId(), i.path()).toLowerCase(Locale.ROOT)));
            for (final Installed inst : sorted) {
                final Project project = projects.get(inst.projectId());
                final boolean active = inst.folder() == Folder.DATAPACKS || (inst.folder() == Folder.HOTMODS
                        ? hotLoaded.contains(norm(inst.path())) : loaded.contains(norm(inst.path())));
                final String slug = project == null ? inst.projectId() : project.slug();
                out.info(Component.empty()
                        .append(Component.literal(title(inst.projectId(), inst.path())).withStyle(ChatFormatting.GREEN))
                        .append(Component.literal(" " + inst.version().versionNumber()).withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(" " + inst.folder().label + (active ? "" : inst.folder() == Folder.MODS
                                ? ", loads after a restart" : ", not loaded")).withStyle(ChatFormatting.DARK_GRAY))
                        .withStyle(style -> style
                                .withClickEvent(new ClickEvent.SuggestCommand(COMMAND + "update " + slug))
                                .withHoverEvent(new HoverEvent.ShowText(Component.literal(inst.path().getFileName()
                                        + "\nClick to fill in: " + COMMAND + "update " + slug)))));
            }
            for (final Path pending : pendingDeletes()) {
                out.info(Component.literal("Deleted when the game closes: " + pending.getFileName())
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        });
    }

    private void resolve(final Project project, final @Nullable Version chosen, final @Nullable String versionArg,
                         final boolean root, final Map<String, Installed> byProject, final Plan plan, final String game,
                         final String requestedBy) throws IOException {
        if (!plan.seen.add(project.id())) {
            return;
        }
        if (FMLEnvironment.dist.isDedicatedServer() && "unsupported".equals(project.serverSide())) {
            if (root) {
                throw new ModrinthException(project.title() + " only runs in the game client; players install it themselves");
            }
            plan.notes.add(project.title() + " runs only in the game client, so it was left out");
            return;
        }
        Version version = chosen;
        if (version == null) {
            final List<Version> forge = api().versions(project.id(), game);
            final List<Version> versions = forge.isEmpty()
                    ? api().versions(project.id(), game, ModrinthApi.DATAPACK_LOADER) : forge;
            version = versionArg == null ? pick(versions) : versions.stream()
                    .filter(v -> v.id().equals(versionArg) || v.versionNumber().equalsIgnoreCase(versionArg))
                    .findFirst().orElse(null);
            if (version == null) {
                if (versionArg != null) {
                    throw new ModrinthException(project.title() + " has no version '" + versionArg + "' for Forge on Minecraft "
                            + game + (versions.isEmpty() ? "" : ". The newest is " + versions.getFirst().versionNumber()));
                }
                throw new ModrinthException(root
                        ? project.title() + " has no Forge or datapack version for Minecraft " + game
                        : requestedBy + " needs " + project.title() + ", which has no Forge or datapack version for Minecraft " + game);
            }
        }
        final VersionFile file = version.mainFile();
        if (file == null) {
            throw new ModrinthException(project.title() + " " + version.versionNumber() + " has no file to download");
        }
        for (final Dependency dependency : version.dependencyList()) {
            final String type = dependency.dependencyType();
            if ("embedded".equals(type)) {
                continue;
            }
            String projectId = dependency.projectId();
            if (projectId == null && dependency.versionId() != null) {
                final Version pinned = api().version(dependency.versionId());
                projectId = pinned == null ? null : pinned.projectId();
            }
            if (projectId == null) {
                if ("required".equals(type) && dependency.fileName() != null) {
                    plan.notes.add(project.title() + " also needs " + dependency.fileName() + ", which is not on Modrinth");
                }
                continue;
            }
            switch (type) {
                case "required" -> {
                    if (byProject.containsKey(projectId) || plan.seen.contains(projectId)) {
                        continue;
                    }
                    final Project needed = projectFor(projectId);
                    if (needed == null) {
                        plan.notes.add(project.title() + " needs a project Modrinth no longer has (" + projectId + ")");
                    } else if (!loadedAsMod(needed.slug())) {
                        resolve(needed, null, null, false, byProject, plan, game, project.title());
                    }
                }
                case "optional" -> {
                    if (!byProject.containsKey(projectId)) {
                        plan.optional.add(projectId);
                    }
                }
                case "incompatible" -> {
                    final Installed clash = byProject.get(projectId);
                    if (clash != null) {
                        throw new ModrinthException(project.title() + " " + version.versionNumber()
                                + " does not work with the installed " + title(projectId, clash.path()));
                    }
                }
                default -> { }
            }
        }
        plan.steps.add(new Step(project, version, file, byProject.get(project.id()), root));
    }

    private Map<String, Version> latestVersions(final List<Installed> installed, final String game) throws IOException {
        final Map<String, Version> latest = new HashMap<>();
        for (final boolean datapacks : new boolean[] {false, true}) {
            final List<Installed> group = installed.stream().filter(i -> (i.folder() == Folder.DATAPACKS) == datapacks).toList();
            latest.putAll(latestVersions(group, game, datapacks ? ModrinthApi.DATAPACK_LOADER : ModrinthApi.LOADER));
        }
        return latest;
    }

    private Map<String, Version> latestVersions(final List<Installed> installed, final String game, final String loader)
            throws IOException {
        if (installed.isEmpty()) {
            return Map.of();
        }
        final Map<String, Version> latest = new HashMap<>(
                api().latestByHash(installed.stream().map(Installed::sha1).toList(), game, true, loader));
        final List<String> prerelease = installed.stream()
                .filter(i -> "alpha".equals(i.version().versionType())).map(Installed::sha1).toList();
        if (!prerelease.isEmpty()) {
            api().latestByHash(prerelease, game, false, loader).forEach((hash, version) -> {
                final Version release = latest.get(hash);
                if (release == null || newer(version, release)) {
                    latest.put(hash, version);
                }
            });
        }
        return latest;
    }

    private static @Nullable Version pick(final List<Version> versions) {
        for (final Version version : versions) {
            if (!"alpha".equals(version.versionType())) {
                return version;
            }
        }
        return versions.isEmpty() ? null : versions.getFirst();
    }

    private static boolean newer(final Version a, final Version b) {
        final String da = a.datePublished() == null ? "" : a.datePublished();
        final String db = b.datePublished() == null ? "" : b.datePublished();
        return da.compareTo(db) > 0;
    }

    private boolean apply(final Plan plan, final Feedback out) throws Exception {
        final Path staging = dataDir().resolve("downloads");
        Files.createDirectories(staging);
        boolean restart = false;
        final List<String> clientSide = new ArrayList<>();
        final List<Path> live = new ArrayList<>();
        final List<LiveSwap> swaps = new ArrayList<>();
        final List<Path> datapacks = new ArrayList<>();
        final Map<String, String> wanted = new LinkedHashMap<>();
        for (int index = 0; index < plan.steps.size() || addRequiredMods(plan, wanted, staging, out); index++) {
            final Step step = plan.steps.get(index);
            final String label = step.project().title() + " " + step.version().versionNumber();
            if (!plan.ready.containsKey(step.file().url())) {
                out.info(Component.literal("Downloading " + label + " (" + size(step.file().size()) + ")")
                        .withStyle(ChatFormatting.GRAY));
            }
            final Path part = staging.resolve(UUID.randomUUID() + ".part");
            try {
                final Path ready = plan.ready.remove(step.file().url());
                if (ready != null) {
                    Files.move(ready, part, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    api().download(step.file(), part);
                }
                if (step.version().isDatapack()) {
                    final Path placed = installDatapack(step, part, label, out);
                    if (placed != null) {
                        datapacks.add(placed);
                    }
                    continue;
                }
                final JarInfo info = inspect(part);
                switch (info.kind()) {
                    case NOT_FORGE -> throw new ModrinthException(label + " is not a Forge mod"
                            + (info.loaders().isEmpty() ? "" : " (it is for " + info.loaders() + ")"));
                    case HOT_MOD -> installHotMod(step, part, label, out);
                    case FORGE_MOD -> {
                        plan.provided.addAll(info.modIds());
                        for (final String id : info.requires()) {
                            wanted.putIfAbsent(id, step.project().title());
                        }
                        final boolean replacingRuns = step.replacing() != null && loadedModFiles().contains(norm(step.replacing().path()));
                        final Path installed = installForgeMod(step, part, info, label, out);
                        if (installed != null) {
                            if (!replacingRuns) {
                                live.add(installed);
                            } else {
                                swaps.add(new LiveSwap(installed, step.replacing().path(), info, label));
                            }
                            if (FMLEnvironment.dist.isDedicatedServer() && "required".equals(step.project().clientSide())) {
                                clientSide.add(step.project().title());
                            }
                        }
                    }
                }
            } catch (final ModrinthException e) {
                if (plan.steps.stream().filter(Step::root).count() <= 1) {
                    throw e;
                }
                out.error(Component.literal("Skipped " + label + ": " + e.getMessage()));
            } finally {
                Files.deleteIfExists(part);
            }
        }
        for (final Path left : plan.ready.values()) {
            Files.deleteIfExists(left);
        }
        plan.ready.clear();
        if (!live.isEmpty() && !loadLive(live, out)) {
            restart = true;
        }
        for (final LiveSwap swap : swaps) {
            if (!swapLive(swap, out)) {
                restart = true;
            }
        }
        if (!datapacks.isEmpty()) {
            loadDatapacks(datapacks, out);
        }
        for (final String note : plan.notes) {
            out.info(Component.literal(note).withStyle(ChatFormatting.YELLOW));
        }
        if (!plan.optional.isEmpty()) {
            fetchProjects(plan.optional);
            for (final String id : plan.optional) {
                final Project optional = projects.get(id);
                if (optional != null) {
                    out.info(Component.literal("Optional: " + optional.title() + " (click to install)")
                            .withStyle(style -> style.withColor(ChatFormatting.GRAY)
                                    .withClickEvent(new ClickEvent.SuggestCommand(COMMAND + "install " + optional.slug()))));
                }
            }
        }
        if (!clientSide.isEmpty()) {
            out.info(Component.literal("Players need " + String.join(", ", clientSide) + " in their own game too")
                    .withStyle(ChatFormatting.YELLOW));
        }
        if (restart) {
            out.restartDue(Component.literal("Restart the " + (FMLEnvironment.dist.isDedicatedServer() ? "server" : "game")
                    + " to finish: the changes above take effect at the next start").withStyle(ChatFormatting.GOLD));
        }
        return restart;
    }

    private boolean addRequiredMods(final Plan plan, final Map<String, String> wanted, final Path staging, final Feedback out)
            throws IOException {
        final int before = plan.steps.size();
        Set<String> inFolder = null;
        Map<String, Installed> byProject = null;
        final String game = gameVersion();
        for (final Map.Entry<String, String> want : List.copyOf(wanted.entrySet())) {
            final String id = want.getKey();
            final String requester = want.getValue();
            wanted.remove(id);
            if (plan.provided.contains(id) || !plan.lookedUp.add(id) || ModList.isLoaded(id) || LiveForgeMods.isLiveLoaded(id)) {
                continue;
            }
            if (inFolder == null) {
                inFolder = modIdsInModsFolder();
            }
            if (inFolder.contains(id)) {
                continue;
            }
            out.info(Component.literal(requester + " also needs '" + id + "'; looking for it on Modrinth")
                    .withStyle(ChatFormatting.GRAY));
            final Match match = findServerMod(new ServerMod(id, id, null), game, staging);
            if (match == null) {
                plan.notes.add(requester + " needs the mod '" + id + "', which Modrinth has no Forge " + game
                        + " build of; install it yourself");
                continue;
            }
            if (byProject == null) {
                byProject = byProject(scanInstalled());
            }
            if (byProject.containsKey(match.project().id()) || plan.seen.contains(match.project().id())) {
                Files.deleteIfExists(match.jar());
                continue;
            }
            plan.ready.put(match.file().url(), match.jar());
            resolve(match.project(), match.version(), null, false, byProject, plan, game, requester);
        }
        return plan.steps.size() > before;
    }

    private record LiveSwap(Path installed, Path replaced, JarInfo info, String label) {}

    private boolean swapLive(final LiveSwap swap, final Feedback out) {
        String reason = null;
        for (final String id : swap.info().requires()) {
            if (!PLATFORM_IDS.contains(id) && !ModList.isLoaded(id) && !LiveForgeMods.isLiveLoaded(id)) {
                reason = "it needs " + id + ", which isn't running";
                break;
            }
        }
        if (reason == null) {
            try {
                final LiveUpdate.Outcome outcome = LiveUpdate.update(swap.installed(), swap.info().modIds())
                        .get(10, java.util.concurrent.TimeUnit.MINUTES);
                if (outcome.swapped()) {
                    noteModChange(swap.replaced());
                    noteModChange(swap.installed());
                    out.info(Component.literal(swap.label() + " now runs in place of the old version (" + outcome.detail() + ")")
                            .withStyle(ChatFormatting.GREEN));
                    return true;
                }
                reason = outcome.detail();
            } catch (final java.util.concurrent.ExecutionException e) {
                final Throwable cause = e.getCause() == null ? e : e.getCause();
                LOGGER.warn("Could not put {} in place of the running version", swap.installed().getFileName(), cause);
                reason = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            } catch (final java.util.concurrent.TimeoutException e) {
                reason = "it took too long";
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
                reason = "interrupted";
            }
        }
        out.info(Component.literal(swap.label() + " can't replace the running version now (" + reason
                + "); the old one keeps running until the next start").withStyle(ChatFormatting.YELLOW));
        return false;
    }

    private boolean loadLive(final List<Path> jars, final Feedback out) {
        final List<Path> pending = new ArrayList<>(LiveForgeMods.dependentsFirst(jars));
        final Map<Path, String> failed = new java.util.LinkedHashMap<>();
        final Map<Path, String> waitingFor = new HashMap<>();
        final Map<Path, String> incompatible = new java.util.LinkedHashMap<>();
        boolean progress = true;
        while (!pending.isEmpty() && progress) {
            progress = false;
            final Map<Path, java.util.concurrent.CompletableFuture<LiveForgeMods.Result>> loads = new java.util.LinkedHashMap<>();
            for (final Path jar : pending) {
                loads.put(jar, LiveForgeMods.load(jar, jars));
            }
            for (final java.util.Iterator<Path> it = pending.iterator(); it.hasNext(); ) {
                final Path jar = it.next();
                try {
                    final LiveForgeMods.Result result = loads.get(jar).get(10, java.util.concurrent.TimeUnit.MINUTES);
                    it.remove();
                    failed.remove(jar);
                    progress = true;
                    changedMods.remove(norm(jar));
                    out.info(Component.literal("Loaded " + result.name() + " into the running game (" + result.summary() + ")")
                            .withStyle(ChatFormatting.GREEN));
                    for (final String warning : result.warnings()) {
                        out.info(Component.literal(warning).withStyle(ChatFormatting.YELLOW));
                    }
                } catch (final java.util.concurrent.ExecutionException e) {
                    final Throwable cause = e.getCause() == null ? e : e.getCause();
                    failed.put(jar, cause.getMessage() == null ? cause.toString() : cause.getMessage());
                    if (cause instanceof LiveLoadException.MissingDependency missing) {
                        waitingFor.put(jar, missing.modId());
                    } else {
                        waitingFor.remove(jar);
                    }
                    if (cause instanceof LiveLoadException.AlreadyLoaded) {
                        it.remove();
                        failed.remove(jar);
                        changedMods.remove(norm(jar));
                    } else if (cause instanceof LiveLoadException.Incompatible) {
                        it.remove();
                        incompatible.put(jar, failed.remove(jar));
                    } else if (!(cause instanceof LiveLoadException.MissingDependency)) {
                        it.remove();
                    }
                } catch (final java.util.concurrent.TimeoutException e) {
                    it.remove();
                    failed.put(jar, "loading took too long");
                } catch (final InterruptedException e) {
                    Thread.currentThread().interrupt();
                    failed.put(jar, "interrupted");
                    break;
                }
            }
        }
        for (final Map.Entry<Path, String> failure : failed.entrySet()) {
            final Path needed = waitingFor.containsKey(failure.getKey())
                    ? providerAmong(waitingFor.get(failure.getKey()), failed.keySet()) : null;
            out.info(Component.literal(failure.getKey().getFileName() + (needed != null
                    ? " loads after a restart, with " + needed.getFileName() + ", which it needs"
                    : " could not be loaded into the running game: " + failure.getValue())).withStyle(ChatFormatting.YELLOW));
        }
        for (final Map.Entry<Path, String> failure : incompatible.entrySet()) {
            final Path jar = failure.getKey();
            String removed;
            try {
                removed = deleteOrSchedule(jar) ? "so it was removed again" : "so it is removed when the game closes";
            } catch (final IOException e) {
                LOGGER.warn("Could not remove {}", jar, e);
                removed = "take it out of mods/ before the next start";
            }
            changedMods.remove(norm(jar));
            out.info(Component.literal(jar.getFileName() + ": " + failure.getValue() + "; " + removed).withStyle(ChatFormatting.RED));
        }
        return failed.isEmpty();
    }

    private @Nullable Path installDatapack(final Step step, final Path part, final String label, final Feedback out)
            throws Exception {
        final String problem = GlobalDatapacks.problem(part);
        if (problem != null) {
            throw new ModrinthException(label + " is not a datapack: " + problem);
        }
        final Path dir = norm(GlobalDatapacks.directory());
        Files.createDirectories(dir);
        final Installed old = step.replacing();
        final Path target = newVersionTarget(dir.resolve(safeName(step.file().filename(), ".zip")), part, old, "datapacks",
                step.version().versionNumber());
        if (Files.exists(target)) {
            unschedule(target);
            GlobalDatapacks.unhide(target);
            if (old == null || norm(old.path()).equals(target)) {
                out.info(Component.literal(label + " is already in datapacks/").withStyle(ChatFormatting.GRAY));
                return null;
            }
        } else {
            move(part, target, false);
            GlobalDatapacks.unhide(target);
        }
        boolean deferred = false;
        if (old != null && old.folder() == Folder.DATAPACKS && !norm(old.path()).equals(target)) {
            GlobalDatapacks.hide(old.path());
            deferred = !deleteOrSchedule(old.path());
        }
        out.info(Component.literal((old != null ? "Updated " : "Installed ") + label + " into datapacks/" + target.getFileName())
                .withStyle(ChatFormatting.GREEN));
        if (deferred) {
            out.info(Component.literal("The old " + old.path().getFileName() + " is in use and is deleted when the game closes")
                    .withStyle(ChatFormatting.GRAY));
        }
        return target;
    }

    private void loadDatapacks(final List<Path> packs, final Feedback out) {
        final MinecraftServer server = HotModManager.get().server();
        if (server == null) {
            out.info(Component.literal("Datapacks apply to every world: each world switches them on as it opens, and can "
                    + "turn one off in its Data Packs screen").withStyle(ChatFormatting.GRAY));
            return;
        }
        for (final Path pack : packs) {
            try {
                final List<String> warnings = onServerThread(() -> GlobalDatapacks.addLive(server, pack), 660);
                out.info(Component.literal("Loaded " + pack.getFileName() + " into the open world; new biomes and structures "
                        + "only show up in chunks generated from now on").withStyle(ChatFormatting.GREEN));
                for (final String warning : warnings) {
                    out.info(Component.literal(warning).withStyle(ChatFormatting.YELLOW));
                }
            } catch (final Exception e) {
                LOGGER.warn("Datapack {} failed to load", pack, e);
                final Throwable cause = e instanceof java.util.concurrent.ExecutionException && e.getCause() != null ? e.getCause() : e;
                GlobalDatapacks.hide(pack);
                String removed;
                try {
                    removed = deleteOrSchedule(pack) ? "so it was removed again" : "so it is removed when the game closes";
                } catch (final IOException io) {
                    removed = "take it out of datapacks/ before the next start";
                }
                out.error(Component.literal(pack.getFileName() + " failed to load: "
                        + (cause.getMessage() == null ? cause.toString() : cause.getMessage()) + "; " + removed));
            }
        }
    }

    private static @Nullable Path providerAmong(final String modId, final Set<Path> jars) {
        for (final Path jar : jars) {
            try {
                if (inspect(jar).modIds().contains(modId)) {
                    return jar;
                }
            } catch (final IOException e) {
                LOGGER.debug("Could not read {}", jar, e);
            }
        }
        return null;
    }

    private void installHotMod(final Step step, final Path part, final String label, final Feedback out) throws Exception {
        final Path dir = HotModManager.get().modsDirectory();
        final Path target = dir.resolve(safeName(step.file().filename()));
        final String message = onServerThread(() -> {
            final HotModManager manager = HotModManager.get();
            final Installed old = step.replacing();
            String unloaded = null;
            if (old != null && old.folder() == Folder.HOTMODS) {
                final HotModContainer container = hotModAt(old.path());
                if (container != null) {
                    manager.unload(container.id());
                    unloaded = container.id();
                }
                if (!old.path().equals(target)) {
                    Files.deleteIfExists(old.path());
                }
            } else if (old != null) {
                deleteOrSchedule(old.path());
                noteModChange(old.path());
            }
            if (Files.exists(target) && !sameFile(part, target)) {
                final HotModContainer container = hotModAt(target);
                if (container != null) {
                    manager.unload(container.id());
                }
            }
            move(part, target, true);
            if (manager.server() == null && !clientInWorld()) {
                return "Installed " + label + " into mods/; it loads when a world starts";
            }
            final HotModContainer existing = hotModAt(target);
            if (existing != null) {
                return label + " is already loaded";
            }
            final HotModContainer container = manager.load(target);
            return (unloaded == null ? "Installed and loaded " : "Updated and reloaded ") + label + " (hot mod '"
                    + container.id() + "')";
        });
        out.info(Component.literal(message).withStyle(ChatFormatting.GREEN));
    }

    private @Nullable Path installForgeMod(final Step step, final Path part, final JarInfo info, final String label,
                                           final Feedback out) throws Exception {
        final Path named = norm(FMLPaths.MODSDIR.get()).resolve(safeName(step.file().filename()));
        final Path other = otherCopy(info, named, step.replacing());
        if (other != null) {
            if (!step.root()) {
                out.info(Component.literal(step.project().title() + " is already installed as " + display(other))
                        .withStyle(ChatFormatting.GRAY));
                return null;
            }
            throw new ModrinthException(step.project().title() + " is already installed as " + display(other)
                    + ", which Modrinth does not recognise. Remove it first with " + COMMAND + "remove " + other.getFileName());
        }
        final Installed old = step.replacing();
        final Path target = newVersionTarget(named, part, old, "mods", step.version().versionNumber());
        if (Files.exists(target)) {
            unschedule(target);
            if (old == null) {
                out.info(Component.literal(label + " is already in mods/").withStyle(ChatFormatting.GRAY));
                return null;
            }
        } else {
            LiveForgeMods.claim(target);
            move(part, target, false);
        }
        boolean deferred = false;
        if (old != null && !norm(old.path()).equals(target)) {
            if (old.folder() == Folder.HOTMODS) {
                onServerThread(() -> {
                    final HotModContainer container = hotModAt(old.path());
                    if (container != null) {
                        HotModManager.get().unload(container.id());
                    }
                    deleteOrSchedule(old.path());
                    return null;
                });
            } else {
                deferred = !deleteOrSchedule(old.path());
                noteModChange(old.path());
            }
        }
        noteModChange(target);
        out.info(Component.literal((old != null ? "Updated " : "Installed ") + label + " into mods/" + target.getFileName())
                .withStyle(ChatFormatting.GREEN));
        if (deferred) {
            out.info(Component.literal("The old " + old.path().getFileName() + " is in use and is deleted when the game closes")
                    .withStyle(ChatFormatting.GRAY));
        }
        return target;
    }

    private static Path newVersionTarget(final Path target, final Path part, final @Nullable Installed old, final String folder,
                                         final String versionNumber) throws IOException {
        if (!Files.exists(target) || sameFile(part, target)) {
            return target;
        }
        if (old == null || !norm(old.path()).equals(target)) {
            throw new ModrinthException("A different " + folder + "/" + target.getFileName() + " is in the way; remove it first");
        }
        try {
            Files.delete(target);
            return target;
        } catch (final IOException inUse) {
            final String name = target.getFileName().toString();
            final int dot = name.lastIndexOf('.');
            final String base = dot > 0 ? name.substring(0, dot) : name;
            final String extension = dot > 0 ? name.substring(dot) : "";
            final String tag = versionNumber.replaceAll("[^A-Za-z0-9._+-]", "_");
            for (int n = 1; ; n++) {
                final Path free = target.resolveSibling(base + "-" + tag + (n == 1 ? "" : "-" + n) + extension);
                if (!Files.exists(free)) {
                    return free;
                }
            }
        }
    }

    private @Nullable Path otherCopy(final JarInfo info, final Path target, final @Nullable Installed replacing)
            throws IOException {
        final Set<Path> pending = pendingDeletes();
        for (final String modId : info.modIds()) {
            if ("minecraft".equals(modId) || "forge".equals(modId)) {
                continue;
            }
            final IModFileInfo file = ModList.getModFileById(modId);
            if (file == null) {
                continue;
            }
            final Path live = LiveForgeMods.sourceOf(modId);
            final Path path = norm(live != null ? live : file.getFile().getFilePath());
            if (!path.equals(target) && !pending.contains(path)
                    && (replacing == null || !path.equals(norm(replacing.path())))) {
                return path;
            }
        }
        return null;
    }

    private static String display(final Path path) {
        final Path game = norm(FMLPaths.GAMEDIR.get());
        return (path.startsWith(game) ? game.relativize(path) : path).toString().replace('\\', '/');
    }

    private static JarInfo inspect(final Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            if (zip.getEntry("afterburner.mod.json") != null) {
                return new JarInfo(Kind.HOT_MOD, List.of(), List.of(), "");
            }
            final ZipEntry toml = zip.getEntry("META-INF/mods.toml");
            if (toml != null) {
                try (InputStream in = zip.getInputStream(toml)) {
                    final String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    final List<String> ids = modIds(text);
                    return new JarInfo(Kind.FORGE_MOD, ids, requiredMods(text, ids), "");
                }
            }
            final ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest != null) {
                try (InputStream in = zip.getInputStream(manifest)) {
                    if (new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("FMLModType:")) {
                        return new JarInfo(Kind.FORGE_MOD, List.of(), List.of(), "");
                    }
                }
            }
            final List<String> loaders = new ArrayList<>();
            if (zip.getEntry("fabric.mod.json") != null) {
                loaders.add("Fabric");
            }
            if (zip.getEntry("quilt.mod.json") != null) {
                loaders.add("Quilt");
            }
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) {
                loaders.add("NeoForge");
            }
            return new JarInfo(Kind.NOT_FORGE, List.of(), List.of(), String.join(", ", loaders));
        } catch (final java.util.zip.ZipException e) {
            throw new ModrinthException("The downloaded file is not a jar");
        }
    }

    static List<String> modIds(final String toml) {
        final List<String> ids = new ArrayList<>();
        try {
            final UnmodifiableConfig config = new TomlParser().parse(toml);
            if (config.get("mods") instanceof List<?> mods) {
                for (final Object entry : mods) {
                    if (entry instanceof UnmodifiableConfig mod && mod.get("modId") instanceof String id) {
                        ids.add(id);
                    }
                }
            }
        } catch (final RuntimeException e) {
            LOGGER.debug("Could not read a downloaded mods.toml", e);
        }
        return ids;
    }

    static List<String> requiredMods(final String toml, final List<String> own) {
        final Set<String> ids = new LinkedHashSet<>();
        try {
            final UnmodifiableConfig config = new TomlParser().parse(toml);
            if (config.get("dependencies") instanceof UnmodifiableConfig dependencies) {
                for (final Object list : dependencies.valueMap().values()) {
                    if (!(list instanceof List<?> entries)) {
                        continue;
                    }
                    for (final Object entry : entries) {
                        if (entry instanceof UnmodifiableConfig dependency && dependency.get("modId") instanceof String id
                                && required(dependency) && rightSide(dependency)) {
                            final String lower = id.toLowerCase(Locale.ROOT);
                            if (!PLATFORM_IDS.contains(lower) && !own.contains(id)) {
                                ids.add(id);
                            }
                        }
                    }
                }
            }
        } catch (final RuntimeException e) {
            LOGGER.debug("Could not read a downloaded mods.toml's dependencies", e);
        }
        return List.copyOf(ids);
    }

    private static boolean required(final UnmodifiableConfig dependency) {
        if (dependency.get("type") instanceof String type) {
            return "required".equalsIgnoreCase(type);
        }
        return Boolean.TRUE.equals(dependency.get("mandatory"));
    }

    private static boolean rightSide(final UnmodifiableConfig dependency) {
        final String side = dependency.get("side") instanceof String s ? s.toUpperCase(Locale.ROOT) : "BOTH";
        return switch (side) {
            case "CLIENT" -> FMLEnvironment.dist.isClient();
            case "SERVER" -> FMLEnvironment.dist.isDedicatedServer();
            default -> true;
        };
    }

    private Set<String> modIdsInModsFolder() throws IOException {
        final Set<String> ids = new HashSet<>();
        final Path mods = FMLPaths.MODSDIR.get();
        if (!Files.isDirectory(mods)) {
            return ids;
        }
        final Set<Path> pending = pendingDeletes();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(mods, "*.jar")) {
            for (final Path jar : stream) {
                if (Files.isRegularFile(jar) && !pending.contains(norm(jar))) {
                    try {
                        ids.addAll(inspect(jar).modIds());
                    } catch (final IOException e) {
                        LOGGER.debug("Could not read {}", jar, e);
                    }
                }
            }
        }
        return ids;
    }

    private List<Installed> scanInstalled() throws IOException {
        final Set<Path> pending = pendingDeletes();
        final List<Installed> found = new ArrayList<>();
        final Map<Path, Folder> jars = new LinkedHashMap<>();
        final Path dir = FMLPaths.MODSDIR.get();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.jar")) {
                for (final Path jar : stream) {
                    if (Files.isRegularFile(jar) && !pending.contains(norm(jar))) {
                        jars.put(jar, com.afterburner.loader.hot.HotModFiles.isHotMod(jar) ? Folder.HOTMODS : Folder.MODS);
                    }
                }
            }
        }
        final Path packs = GlobalDatapacks.directory();
        if (Files.isDirectory(packs)) {
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(packs, "*.zip")) {
                for (final Path zip : stream) {
                    if (Files.isRegularFile(zip) && !pending.contains(norm(zip))) {
                        jars.put(zip, Folder.DATAPACKS);
                    }
                }
            }
        }
        final Map<Path, String> sha1s = new LinkedHashMap<>();
        for (final Path jar : jars.keySet()) {
            sha1s.put(jar, hash(jar));
        }
        final Set<String> unknown = new HashSet<>(sha1s.values());
        unknown.removeAll(versionsByHash.keySet());
        if (!unknown.isEmpty()) {
            final Map<String, Version> versions = api().versionsByHash(unknown);
            for (final String sha1 : unknown) {
                versionsByHash.put(sha1, Optional.ofNullable(versions.get(sha1)));
            }
        }
        sha1s.forEach((jar, sha1) -> found.add(new Installed(jar, jars.get(jar), sha1,
                versionsByHash.getOrDefault(sha1, Optional.empty()).orElse(null))));
        fetchProjects(found.stream().map(Installed::projectId).filter(id -> id != null).toList());
        installedSlugs = found.stream().map(Installed::projectId).filter(id -> id != null).distinct()
                .map(id -> projects.containsKey(id) ? projects.get(id).slug() : id).sorted().toList();
        return found;
    }

    private String hash(final Path jar) throws IOException {
        final long size = Files.size(jar);
        final long modified = Files.getLastModifiedTime(jar).toMillis();
        final Hashed cached = hashes.get(jar);
        if (cached != null && cached.size() == size && cached.modified() == modified) {
            return cached.sha1();
        }
        final String sha1 = ModrinthApi.sha1(jar);
        hashes.put(jar, new Hashed(size, modified, sha1));
        return sha1;
    }

    private static Map<String, Installed> byProject(final List<Installed> installed) {
        final Map<String, Installed> map = new HashMap<>();
        for (final Installed inst : installed) {
            if (inst.projectId() != null) {
                map.putIfAbsent(inst.projectId(), inst);
            }
        }
        return map;
    }

    private Project findInstalledProject(final String query, final List<Installed> installed) throws IOException {
        for (final Installed inst : installed) {
            final Project project = inst.projectId() == null ? null : projects.get(inst.projectId());
            if (project != null && (project.slug().equalsIgnoreCase(query) || project.id().equals(query)
                    || project.title().equalsIgnoreCase(query))) {
                return project;
            }
        }
        final Project project = api().project(query);
        if (project == null) {
            throw new ModrinthException("Modrinth has no project '" + query + "', and no installed jar has that name");
        }
        remember(project);
        return project;
    }

    private void fetchProjects(final java.util.Collection<String> ids) throws IOException {
        final List<String> missing = ids.stream().filter(id -> id != null && !projects.containsKey(id)).distinct().toList();
        for (int from = 0; from < missing.size(); from += 100) {
            for (final Project project : api().projects(missing.subList(from, Math.min(missing.size(), from + 100)))) {
                remember(project);
            }
        }
    }

    private @Nullable Project projectFor(final String id) throws IOException {
        final Project cached = projects.get(id);
        if (cached != null) {
            return cached;
        }
        final Project project = api().project(id);
        if (project != null) {
            remember(project);
        }
        return project;
    }

    private void remember(final Project project) {
        projects.put(project.id(), project);
    }

    private String title(final @Nullable String projectId, final Path fallback) {
        final Project project = projectId == null ? null : projects.get(projectId);
        return project != null ? project.title() : fallback.getFileName().toString();
    }

    private static boolean loadedAsMod(final String slug) {
        final String id = slug.toLowerCase(Locale.ROOT).replace('-', '_');
        return ModList.isLoaded(id) || ModList.isLoaded(id.replace("_", ""));
    }

    private static Set<Path> loadedModFiles() {
        final Set<Path> paths = new HashSet<>();
        for (final IModFileInfo info : ModList.getModFiles()) {
            paths.add(norm(info.getFile().getFilePath()));
        }
        for (final Path source : LiveForgeMods.liveSources()) {
            paths.add(norm(source));
        }
        return paths;
    }

    private static @Nullable HotModContainer hotModAt(final Path path) {
        final Path wanted = norm(path);
        for (final HotModContainer container : HotModManager.get().snapshot()) {
            if (norm(container.source()).equals(wanted)) {
                return container;
            }
        }
        return null;
    }

    private static Path dataDir() {
        return FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("modrinth");
    }

    private static Path pendingList() {
        return dataDir().resolve("pending-deletes.txt");
    }

    private boolean deleteOrSchedule(final Path jar) throws IOException {
        final Path parent = norm(jar).getParent();
        if (parent == null || !(parent.equals(norm(FMLPaths.MODSDIR.get())) || parent.equals(norm(GlobalDatapacks.directory())))) {
            throw new ModrinthException("Refusing to delete " + jar + ": it is not in mods/ or datapacks/");
        }
        try {
            Files.deleteIfExists(jar);
            return true;
        } catch (final IOException e) {
            schedule(jar);
            return false;
        }
    }

    private synchronized Set<Path> pendingDeletes() throws IOException {
        final Path list = pendingList();
        final Set<Path> paths = new LinkedHashSet<>();
        if (Files.exists(list)) {
            for (final String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    final Path path = norm(Path.of(line.trim()));
                    if (Files.exists(path)) {
                        paths.add(path);
                    }
                }
            }
        }
        return paths;
    }

    private synchronized void schedule(final Path jar) throws IOException {
        final Set<Path> paths = pendingDeletes();
        paths.add(norm(jar));
        writePending(paths);
        startHelper();
    }

    private synchronized void unschedule(final Path jar) throws IOException {
        final Set<Path> paths = pendingDeletes();
        if (paths.remove(norm(jar))) {
            writePending(paths);
        }
    }

    private static void writePending(final Set<Path> paths) throws IOException {
        final Path list = pendingList();
        if (paths.isEmpty()) {
            Files.deleteIfExists(list);
            return;
        }
        Files.createDirectories(list.getParent());
        Files.write(list, paths.stream().map(Path::toString).toList(), StandardCharsets.UTF_8);
    }

    public synchronized void startHelper() {
        if (helperStarted || !Files.exists(pendingList())) {
            return;
        }
        try {
            final Path root = dataDir().resolve("helper");
            final Path classFile = root.resolve(PendingDeletes.class.getName().replace('.', '/') + ".class");
            Files.createDirectories(classFile.getParent());
            try (InputStream in = PendingDeletes.class.getResourceAsStream(PendingDeletes.class.getSimpleName() + ".class")) {
                if (in == null) {
                    throw new IOException("PendingDeletes.class is missing from the mod jar");
                }
                Files.copy(in, classFile, StandardCopyOption.REPLACE_EXISTING);
            }
            final Process process = new ProcessBuilder(javaExecutable(), "-Xmx32m", "-cp", root.toString(),
                    PendingDeletes.class.getName(), Long.toString(ProcessHandle.current().pid()), pendingList().toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            process.getOutputStream().close();
            helperStarted = true;
            LOGGER.info("Jars listed in {} are deleted once the game exits (helper process {})", pendingList(), process.pid());
        } catch (final IOException | RuntimeException e) {
            LOGGER.warn("Could not start the helper that deletes replaced mod jars; delete the files listed in {} by hand",
                    pendingList(), e);
        }
    }

    private static String javaExecutable() {
        final Path bin = Path.of(System.getProperty("java.home"), "bin");
        for (final String name : List.of("javaw.exe", "java.exe", "java")) {
            if (Files.isRegularFile(bin.resolve(name))) {
                return bin.resolve(name).toString();
            }
        }
        return ProcessHandle.current().info().command().orElse("java");
    }

    @FunctionalInterface
    private interface Job {
        void run() throws Exception;
    }

    @FunctionalInterface
    private interface ServerTask<T> {
        T run() throws Exception;
    }

    private CompletableFuture<Void> submit(final Feedback out, final Job job) {
        jobs.incrementAndGet();
        return CompletableFuture.runAsync(() -> {
            try {
                job.run();
            } catch (final ModrinthException e) {
                out.error(Component.literal(e.getMessage()));
            } catch (final HotModException e) {
                out.error(Component.literal("The hot mod did not load: " + e.getMessage()));
            } catch (final Exception e) {
                LOGGER.warn("Modrinth job failed", e);
                out.error(Component.literal("Modrinth job failed: " + e));
            } finally {
                jobs.decrementAndGet();
            }
        }, worker);
    }

    private static boolean clientInWorld() {
        return FMLEnvironment.dist.isClient() && com.afterburner.loader.client.ClientThread.inWorld();
    }

    private static <T> T onServerThread(final ServerTask<T> task) throws Exception {
        return onServerThread(task, 60);
    }

    private static <T> T onServerThread(final ServerTask<T> task, final int seconds) throws Exception {
        final MinecraftServer server = HotModManager.get().server();
        final java.util.concurrent.Executor thread;
        if (server != null) {
            thread = server.isSameThread() ? null : server;
        } else if (FMLEnvironment.dist.isClient()) {
            thread = com.afterburner.loader.client.ClientThread.executorUnlessCurrent();
        } else {
            thread = null;
        }
        if (thread == null) {
            return task.run();
        }
        final CompletableFuture<T> future = new CompletableFuture<>();
        thread.execute(() -> {
            try {
                future.complete(task.run());
            } catch (final Throwable t) {
                future.completeExceptionally(t);
            }
        });
        try {
            return future.get(seconds, TimeUnit.SECONDS);
        } catch (final java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        } catch (final java.util.concurrent.TimeoutException e) {
            throw new ModrinthException("The game did not respond in time; check mods/ by hand");
        }
    }

    private static void move(final Path from, final Path to, final boolean replace) throws IOException {
        Files.createDirectories(to.getParent());
        try {
            if (replace) {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE);
            }
        } catch (final AtomicMoveNotSupportedException e) {
            if (replace) {
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(from, to);
            }
        }
    }

    private static boolean sameFile(final Path a, final Path b) throws IOException {
        return Files.size(a) == Files.size(b) && ModrinthApi.sha1(a).equals(ModrinthApi.sha1(b));
    }

    static String safeName(final String filename) {
        return safeName(filename, ".jar");
    }

    static String safeName(final String filename, final String extension) {
        String name = filename.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[^A-Za-z0-9._+-]", "_");
        while (name.startsWith(".")) {
            name = name.substring(1);
        }
        if (!name.toLowerCase(Locale.ROOT).endsWith(extension)) {
            name = name + extension;
        }
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }

    private static Path norm(final Path path) {
        return path.toAbsolutePath().normalize();
    }

    private static String count(final long downloads) {
        if (downloads >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1fM", downloads / 1_000_000.0);
        }
        if (downloads >= 1_000) {
            return String.format(Locale.ROOT, "%.0fk", downloads / 1_000.0);
        }
        return Long.toString(downloads);
    }

    private static String size(final long bytes) {
        return bytes >= 1024 * 1024 ? String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024))
                : Math.max(1, bytes / 1024) + " KB";
    }

    private static String shorten(final String text, final int max) {
        final String flat = text.replaceAll("\\s+", " ").trim();
        return flat.length() <= max ? flat : flat.substring(0, max - 3).trim() + "...";
    }
}
