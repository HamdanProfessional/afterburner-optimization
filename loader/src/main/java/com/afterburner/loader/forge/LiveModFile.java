package com.afterburner.loader.forge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.moddiscovery.AbstractModProvider;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.fml.loading.moddiscovery.ModsFolderLocator;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.ModFileScanData;
import net.minecraftforge.forgespi.locating.IModLocator;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.jspecify.annotations.Nullable;

final class LiveModFile {
    private static final Method CREATE_MOD = Access.method(AbstractModProvider.class, "createMod", Path.class);
    private static final ModsFolderLocator LOCATOR = new ModsFolderLocator();

    final Path source;
    final List<ModFile> mods = new ArrayList<>();
    private final java.util.Map<ModFile, String> names = new java.util.IdentityHashMap<>();
    final List<SecureJar> jars = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();
    final List<String> languageProviders = new ArrayList<>();
    final List<Path> included = new ArrayList<>();
    private final java.util.Map<Path, List<ModFile>> modsOf = new java.util.LinkedHashMap<>();
    private final java.util.Map<Path, List<SecureJar>> jarsOf = new java.util.LinkedHashMap<>();
    private final List<Path> providers = new ArrayList<>();

    private LiveModFile(final Path source) {
        this.source = source;
    }

    static Path stagingDirectory() {
        return FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("cache").resolve("livemods");
    }

    static LiveModFile read(final Path jar) {
        return read(jar, List.of());
    }

    static LiveModFile read(final Path jar, final java.util.Collection<Path> companions) {
        final LiveModFile file = new LiveModFile(jar);
        if (!Files.isRegularFile(jar)) {
            throw new LiveLoadException(jar.getFileName() + " does not exist");
        }
        rejectOtherLoaders(jar);
        final Path staged = stage(jar, jar.getFileName().toString());
        if (LiveLanguages.isProviderJar(staged)) {
            final SecureJar provider = SecureJar.from(staged);
            file.jars.add(provider);
            file.languageProviders.addAll(LiveLanguages.providerClasses(provider));
            file.readBundled(provider, jar.getFileName().toString());
            if (!file.mods.isEmpty()) {
                file.warnings.add("The mods bundled in it load from their own jars only");
                file.mods.clear();
            }
            return file;
        }
        final ModFile main = file.discover(staged, jar.getFileName().toString(), true);
        if (main == null) {
            throw new LiveLoadException(jar.getFileName() + " has no mods to load");
        }
        file.addRelated(jar, companions);
        file.validate();
        return file;
    }

