package com.afterburner.loader.forge;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.jspecify.annotations.Nullable;

final class LiveCompanions {
    record Declared(Path jar, Map<String, String> versions, Set<String> requires, Set<String> packages) {
        boolean provides(final String modId) {
            return versions.containsKey(modId);
        }

        boolean requiresAny(final Collection<String> modIds) {
            for (final String id : modIds) {
                if (requires.contains(id)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record Cached(long size, long modified, @Nullable Declared declared) {
    }

    private static final Map<Path, Cached> CACHE = new ConcurrentHashMap<>();

    private record Reached(long size, long modified, Set<String> packages) {
    }

    private static final Map<Path, Reached> REACHED = new ConcurrentHashMap<>();
    private static volatile @Nullable Set<String> platformPackages;

    private LiveCompanions() {
    }

    static List<Declared> declare(final Collection<Path> jars, final Set<Path> skip) {
        final List<Declared> declared = new ArrayList<>();
        final Set<Path> seen = new LinkedHashSet<>();
        for (final Path jar : jars) {
            final Path path = jar.toAbsolutePath().normalize();
            if (skip.contains(path) || !seen.add(path)) {
                continue;
            }
            final Declared entry = declared(path);
            if (entry != null) {
                declared.add(entry);
            }
        }
        return declared;
    }

    static List<Path> candidates(final Path jar) {
        final Set<Path> live = LiveForgeMods.liveSources();
        final Set<Path> found = new LinkedHashSet<>();
        final Path parent = jar.toAbsolutePath().normalize().getParent();
        for (final Path dir : parent == null ? List.of(FMLPaths.MODSDIR.get()) : List.of(parent, FMLPaths.MODSDIR.get())) {
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(path -> path.getFileName().toString().endsWith(".jar") && Files.isRegularFile(path))
                        .map(path -> path.toAbsolutePath().normalize()).filter(path -> !live.contains(path)).sorted()
                        .forEach(found::add);
            } catch (final IOException e) {
                LiveForgeMods.LOGGER.debug("Could not list {}", dir, e);
            }
        }
        return List.copyOf(found);
    }

    static @Nullable Declared provider(final IModInfo.ModVersion dependency, final List<Declared> given, final List<Declared> found,
            final Set<Path> skip) {
        final String id = dependency.getModId();
        Declared best = null;
        int bestRank = -1;
        ArtifactVersion bestVersion = null;
        for (final List<Declared> group : List.of(given, found)) {
            for (final Declared candidate : group) {
                if (skip.contains(candidate.jar()) || !candidate.provides(id)) {
                    continue;
                }
                final ArtifactVersion version = parse(candidate.versions().get(id));
                final boolean accepted = version == null || dependency.getVersionRange() == null
                        || dependency.getVersionRange().containsVersion(version);
                final int rank = accepted ? (version != null ? 2 : 1) : 0;
                if (rank > bestRank || rank == bestRank && version != null && bestVersion != null && version.compareTo(bestVersion) > 0) {
                    best = candidate;
                    bestRank = rank;
                    bestVersion = version;
                }
            }
            if (bestRank > 0) {
                return best;
            }
        }
        return best;
    }

    static @Nullable Declared providerOf(final String pkg, final List<Declared> given, final List<Declared> found, final Set<Path> skip) {
        for (final List<Declared> group : List.of(given, found)) {
            for (final Declared candidate : group) {
                if (!skip.contains(candidate.jar()) && candidate.packages().contains(pkg)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    static boolean isPlatform(final String pkg) {
        Set<String> packages = platformPackages;
        if (packages == null) {
            packages = new java.util.HashSet<>();
            for (final Module module : ModuleLayer.boot().modules()) {
                packages.addAll(module.getPackages());
            }
            platformPackages = packages;
        }
        return packages.contains(pkg) || pkg.startsWith("java.") || pkg.startsWith("javax.") || pkg.startsWith("jdk.")
                || pkg.startsWith("sun.") || pkg.startsWith("com.sun.");
    }

    static Set<String> reachedPackages(final Path jar) {
        final long size;
        final long modified;
        try {
            size = Files.size(jar);
            modified = Files.getLastModifiedTime(jar).toMillis();
        } catch (final IOException e) {
            return Set.of();
        }
        final Reached cached = REACHED.get(jar);
        if (cached != null && cached.size() == size && cached.modified() == modified) {
            return cached.packages();
        }
        final Map<String, byte[]> classes = new java.util.HashMap<>();
        try (JarFile zip = new JarFile(jar.toFile())) {
            for (final java.util.Enumeration<java.util.jar.JarEntry> entries = zip.entries(); entries.hasMoreElements();) {
                final java.util.jar.JarEntry entry = entries.nextElement();
                final String name = entry.getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF/") && !entry.isDirectory()) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        classes.put(name.substring(0, name.length() - ".class".length()), in.readAllBytes());
                    }
                }
            }
        } catch (final IOException | RuntimeException e) {
            return Set.of();
        }
        final java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
        final Set<String> seen = new java.util.HashSet<>();
        for (final Map.Entry<String, byte[]> entry : classes.entrySet()) {
            if (new String(entry.getValue(), StandardCharsets.ISO_8859_1).contains("net/minecraftforge/fml/common/Mod")) {
                seen.add(entry.getKey());
                queue.add(entry.getKey());
            }
        }
        final Set<String> packages = new java.util.TreeSet<>();
        while (!queue.isEmpty()) {
            final byte[] bytes = classes.get(queue.poll());
            for (final String reference : classReferences(bytes)) {
                if (classes.containsKey(reference)) {
                    if (seen.add(reference)) {
                        queue.add(reference);
                    }
                } else {
                    final int slash = reference.lastIndexOf('/');
                    if (slash > 0) {
                        packages.add(reference.substring(0, slash).replace('/', '.'));
                    }
                }
            }
        }
        final Set<String> result = Set.copyOf(packages);
        REACHED.put(jar, new Reached(size, modified, result));
        return result;
    }

    static List<String[]> scanDataReaders(final Path jar) {
        final List<String[]> readers = new ArrayList<>();
        try (JarFile zip = new JarFile(jar.toFile())) {
            for (final java.util.Enumeration<java.util.jar.JarEntry> entries = zip.entries(); entries.hasMoreElements();) {
                final java.util.jar.JarEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class") || entry.getName().startsWith("META-INF/")) {
                    continue;
                }
                final byte[] bytes;
                try (InputStream in = zip.getInputStream(entry)) {
                    bytes = in.readAllBytes();
                }
                if (!new String(bytes, StandardCharsets.ISO_8859_1).contains("getAllScanData")) {
                    continue;
                }
                final org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(bytes).accept(node, org.objectweb.asm.ClassReader.SKIP_FRAMES);
                for (final org.objectweb.asm.tree.MethodNode method : node.methods) {
                    if ((method.access & org.objectweb.asm.Opcodes.ACC_STATIC) == 0 || (method.access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) != 0
                            || !method.desc.equals("()V") || method.name.startsWith("<")) {
                        continue;
                    }
                    for (final org.objectweb.asm.tree.AbstractInsnNode insn : method.instructions) {
                        if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call && call.name.equals("getAllScanData")
                                && call.owner.equals("net/minecraftforge/fml/ModList")) {
                            readers.add(new String[] {node.name, method.name});
                            break;
                        }
                    }
                }
            }
        } catch (final IOException | RuntimeException e) {
            LiveForgeMods.LOGGER.debug("Could not look through {} for scan data readers", jar, e);
        }
        return readers;
    }

    @SuppressWarnings("deprecation")
    private static List<String> classReferences(final byte[] bytes) {
        final List<String> references = new ArrayList<>();
        try {
            final org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(bytes);
            final char[] buffer = new char[reader.getMaxStringLength()];
            for (int item = 1; item < reader.getItemCount(); item++) {
                final int offset = reader.getItem(item);
                if (offset > 0 && reader.b[offset - 1] == 7) {
                    String name = reader.readUTF8(offset, buffer);
                    if (name.startsWith("[")) {
                        final int start = name.indexOf('L');
                        if (start < 0) {
                            continue;
                        }
                        name = name.substring(start + 1, name.length() - 1);
                    }
                    references.add(name);
                }
            }
        } catch (final RuntimeException e) {
        }
        return references;
    }

    static List<Path> dependentsFirst(final Collection<Path> jars) {
        final List<Path> paths = jars.stream().map(path -> path.toAbsolutePath().normalize()).distinct().toList();
        final Map<Path, Declared> declared = new LinkedHashMap<>();
        for (final Declared entry : declare(paths, Set.of())) {
            declared.put(entry.jar(), entry);
        }
        final Map<Path, Integer> neededBy = new LinkedHashMap<>();
        for (final Path jar : paths) {
            final Declared self = declared.get(jar);
            int count = 0;
            if (self != null) {
                for (final Declared other : declared.values()) {
                    if (other != self && other.requiresAny(self.versions().keySet())) {
                        count++;
                    }
                }
            }
            neededBy.put(jar, count);
        }
        final List<Path> ordered = new ArrayList<>(paths);
        ordered.sort(Comparator.comparingInt(neededBy::get));
        return ordered;
    }

    static @Nullable Declared declared(final Path jar) {
        final long size;
        final long modified;
        try {
            size = Files.size(jar);
            modified = Files.getLastModifiedTime(jar).toMillis();
        } catch (final IOException e) {
            return null;
        }
        final Cached cached = CACHE.get(jar);
        if (cached != null && cached.size() == size && cached.modified() == modified) {
            return cached.declared();
        }
        final Declared declared = read(jar);
        CACHE.put(jar, new Cached(size, modified, declared));
        return declared;
    }

    private static @Nullable Declared read(final Path jar) {
        try (JarFile zip = new JarFile(jar.toFile())) {
            final ZipEntry entry = zip.getEntry("META-INF/mods.toml");
            if (entry == null) {
                return null;
            }
            final String text;
            try (InputStream in = zip.getInputStream(entry)) {
                text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            final Manifest manifest = zip.getManifest();
            final String jarVersion = manifest == null ? null : manifest.getMainAttributes().getValue("Implementation-Version");
            final Declared declared = parse(jar, text, jarVersion);
            if (declared == null) {
                return null;
            }
            final Set<String> packages = new java.util.HashSet<>();
            for (final java.util.Enumeration<java.util.jar.JarEntry> entries = zip.entries(); entries.hasMoreElements();) {
                final String name = entries.nextElement().getName();
                final int slash = name.lastIndexOf('/');
                if (name.endsWith(".class") && slash > 0 && !name.startsWith("META-INF/")) {
                    packages.add(name.substring(0, slash).replace('/', '.'));
                }
            }
            return new Declared(declared.jar(), declared.versions(), declared.requires(), Set.copyOf(packages));
        } catch (final IOException | RuntimeException e) {
            return null;
        }
    }

    static @Nullable Declared parse(final Path jar, final String text, final @Nullable String jarVersion) {
        final Map<String, String> versions = new LinkedHashMap<>();
        final Set<String> requires = new LinkedHashSet<>();
        final Table table = new Table();
        String closing = null;
        for (final String raw : text.split("\\R")) {
            if (closing != null) {
                if (raw.contains(closing)) {
                    closing = null;
                }
                continue;
            }
            final String line = raw.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[")) {
                table.end(versions, requires, jarVersion);
                table.kind = line.startsWith("[[mods]]") ? Kind.MOD : line.startsWith("[[dependencies.") ? Kind.DEPENDENCY : Kind.OTHER;
                continue;
            }
            final int equals = line.indexOf('=');
            if (equals < 0) {
                continue;
            }
            final String key = line.substring(0, equals).strip();
            final String value = line.substring(equals + 1).strip();
            for (final String quotes : List.of("'''", "\"\"\"")) {
                if (value.startsWith(quotes) && value.indexOf(quotes, 3) < 0) {
                    closing = quotes;
                }
            }
            if (closing != null) {
                continue;
            }
            table.put(key, value(value));
        }
        table.end(versions, requires, jarVersion);
        return versions.isEmpty() ? null : new Declared(jar, versions, requires, Set.of());
    }

    private enum Kind { OTHER, MOD, DEPENDENCY }

    private static final class Table {
        Kind kind = Kind.OTHER;
        final Map<String, String> values = new LinkedHashMap<>();

        void put(final String key, final String value) {
            values.put(key, value);
        }

        void end(final Map<String, String> versions, final Set<String> requires, final @Nullable String jarVersion) {
            final String modId = values.get("modId");
            if (modId != null && kind == Kind.MOD) {
                String version = values.getOrDefault("version", "");
                if (version.contains("${file.jarVersion}")) {
                    version = jarVersion == null ? "" : jarVersion;
                }
                versions.put(modId, version);
            } else if (modId != null && kind == Kind.DEPENDENCY && required(values)) {
                requires.add(modId);
            }
            values.clear();
            kind = Kind.OTHER;
        }

        private static boolean required(final Map<String, String> values) {
            final String type = values.get("type");
            final boolean required = type != null ? type.equalsIgnoreCase("required") : "true".equalsIgnoreCase(values.get("mandatory"));
            final String side = values.getOrDefault("side", "BOTH").toUpperCase(java.util.Locale.ROOT);
            return required && (side.equals("BOTH") || side.equals("CLIENT") == FMLEnvironment.dist.isClient());
        }
    }

    private static String value(final String value) {
        if (value.startsWith("\"") || value.startsWith("'")) {
            final char quote = value.charAt(0);
            final int end = value.indexOf(quote, 1);
            return end < 0 ? value.substring(1) : value.substring(1, end);
        }
        final int comment = value.indexOf('#');
        return (comment < 0 ? value : value.substring(0, comment)).strip();
    }

    private static @Nullable ArtifactVersion parse(final @Nullable String version) {
        if (version == null || version.isBlank() || version.contains("$")) {
            return null;
        }
        return new DefaultArtifactVersion(version);
    }
}
