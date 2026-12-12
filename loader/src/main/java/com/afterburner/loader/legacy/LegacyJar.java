package com.afterburner.loader.legacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public final class LegacyJar {
    public static final String VERSION = "7";

    private static final Pattern LOADER_VERSION = Pattern.compile("(?m)^(\\s*loaderVersion\\s*=\\s*)(?:\"[^\"]*\"|'[^']*')");
    private static final Pattern LOADER_VERSION_NUMBER = Pattern.compile("(?m)^\\s*loaderVersion\\s*=\\s*[\"'][\\[(]?\\s*([0-9]+)");
    private static final Pattern DEPENDENCY_BLOCK = Pattern.compile("(?s)\\[\\[dependencies\\.[^\\]]+\\]\\](.*?)(?=\\n\\s*\\[|\\z)");
    private static final Pattern MOD_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)')");
    private static final Pattern VERSION_RANGE = Pattern.compile("(?m)^(\\s*versionRange\\s*=\\s*)(?:\"[^\"]*\"|'[^']*')");
    private static final Pattern MIXIN_CONFIG = Pattern.compile("(?m)^\\s*config\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)')");
    private static final Pattern ACCESS_TRANSFORMER_BLOCK = Pattern.compile("(?s)\\[\\[accessTransformers\\]\\](.*?)(?=\\n\\s*\\[|\\z)");
    private static final Pattern FILE_ATTRIBUTE = Pattern.compile("(?m)^\\s*file\\s*=\\s*(?:\"([^\"]+)\"|'([^']+)')");

    private final Rules rules;
    private final ClassModel model;
    private final LegacyTranslator translator;
    private final LegacyReport report;
    private String otherSide;

    public LegacyJar(final Rules rules, final ClassModel model, final LegacyReport report) {
        this.rules = rules;
        this.model = model;
        this.translator = new LegacyTranslator(rules, model);
        this.report = report;
    }

    public LegacyTranslator translator() {
        return translator;
    }

    public LegacyJar removeMembersFor(final String otherSide) {
        this.otherSide = otherSide;
        return this;
    }

    public static boolean isLegacyForgeMod(final Path jar) {
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(jar))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if ("META-INF/mods.toml".equals(entry.getName())) {
                    final String toml = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                    return targetsLegacy(toml);
                }
            }
        } catch (final IOException e) {
            return false;
        }
        return true;
    }

    static boolean targetsLegacy(final String toml) {
        boolean modern = false;
        boolean legacy = false;
        final Matcher block = DEPENDENCY_BLOCK.matcher(toml);
        while (block.find()) {
            final String body = block.group(1);
            final Matcher id = MOD_ID.matcher(body);
            if (!id.find()) {
                continue;
            }
            final Matcher range = Pattern.compile("versionRange\\s*=\\s*[\"'][\\[(]?\\s*([0-9]+)").matcher(body);
            if (!range.find()) {
                continue;
            }
            final int major = Integer.parseInt(range.group(1));
            if ("minecraft".equals(tomlValue(id))) {
                if (major >= 26) {
                    modern = true;
                } else {
                    legacy = true;
                }
            } else if ("forge".equals(tomlValue(id))) {
                if (major >= 60) {
                    modern = true;
                } else {
                    legacy = true;
                }
            }
        }
        if (modern) {
            return false;
        }
        if (legacy) {
            return true;
        }
        final Matcher loader = LOADER_VERSION_NUMBER.matcher(toml);
        return !loader.find() || Integer.parseInt(loader.group(1)) < 60;
    }

    public String cacheName(final Path jar) throws IOException {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(Files.readAllBytes(jar));
            digest.update((VERSION + rules.hash() + (otherSide == null ? "" : " " + otherSide)).getBytes(StandardCharsets.UTF_8));
            final String name = jar.getFileName().toString().replaceAll("\\.jar$", "").replaceAll("[^A-Za-z0-9_.+-]", "_");
            return name + "-26.3-" + HexFormat.of().formatHex(digest.digest()).substring(0, 12) + ".jar";
        } catch (final java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    public void convert(final Path jar, final Path target) throws IOException {
        final byte[] out = convert(Files.readAllBytes(jar), jar.getFileName().toString(), true);
        Files.createDirectories(target.getParent());
        final Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(temp, out);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public byte[] convert(final byte[] jar, final String name, final boolean top) throws IOException {
        final Map<String, byte[]> entries = read(jar);
        final LegacyReport.Mod mod = report.mod(name, top);
        final DataMigrator data = new DataMigrator(mod);

        final StringBuilder subscribers = new StringBuilder();
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (isClass(entry.getKey())) {
                if (otherSide != null) {
                    try {
                        entry.setValue(DistCleaner.strip(entry.getValue(), otherSide));
                    } catch (final RuntimeException e) {
                        mod.problems.add("could not remove the " + otherSide + " members of " + entry.getKey() + ": " + e);
                    }
                }
                model.addLegacy(entry.getValue(), rules);
                Subscribers.find(entry.getValue(), subscribers);
            }
        }
        final Map<String, byte[]> out = new LinkedHashMap<>();
        final Map<String, byte[]> leftOut = new LinkedHashMap<>();
        Manifest manifest = null;
        String modsToml = null;
        byte[] jarJarMetadata = null;
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            final String path = entry.getKey();
            final byte[] bytes = entry.getValue();
            if (path.equals("META-INF/MANIFEST.MF")) {
                manifest = new Manifest(new ByteArrayInputStream(bytes));
                continue;
            }
            if (isSignature(path)) {
                continue;
            }
            if (isClass(path)) {
                if (path.endsWith("module-info.class")) {
                    continue;
                }
                try {
                    final byte[] translated = translator.translate(bytes, subscribers.toString());
                    if (translated != bytes) {
                        mod.translatedClasses++;
                    }
                    mod.classes++;
                    out.put(path, translated);
                } catch (final RuntimeException e) {
                    mod.problems.add("could not translate " + path + ": " + e);
                    out.put(path, bytes);
                }
                continue;
            }
            if (path.equals("META-INF/mods.toml")) {
                modsToml = new String(bytes, StandardCharsets.UTF_8);
                out.put(path, rewriteModsToml(modsToml, mod).getBytes(StandardCharsets.UTF_8));
                continue;
            }
            if (path.equals("META-INF/jarjar/metadata.json")) {
                jarJarMetadata = bytes;
                out.put(path, bytes);
                continue;
            }
            if (isNestedJar(path)) {
                final byte[] converted = nested(bytes, path, mod, leftOut);
                if (converted != null) {
                    out.put(path, converted);
                }
                continue;
            }
            final byte[] migrated = data.migrate(path, bytes);
            if (migrated != null) {
                out.put(path, migrated);
            }
        }
        if (!leftOut.isEmpty()) {
            byte[] metadata = null;
            if (jarJarMetadata != null) {
                try {
                    metadata = withoutJars(jarJarMetadata, leftOut.keySet());
                } catch (final RuntimeException e) {
                    mod.problems.add("could not update META-INF/jarjar/metadata.json: " + e);
                }
            }
            if (metadata == null) {
                out.putAll(leftOut);
            } else {
                out.put("META-INF/jarjar/metadata.json", metadata);
                for (final String path : leftOut.keySet()) {
                    mod.nested.add(path.substring(path.lastIndexOf('/') + 1) + " (left out: the game has it)");
                }
            }
        }
        data.addMissing(entries, out);

        final List<String> configs = new ArrayList<>();
        if (manifest != null) {
            final String names = manifest.getMainAttributes().getValue("MixinConfigs");
            if (names != null) {
                for (final String config : names.split(",")) {
                    if (!config.isBlank()) {
                        configs.add(config.trim());
                    }
                }
            }
        }
        if (modsToml != null) {
            final Matcher matcher = MIXIN_CONFIG.matcher(modsToml);
            while (matcher.find()) {
                if (!configs.contains(tomlValue(matcher))) {
                    configs.add(tomlValue(matcher));
                }
            }
        }
        if (!configs.isEmpty()) {
            new MixinPatcher(rules, model, mod).patch(configs, out);
        }

        new VerifyGuard(model, mod).apply(out);
        new StaticInitGuard(model, mod).apply(out);
        new RegistrateIds(model, mod).apply(out);
        new LegacyButtons(model, mod).apply(out);
        new GapCalls(model, mod).apply(out);

        if (manifest == null) {
            manifest = new Manifest();
            manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        }
        manifest.getEntries().clear();
        manifest.getMainAttributes().putValue("Afterburner-Legacy", name);
        if (top) {
            new ApiCheck(model, mod, rules).scan(out);
            mod.status = !mod.brokenClasses.isEmpty() ? "translated; some classes can't load"
                    : !mod.missing.isEmpty() || !mod.abstractCallbacks.isEmpty() || !mod.mixinsDropped.isEmpty() || !mod.methodsCut.isEmpty()
                            || !mod.injectorsDropped.isEmpty() ? "translated; some parts may not work"
                    : "translated; nothing missing found";
        }
        return write(manifest, out);
    }

    private byte[] nested(final byte[] bytes, final String path, final LegacyReport.Mod owner, final Map<String, byte[]> leftOut)
            throws IOException {
        final Map<String, byte[]> inner = read(bytes);
        final byte[] toml = inner.get("META-INF/mods.toml");
        if (gameHas(inner)) {
            leftOut.put(path, bytes);
            return null;
        }
        final boolean usesGame = inner.entrySet().stream().anyMatch(e -> isClass(e.getKey()) && mentionsGame(e.getValue()));
        if (toml == null && !usesGame) {
            return bytes;
        }
        if (toml != null && !targetsLegacy(new String(toml, StandardCharsets.UTF_8)) && !usesGame) {
            return bytes;
        }
        owner.nested.add(path.substring(path.lastIndexOf('/') + 1));
        return convert(bytes, path.substring(path.lastIndexOf('/') + 1), false);
    }

    private boolean gameHas(final Map<String, byte[]> jar) throws IOException {
        for (final Map.Entry<String, byte[]> entry : jar.entrySet()) {
            final String path = entry.getKey();
            if (isClass(path) && !path.startsWith("META-INF/") && !path.endsWith("module-info.class")
                    && model.isGame(path.substring(0, path.length() - ".class".length()))) {
                return true;
            }
            if (isNestedJar(path) && gameHas(read(entry.getValue()))) {
                return true;
            }
        }
        return false;
    }

    private static byte[] withoutJars(final byte[] bytes, final Set<String> leftOut) {
        final JsonObject metadata = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!metadata.has("jars") || !metadata.get("jars").isJsonArray()) {
            return bytes;
        }
        final JsonArray jars = new JsonArray();
        for (final JsonElement jar : metadata.getAsJsonArray("jars")) {
            final JsonElement path = jar.isJsonObject() ? jar.getAsJsonObject().get("path") : null;
            if (path == null || !path.isJsonPrimitive() || !leftOut.contains(path.getAsString())) {
                jars.add(jar);
            }
        }
        metadata.add("jars", jars);
        return metadata.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static boolean mentionsGame(final byte[] classBytes) {
        final String text = new String(classBytes, StandardCharsets.ISO_8859_1);
        return text.contains("net/minecraft/") || text.contains("com/mojang/");
    }

    static String rewriteModsToml(final String toml, final LegacyReport.Mod mod) {
        String out = LOADER_VERSION.matcher(toml).replaceAll("$1\"[0,)\"");
        final StringBuilder rebuilt = new StringBuilder();
        final Matcher block = DEPENDENCY_BLOCK.matcher(out);
        int last = 0;
        while (block.find()) {
            final String body = block.group(1);
            final Matcher id = MOD_ID.matcher(body);
            String replaced = body;
            if (id.find() && (tomlValue(id).equals("forge") || tomlValue(id).equals("minecraft"))) {
                replaced = VERSION_RANGE.matcher(body).replaceAll("$1\"[0,)\"");
            }
            rebuilt.append(out, last, block.start(1)).append(replaced);
            last = block.end(1);
        }
        rebuilt.append(out.substring(last));
        out = rebuilt.toString();
        final Matcher access = ACCESS_TRANSFORMER_BLOCK.matcher(out);
        final StringBuilder without = new StringBuilder();
        int from = 0;
        while (access.find()) {
            final Matcher file = FILE_ATTRIBUTE.matcher(access.group(1));
            mod.problems.add("access transformer left out: " + (file.find() ? tomlValue(file) : "(no file named)"));
            without.append(out, from, access.start());
            from = access.end();
        }
        if (from > 0) {
            without.append(out.substring(from));
            out = without.toString();
        }
        final Matcher modId = MOD_ID.matcher(out);
        while (modId.find()) {
            mod.modIds.add(tomlValue(modId));
        }
        return out;
    }

    public static boolean isNestedJar(final String path) {
        return path.startsWith("META-INF/") && path.endsWith(".jar");
    }

    static boolean isClass(final String path) {
        return path.endsWith(".class") && !path.startsWith("META-INF/versions/");
    }

    private static boolean isSignature(final String path) {
        if (!path.startsWith("META-INF/") || path.indexOf('/', 9) >= 0) {
            return false;
        }
        final String upper = path.toUpperCase(java.util.Locale.ROOT);
        return upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC");
    }

    static Map<String, byte[]> read(final byte[] jar) throws IOException {
        final Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), zip.readAllBytes());
                }
            }
        }
        return entries;
    }

    private static byte[] write(final Manifest manifest, final Map<String, byte[]> entries) throws IOException {
        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer)) {
            zip.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            manifest.write(zip);
            zip.closeEntry();
            final java.util.Set<String> dirs = new java.util.HashSet<>();
            for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
                final String path = entry.getKey();
                for (int slash = path.indexOf('/'); slash > 0; slash = path.indexOf('/', slash + 1)) {
                    final String dir = path.substring(0, slash + 1);
                    if (dirs.add(dir) && !dir.equals("META-INF/")) {
                        zip.putNextEntry(new ZipEntry(dir));
                        zip.closeEntry();
                    }
                }
                zip.putNextEntry(new ZipEntry(path));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }

    static byte[] readAll(final InputStream in) throws IOException {
        return in.readAllBytes();
    }

    private static String tomlValue(final Matcher matcher) {
        return matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
    }
}
