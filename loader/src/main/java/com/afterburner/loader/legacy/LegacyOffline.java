package com.afterburner.loader.legacy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

public final class LegacyOffline {
    private LegacyOffline() {
    }

    public static void main(final String[] args) throws IOException {
        final List<Path> game = new ArrayList<>();
        final List<Path> mods = new ArrayList<>();
        Path out = null;
        Path reportFile = null;
        Path summaryFile = null;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--game" -> game.addAll(jars(Path.of(args[++i])));
                case "--out" -> out = Path.of(args[++i]);
                case "--report" -> reportFile = Path.of(args[++i]);
                case "--summary" -> summaryFile = Path.of(args[++i]);
                default -> mods.addAll(jars(Path.of(args[i])));
            }
        }
        final GameIndex index = new GameIndex(game);
        final ClassModel model = new ClassModel(index::bytes);
        final Rules rules = Rules.bundled(null);
        final LegacyReport report = new LegacyReport();
        final LegacyJar converter = new LegacyJar(rules, model, report);

        long start = System.nanoTime();
        for (final Path jar : mods) {
            learn(model, rules, Files.readAllBytes(jar));
        }
        final List<String> ruleProblems = new ArrayList<>(rules.problems());
        ruleProblems.addAll(rules.validate(model));
        for (final String problem : ruleProblems) {
            System.out.println("rule problem: " + problem);
        }
        for (final Path jar : mods) {
            try {
                if (out != null) {
                    converter.convert(jar, out.resolve(converter.cacheName(jar)));
                } else {
                    converter.convert(Files.readAllBytes(jar), jar.getFileName().toString(), true);
                }
            } catch (final IOException | RuntimeException e) {
                report.mod(jar.getFileName().toString(), true).problems.add("could not convert: " + e);
            }
        }
        report.fired(converter.translator().fired());
        System.out.printf("translated %d jars in %.1f s%n", mods.size(), (System.nanoTime() - start) / 1e9);

        final Map<String, Integer> missingByJars = new TreeMap<>();
        int clean = 0;
        int partly = 0;
        int broken = 0;
        for (final LegacyReport.Mod mod : report.mods()) {
            if (!mod.top) {
                continue;
            }
            if (mod.status.contains("can't load")) {
                broken++;
            } else if (mod.status.contains("may not work")) {
                partly++;
            } else if (mod.status.contains("nothing missing")) {
                clean++;
            }
            System.out.printf("%-55s %5d cls %4d broken %4d missing %3d/%-3d mixins dropped  %s%n", trim(mod.file, 55), mod.classes,
                    mod.brokenClasses.size(), mod.missing.size(), mod.mixinsDropped.size(), mod.mixinsKept + mod.mixinsDropped.size(),
                    mod.problems.isEmpty() ? "" : mod.problems.size() + " problems");
            for (final String ref : mod.missing.keySet()) {
                missingByJars.merge(ref, 1, Integer::sum);
            }
            for (final String ref : mod.abstractCallbacks.keySet()) {
                missingByJars.merge(ref, 1, Integer::sum);
            }
            for (final String cls : mod.brokenClasses) {
                missingByJars.merge("SUPER " + cls.substring(cls.indexOf(' ') + 1), 1, Integer::sum);
            }
        }
        System.out.printf("clean %d, partly %d, some classes can't load %d (of %d)%n", clean, partly, broken, clean + partly + broken);
        if (reportFile != null) {
            Files.writeString(reportFile, report.text(Integer.getInteger("legacy.listLimit", 40)), StandardCharsets.UTF_8);
        }
        if (summaryFile != null) {
            final StringBuilder text = new StringBuilder();
            missingByJars.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue())
                    .forEach(e -> text.append(e.getValue()).append('\t').append(e.getKey()).append('\n'));
            Files.writeString(summaryFile, text, StandardCharsets.UTF_8);
        }
        index.close();
    }

    private static String trim(final String s, final int n) {
        return s.length() <= n ? s : s.substring(0, n - 3) + "...";
    }

    private static void learn(final ClassModel model, final Rules rules, final byte[] jar) throws IOException {
        for (final Map.Entry<String, byte[]> entry : LegacyJar.read(jar).entrySet()) {
            if (LegacyJar.isClass(entry.getKey()) && !entry.getKey().endsWith("module-info.class")) {
                try {
                    model.addLegacy(entry.getValue(), rules);
                } catch (final RuntimeException e) {
                }
            } else if (LegacyJar.isNestedJar(entry.getKey())) {
                learn(model, rules, entry.getValue());
            }
        }
    }

    private static List<Path> jars(final Path path) throws IOException {
        if (!Files.isDirectory(path)) {
            return List.of(path);
        }
        try (Stream<Path> walk = Files.walk(path)) {
            return walk.filter(p -> p.toString().endsWith(".jar")).sorted().toList();
        }
    }

    static final class GameIndex implements AutoCloseable {
        private final Map<String, ZipFile> owners = new HashMap<>();
        private final List<ZipFile> zips = new ArrayList<>();

        GameIndex(final List<Path> jars) throws IOException {
            for (final Path jar : jars) {
                final ZipFile zip;
                try {
                    zip = new ZipFile(jar.toFile());
                } catch (final IOException e) {
                    continue;
                }
                zips.add(zip);
                zip.stream().forEach(entry -> {
                    final String name = entry.getName();
                    if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                        owners.putIfAbsent(name.substring(0, name.length() - 6), zip);
                    }
                });
            }
        }

        byte[] bytes(final String internalName) {
            final ZipFile zip = owners.get(internalName);
            try {
                if (zip != null) {
                    try (InputStream in = zip.getInputStream(zip.getEntry(internalName + ".class"))) {
                        return in.readAllBytes();
                    }
                }
                try (InputStream in = ClassLoader.getSystemResourceAsStream(internalName + ".class")) {
                    return in == null ? null : in.readAllBytes();
                }
            } catch (final IOException e) {
                return null;
            }
        }

        @Override
        public void close() throws IOException {
            for (final ZipFile zip : zips) {
                zip.close();
            }
        }
    }
}
