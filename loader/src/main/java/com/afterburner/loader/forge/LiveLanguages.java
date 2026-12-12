package com.afterburner.loader.forge;

import cpw.mods.jarhandling.SecureJar;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.LanguageLoadingProvider;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;

final class LiveLanguages {
    static final String SERVICE = "META-INF/services/" + IModLanguageProvider.class.getName();

    private LiveLanguages() {}

    static boolean isProviderJar(final Path jar) {
        try (JarFile zip = new JarFile(jar.toFile())) {
            final ZipEntry service = zip.getEntry(SERVICE);
            return service != null && zip.getEntry("META-INF/mods.toml") == null;
        } catch (final IOException e) {
            return false;
        }
    }

    static List<String> providerClasses(final SecureJar jar) {
        final List<String> classes = new ArrayList<>();
        final Path service = jar.getPath("META-INF", "services", IModLanguageProvider.class.getName());
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(service), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                final int comment = line.indexOf('#');
                final String name = (comment >= 0 ? line.substring(0, comment) : line).strip();
                if (!name.isEmpty()) {
                    classes.add(name);
                }
            }
        } catch (final IOException e) {
            throw new LiveLoadException("Can't read the language providers of " + jar.name() + ": " + e.getMessage(), e);
        }
        return classes;
    }

    static synchronized LiveForgeMods.Result register(final LiveModFile file) {
        final Set<String> present = new HashSet<>();
        LanguageLoadingProvider.forEach(provider -> present.add(provider.getClass().getName()));
        if (present.containsAll(file.languageProviders)) {
            throw new LiveLoadException.AlreadyLoaded("The language provider of " + file.source.getFileName());
        }
        final ClassLoader loader = GameLayer.gameClassLoader();
        final Thread thread = Thread.currentThread();
        final ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(loader);
        final List<String> names = new ArrayList<>();
        try {
            GameLayer.add(file.jars);
            final String version = version(file.jars.getFirst());
            for (final String className : file.languageProviders) {
                if (present.contains(className)) {
                    continue;
                }
                final IModLanguageProvider provider;
                try {
                    provider = (IModLanguageProvider) Class.forName(className, true, loader).getConstructor().newInstance();
                } catch (final ReflectiveOperationException | LinkageError | ClassCastException e) {
                    throw new LiveLoadException("The language provider " + className + " could not be created: " + LiveModLoad.rootMessage(e), e);
                }
                add(provider, version);
                names.add(provider.name());
                LiveForgeMods.LOGGER.info("Added the mod language {} ({} {})", provider.name(), className, version);
            }
        } finally {
            thread.setContextClassLoader(previous);
        }
        final String name = "Language provider " + String.join(", ", names);
        return new LiveForgeMods.Result(name, file.source.toAbsolutePath().normalize(), List.of(), Map.of(), List.copyOf(file.warnings),
                List.of());
    }

    static synchronized boolean provide(final IModFileInfo info, final List<String> warnings) {
        if (missing(info).isEmpty()) {
            return true;
        }
        final List<Path> candidates;
        try (Stream<Path> files = Files.list(FMLPaths.MODSDIR.get())) {
            candidates = files.filter(path -> path.getFileName().toString().endsWith(".jar") && Files.isRegularFile(path))
                    .sorted().filter(LiveLanguages::isProviderJar).toList();
        } catch (final IOException e) {
            return false;
        }
        for (final Path jar : candidates) {
            if (missing(info).isEmpty()) {
                break;
            }
            try {
                final LiveModFile provider = LiveModFile.read(jar);
                final LiveForgeMods.Result result = register(provider);
                LiveForgeMods.claim(jar.toAbsolutePath().normalize());
                warnings.add("Loaded " + result.name() + " from " + jar.getFileName() + " first");
            } catch (final LiveLoadException.AlreadyLoaded e) {
            } catch (final LiveLoadException e) {
                warnings.add("Could not load the language provider " + jar.getFileName() + ": " + e.getMessage());
            }
        }
        return missing(info).isEmpty();
    }

    static List<String> missing(final IModFileInfo info) {
        final Map<String, ?> known = Access.get(null, LanguageLoadingProvider.class, "providersByName");
        final List<String> missing = new ArrayList<>();
        for (final IModFileInfo.LanguageSpec spec : info.requiredLanguageLoaders()) {
            if (!known.containsKey(spec.languageName())) {
                missing.add(spec.languageName());
            }
        }
        return missing;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void add(final IModLanguageProvider provider, final String version) {
        final List<IModLanguageProvider> providers = Access.get(null, LanguageLoadingProvider.class, "providers");
        final Map<String, Object> byName = Access.get(null, LanguageLoadingProvider.class, "providersByName");
        final Class<?> wrapper;
        try {
            wrapper = Class.forName("net.minecraftforge.fml.loading.LanguageLoadingProvider$Wrapper");
        } catch (final ClassNotFoundException e) {
            throw new LiveLoadException("This Forge version keeps its language providers differently", e);
        }
        final Constructor<Object> constructor = Access.constructor((Class) wrapper, ArtifactVersion.class, IModLanguageProvider.class);
        final Object entry = Access.construct(constructor, new DefaultArtifactVersion(version), provider);
        synchronized (byName) {
            byName.put(provider.name(), entry);
            providers.add(provider);
        }
    }

    private static String version(final SecureJar jar) {
        final String version = jar.moduleDataProvider().getManifest().getMainAttributes().getValue("Implementation-Version");
        return version == null || version.isBlank() ? "0.0" : version;
    }
}