    private void addRelated(final Path jar, final java.util.Collection<Path> companions) {
        final Set<Path> tried = new java.util.HashSet<>();
        tried.add(jar.toAbsolutePath().normalize());
        final List<LiveCompanions.Declared> given = LiveCompanions.declare(companions, tried);
        List<LiveCompanions.Declared> found = null;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (final IModInfo.ModVersion dependency : missingDependencies()) {
                if (found == null) {
                    found = LiveCompanions.declare(LiveCompanions.candidates(jar), tried);
                }
                final LiveCompanions.Declared provider = LiveCompanions.provider(dependency, given, found, tried);
                if (provider != null && include(provider.jar(), tried, "which " + dependency.getOwner().getDisplayName() + " needs")) {
                    providers.add(provider.jar());
                    changed = true;
                    break;
                }
            }
            if (changed) {
                continue;
            }
            final List<String> adding = modIds();
            for (final LiveCompanions.Declared companion : given) {
                if (!tried.contains(companion.jar()) && companion.requiresAny(adding)
                        && include(companion.jar(), tried, "installed with it, which uses it")) {
                    changed = true;
                    break;
                }
            }
            if (changed) {
                continue;
            }
            final Set<String> missing = missingPackages();
            if (!missing.isEmpty() && found == null) {
                found = LiveCompanions.declare(LiveCompanions.candidates(jar), tried);
            }
            for (final String pkg : missing) {
                final LiveCompanions.Declared provider = LiveCompanions.providerOf(pkg, given, found, tried);
                if (provider != null && include(provider.jar(), tried, "whose classes it uses without declaring it")) {
                    providers.add(provider.jar());
                    changed = true;
                    break;
                }
            }
        }
    }

    private Set<String> missingPackages() {
        final Set<String> known = GameLayer.knownPackages();
        final Set<String> own = new java.util.HashSet<>();
        for (final SecureJar jar : jars) {
            own.addAll(jar.getPackages());
        }
        final Set<String> missing = new java.util.TreeSet<>();
        for (final ModFile mod : mods) {
            for (final String pkg : LiveCompanions.reachedPackages(mod.getFilePath())) {
                if (!known.contains(pkg) && !own.contains(pkg) && !LiveCompanions.isPlatform(pkg)) {
                    missing.add(pkg);
                }
            }
        }
        return missing;
    }

    private boolean include(final Path jar, final Set<Path> tried, final String why) {
        tried.add(jar);
        final String name = jar.getFileName().toString();
        final int modCount = mods.size();
        final int jarCount = jars.size();
        try {
            if (discover(stage(jar, name), name, false) == null) {
                return false;
            }
        } catch (final LiveLoadException e) {
            while (mods.size() > modCount) {
                names.remove(mods.removeLast());
            }
            while (jars.size() > jarCount) {
                jars.removeLast();
            }
            warnings.add("Could not load " + name + " along with it: " + e.getMessage());
            return false;
        }
        included.add(jar);
        modsOf.put(jar, List.copyOf(mods.subList(modCount, mods.size())));
        jarsOf.put(jar, List.copyOf(jars.subList(jarCount, jars.size())));
        warnings.add("Loaded " + name + " along with it (" + why + "), as a start would");
        return true;
    }

    private void dropWhatMustWait() {
        final java.util.Map<Path, LiveLoadException.NeedsRestart> waiting = new java.util.LinkedHashMap<>();
        for (final Path jar : included) {
            for (final ModFile mod : modsOf.getOrDefault(jar, List.of())) {
                try {
                    checkFinalClasses(mod);
                } catch (final LiveLoadException.NeedsRestart e) {
                    waiting.put(jar, e);
                    break;
                }
            }
        }
        if (waiting.isEmpty()) {
            return;
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            final Set<String> waitingIds = new java.util.HashSet<>();
            waiting.keySet().forEach(jar -> modsOf.getOrDefault(jar, List.of())
                    .forEach(mod -> mod.getModInfos().forEach(info -> waitingIds.add(info.getModId()))));
            for (final Path jar : included) {
                if (!waiting.containsKey(jar) && requiresAny(modsOf.getOrDefault(jar, List.of()), waitingIds)) {
                    waiting.put(jar, waiting.values().iterator().next());
                    changed = true;
                }
            }
            if (!changed) {
                final List<ModFile> own = new ArrayList<>(mods);
                modsOf.values().forEach(own::removeAll);
                if (requiresAny(own, waitingIds)) {
                    throw waiting.values().iterator().next();
                }
            }
        }
        for (final java.util.Map.Entry<Path, LiveLoadException.NeedsRestart> entry : waiting.entrySet()) {
            final Path jar = entry.getKey();
            for (final ModFile mod : modsOf.getOrDefault(jar, List.of())) {
                mods.remove(mod);
                names.remove(mod);
            }
            jarsOf.getOrDefault(jar, List.of()).forEach(jars::remove);
            included.remove(jar);
            providers.remove(jar);
            modsOf.remove(jar);
            jarsOf.remove(jar);
            final String name = jar.getFileName().toString();
            warnings.removeIf(w -> w.startsWith("Loaded " + name + " along with it"));
            LiveForgeMods.LOGGER.debug("{} leaves the load of {}: {}", name, source.getFileName(), entry.getValue().getMessage());
        }
    }

    List<Path> separableLibraries() {
        if (providers.isEmpty()) {
            return List.of();
        }
        final Set<Path> separable = new java.util.LinkedHashSet<>(providers);
        boolean changed = true;
        while (changed) {
            changed = false;
            final Set<ModFile> libraryMods = new java.util.HashSet<>();
            separable.forEach(jar -> libraryMods.addAll(modsOf.getOrDefault(jar, List.of())));
            final Set<String> rest = new java.util.HashSet<>();
            for (final ModFile mod : mods) {
                if (!libraryMods.contains(mod)) {
                    mod.getModInfos().forEach(info -> rest.add(info.getModId()));
                }
            }
            final Set<String> restServices = new java.util.HashSet<>();
            for (final ModFile mod : mods) {
                if (!libraryMods.contains(mod)) {
                    restServices.addAll(services(mod.getFilePath()));
                }
            }
            for (final java.util.Iterator<Path> it = separable.iterator(); it.hasNext();) {
                final List<ModFile> jarMods = modsOf.getOrDefault(it.next(), List.of());
                if (requiresAny(jarMods, rest) || findsUsers(jarMods, restServices)) {
                    it.remove();
                    changed = true;
                }
            }
        }
        return List.copyOf(separable);
    }

    private static boolean findsUsers(final List<ModFile> jarMods, final Set<String> restServices) {
        for (final ModFile mod : jarMods) {
            final Set<String> packages = mod.getSecureJar().getPackages();
            for (final String service : restServices) {
                final int dot = service.lastIndexOf('.');
                if (dot > 0 && packages.contains(service.substring(0, dot))) {
                    return true;
                }
            }
            try (java.util.jar.JarFile zip = new java.util.jar.JarFile(mod.getFilePath().toFile())) {
                for (final java.util.Enumeration<java.util.jar.JarEntry> entries = zip.entries(); entries.hasMoreElements();) {
                    final java.util.jar.JarEntry entry = entries.nextElement();
                    if (entry.getName().endsWith(".class")) {
                        try (InputStream in = zip.getInputStream(entry)) {
                            if (new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("getAllScanData")) {
                                return true;
                            }
                        }
                    }
                }
            } catch (final IOException e) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> services(final Path jar) {
        final Set<String> services = new java.util.HashSet<>();
        try (java.util.jar.JarFile zip = new java.util.jar.JarFile(jar.toFile())) {
            for (final java.util.Enumeration<java.util.jar.JarEntry> entries = zip.entries(); entries.hasMoreElements();) {
                final String name = entries.nextElement().getName();
                if (name.startsWith("META-INF/services/") && name.length() > "META-INF/services/".length() && !name.endsWith("/")) {
                    services.add(name.substring("META-INF/services/".length()));
                }
            }
        } catch (final IOException e) {
        }
        return services;
    }

    private static boolean requiresAny(final List<ModFile> jarMods, final Set<String> ids) {
        for (final ModFile mod : jarMods) {
            for (final IModInfo info : mod.getModInfos()) {
                for (final IModInfo.ModVersion dependency : info.getDependencies()) {
                    if (dependency.isMandatory() && ids.contains(dependency.getModId())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private List<IModInfo.ModVersion> missingDependencies() {
        final List<String> adding = modIds();
        final List<IModInfo.ModVersion> missing = new ArrayList<>();
        for (final ModFile mod : mods) {
            for (final IModInfo info : mod.getModInfos()) {
                for (final IModInfo.ModVersion dependency : info.getDependencies()) {
                    if (dependency.isMandatory() && dependency.getSide().isCorrectSide() && !adding.contains(dependency.getModId())
                            && !isLoaded(dependency.getModId())) {
                        missing.add(dependency);
                    }
                }
            }
        }
        return missing;
    }

    boolean isLanguageProvider() {
        return !languageProviders.isEmpty();
    }

    List<String> modIds() {
        final List<String> ids = new ArrayList<>();
        for (final ModFile mod : mods) {
            for (final IModInfo info : mod.getModInfos()) {
                ids.add(info.getModId());
            }
        }
        return ids;
    }

    String nameOf(final ModFile mod) {
        return names.getOrDefault(mod, mod.getFileName());
    }

    String displayName() {
        final ModFile main = mods.getFirst();
        final IModInfo info = main.getModInfos().getFirst();
        return info.getDisplayName() + " " + info.getVersion();
    }

    private @Nullable ModFile discover(final Path staged, final String name, final boolean main) {
        final IModLocator.ModFileOrException result = Access.invoke(CREATE_MOD, LOCATOR, staged);
        if (result == null || result.file() == null) {
            final String reason = result == null || result.ex() == null ? "it is not a Forge mod" : result.ex().getMessage();
            throw new LiveLoadException("Can't read " + name + ": " + reason);
        }
        if (!(result.file() instanceof ModFile mod)) {
            throw new LiveLoadException("Can't read " + name + ": unexpected mod file type " + result.file().getClass().getName());
        }
        if (!mod.identifyMods() || mod.getModFileInfo() == null) {
            throw new LiveLoadException(name + " is a library, not a mod");
        }
        if (mod.getType() != net.minecraftforge.forgespi.locating.IModFile.Type.MOD) {
            throw new LiveLoadException(name + " is a " + mod.getType() + " jar; only regular mods can be loaded live");
        }

        final List<String> loaded = new ArrayList<>();
        for (final IModInfo info : mod.getModInfos()) {
            if (isLoaded(info.getModId())) {
                loaded.add(info.getModId());
            }
        }
        if (!loaded.isEmpty()) {
            if (loaded.size() == mod.getModInfos().size() && !main) {
                return null;
            }
            if (main && loaded.size() == mod.getModInfos().size()) {
                throw new LiveLoadException.AlreadyLoaded(String.join(", ", loaded));
            }
            throw new LiveLoadException(name + " contains mods that are already loaded: " + String.join(", ", loaded));
        }

        try {
            mod.identifyLanguage();
        } catch (final RuntimeException e) {
            if (!LiveLanguages.provide(mod.getModFileInfo(), warnings)) {
                throw new LiveLoadException(name + " needs the mod language " + String.join(", ", LiveLanguages.missing(mod.getModFileInfo()))
                        + ", which the game doesn't have. Load its language provider jar first.", e);
            }
            try {
                mod.identifyLanguage();
            } catch (final RuntimeException again) {
                throw new LiveLoadException(name + " needs a mod language loader the game doesn't have: " + again.getMessage(), again);
            }
        }
        final ModFileScanData scan = mod.compileContent();
        mod.setScanResult(scan, null);

        mods.add(mod);
        names.put(mod, name);
        jars.add(mod.getSecureJar());
        readBundled(mod.getSecureJar(), name);
        return mod;
    }

    private void readBundled(final SecureJar mod, final String name) {
        final Path metadata = mod.getPath("META-INF", "jarjar", "metadata.json");
        if (!Files.isRegularFile(metadata)) {
            return;
        }
        final JsonArray entries;
        try (Reader reader = Files.newBufferedReader(metadata, StandardCharsets.UTF_8)) {
            final JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            entries = root.has("jars") ? root.getAsJsonArray("jars") : new JsonArray();
        } catch (final IOException | RuntimeException e) {
            warnings.add("Could not read the bundled jar list of " + name + ": " + e.getMessage());
            return;
        }
        final Set<String> known = GameLayer.knownPackages();
        for (final JsonElement element : entries) {
            final String path = element.getAsJsonObject().get("path").getAsString();
            final String[] parts = path.split("/");
            final Path inner = mod.getPath(parts[0], java.util.Arrays.copyOfRange(parts, 1, parts.length));
            if (!Files.isRegularFile(inner)) {
                warnings.add(name + " lists bundled jar " + path + " but doesn't contain it");
                continue;
            }
            final String innerName = path.substring(path.lastIndexOf('/') + 1);
            final Path staged = stage(inner, innerName);
            if (hasModsToml(staged)) {
                discover(staged, innerName, false);
                continue;
            }
            final SecureJar library = SecureJar.from(staged);
            if (FMLLoader.getGameLayer().findModule(library.name()).isPresent() || jars.stream().anyMatch(j -> j.name().equals(library.name()))) {
                continue;
            }
            final Set<String> clashing = new LinkedHashSet<>(library.getPackages());
            clashing.retainAll(known);
            if (!clashing.isEmpty()) {
                if (clashing.size() == library.getPackages().size()) {
                    continue;
                }
                throw new LiveLoadException(name + " bundles " + innerName + ", which overlaps a library the game already loaded ("
                        + clashing.iterator().next() + ")");
            }
            jars.add(library);
        }
    }

    private void validate() {
        dropWhatMustWait();
        final java.util.Map<String, IModInfo> adding = new java.util.LinkedHashMap<>();
        for (final ModFile mod : mods) {
            for (final IModInfo info : mod.getModInfos()) {
                adding.put(info.getModId(), info);
            }
        }
        for (final ModFile mod : mods) {
            if (mod.getModFileInfo().isClientSideOnly() && !FMLEnvironment.dist.isClient()) {
                throw new LiveLoadException(nameOf(mod) + " is a client-only mod; servers don't load it");
            }
            checkMixins(mod);
            checkFinalClasses(mod);
            for (final IModInfo info : mod.getModInfos()) {
                for (final IModInfo.ModVersion dependency : info.getDependencies()) {
                    checkDependency(info, dependency, adding);
                }
            }
        }
    }

    private static final java.util.Map<String, String> PLATFORM = java.util.Map.of("forge", "Forge", "minecraft", "Minecraft");

    private static void checkDependency(final IModInfo owner, final IModInfo.ModVersion dependency, final java.util.Map<String, IModInfo> adding) {
        if (!dependency.isMandatory() || !dependency.getSide().isCorrectSide()) {
            return;
        }
        final String id = dependency.getModId();
        final IModInfo together = adding.get(id);
        if (together != null) {
            if (dependency.getVersionRange() != null && !dependency.getVersionRange().containsVersion(together.getVersion())) {
                throw new LiveLoadException(owner.getDisplayName() + " needs " + id + " " + dependency.getVersionRange()
                        + " but the " + id + " loading with it is " + together.getVersion());
            }
            return;
        }
        final Optional<? extends ModContainer> present = ModList.getModContainerById(id);
        if (present.isEmpty()) {
            throw new LiveLoadException.MissingDependency(owner.getDisplayName() + " needs " + id + " " + dependency.getVersionRange()
                    + ", which isn't installed. Install it first.", id);
        }
        final ArtifactVersion version = present.get().getModInfo().getVersion();
        if (dependency.getVersionRange() != null && !dependency.getVersionRange().containsVersion(version)) {
            if (PLATFORM.containsKey(id)) {
                throw new LiveLoadException.Incompatible(owner.getDisplayName() + " needs " + PLATFORM.get(id) + " "
                        + dependency.getVersionRange() + ", but this game runs " + PLATFORM.get(id) + " " + version
                        + ("forge".equals(id) ? "; install that Forge in your launcher to use it" : ""), null);
            }
            throw new LiveLoadException(owner.getDisplayName() + " needs " + id + " " + dependency.getVersionRange()
                    + " but " + version + " is installed");
        }
    }

    private void checkMixins(final ModFile mod) {
        if (LiveMixins.declared(List.of(mod.getSecureJar())).isEmpty()) {
            return;
        }
        try {
            LiveInstrumentation.get();
        } catch (final IllegalStateException e) {
            throw new LiveLoadException.NeedsRestart(nameOf(mod) + " changes Minecraft's own code with Mixin, and " + e.getMessage()
                    + "; it takes effect at the next start.");
        }
    }

    private void checkFinalClasses(final ModFile mod) {
        for (final Path at : mod.getAccessTransformers()) {
            final List<String> lines;
            try {
                lines = Files.readAllLines(at, StandardCharsets.UTF_8);
            } catch (final IOException e) {
                continue;
            }
            for (final String line : lines) {
                final int comment = line.indexOf('#');
                final String[] parts = (comment >= 0 ? line.substring(0, comment) : line).strip().split("\\s+");
                if (parts.length != 2 || !parts[0].endsWith("-f")) {
                    continue;
                }
                final String target = parts[1].replace('/', '.');
                final Class<?> loaded = GameLayer.loadedClass(target);
                if (loaded != null && java.lang.reflect.Modifier.isFinal(loaded.getModifiers())) {
                    throw new LiveLoadException.NeedsRestart(nameOf(mod) + " makes the game class " + loaded.getSimpleName()
                            + " non-final, which Java can't change while the game runs; it loads at the next start");
                }
            }
        }
    }

    private static void rejectOtherLoaders(final Path jar) {
        try (JarFile zip = new JarFile(jar.toFile())) {
            if (zip.getEntry("META-INF/mods.toml") != null) {
                return;
            }
            if (zip.getEntry("fabric.mod.json") != null || zip.getEntry("quilt.mod.json") != null) {
                throw new LiveLoadException(jar.getFileName() + " is a Fabric/Quilt mod, not a Forge mod");
            }
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) {
                throw new LiveLoadException(jar.getFileName() + " is a NeoForge mod, not a Forge mod");
            }
            final Manifest manifest = zip.getManifest();
            if (manifest == null || manifest.getMainAttributes().getValue("FMLModType") == null) {
                throw new LiveLoadException(jar.getFileName() + " is not a Forge mod (no META-INF/mods.toml)");
            }
        } catch (final IOException e) {
            throw new LiveLoadException(jar.getFileName() + " is not a readable jar: " + e.getMessage(), e);
        }
    }

    private static boolean hasModsToml(final Path jar) {
        try (JarFile zip = new JarFile(jar.toFile())) {
            final ZipEntry entry = zip.getEntry("META-INF/mods.toml");
            return entry != null;
        } catch (final IOException e) {
            return false;
        }
    }

    private static boolean isLoaded(final String modId) {
        return ModList.getModContainerById(modId).isPresent();
    }

    static Path stage(final Path jar, final String name) {
        try {
            final Path directory = stagingDirectory();
            Files.createDirectories(directory);
            final Path copy = directory.resolve(System.nanoTime() + "-" + name.replaceAll("[^A-Za-z0-9_.-]", "_"));
            try (InputStream in = Files.newInputStream(jar)) {
                Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
            }
            return copy;
        } catch (final IOException e) {
            throw new LiveLoadException("Could not copy " + name + " for loading: " + e.getMessage(), e);
        }
    }

    static void clearStaging() {
        final Path directory = stagingDirectory();
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (var files = Files.list(directory)) {
            files.forEach(file -> {
                try {
                    Files.deleteIfExists(file);
                } catch (final IOException ignored) {
                }
            });
        } catch (final IOException e) {
            LiveForgeMods.LOGGER.debug("Could not clear live mod copies", e);
        }
    }
}
