package com.afterburner.loader.forge;

import cpw.mods.jarhandling.impl.Jar;
import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.RecordComponentNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class LiveUpdate {
    public record Outcome(boolean swapped, String detail) {
        static Outcome refused(final String reason) {
            return new Outcome(false, reason);
        }
    }

    private static final class Refused extends Exception {
        Refused(final String reason) {
            super(reason, null, false, false);
        }
    }

    private static final List<String> START_ONLY = List.of("META-INF/jarjar/", "META-INF/services/", "META-INF/versions/",
            "META-INF/accesstransformer.cfg", "META-INF/coremods.json");
    private static final List<String> START_ATTRIBUTES = List.of("MixinConfigs", "MixinConnector", "FMLModType", "Automatic-Module-Name",
            "Launcher-Agent-Class", "Premain-Class", "Multi-Release", "Add-Opens", "Add-Exports");

    private LiveUpdate() {}

    public static CompletableFuture<Outcome> update(final Path jar, final Collection<String> modIds) {
        return LiveForgeMods.exclusive(() -> {
            try {
                return updateNow(jar.toAbsolutePath().normalize(), Set.copyOf(modIds));
            } catch (final Refused refused) {
                LiveForgeMods.LOGGER.info("{} can't replace the running version live: {}", jar.getFileName(), refused.getMessage());
                return Outcome.refused(refused.getMessage());
            }
        });
    }

    private static Outcome updateNow(final Path jar, final Set<String> modIds) throws Exception {
        if (modIds.isEmpty()) {
            throw new Refused("it has no mods in it");
        }
        final ModFile running = runningFile(modIds);
        if (running.getModInfos().stream().anyMatch(info -> info.getModId().startsWith("afterburner"))) {
            throw new Refused("Afterburner can't replace itself while it runs");
        }
        if (!(running.getSecureJar() instanceof Jar old)) {
            throw new Refused("its running version isn't a plain jar");
        }
        final Path oldRoot = old.getRootPath();
        if (!"jar".equals(oldRoot.getFileSystem().provider().getScheme())) {
            throw new Refused("its running version runs from a folder or from inside another jar");
        }
        final boolean wasLive = running.getModInfos().stream().anyMatch(info -> LiveForgeMods.isLiveLoaded(info.getModId()));

        final Path staged = LiveModFile.stage(jar, jar.getFileName().toString());
        final FileSystem fresh = FileSystems.newFileSystem(staged);
        boolean committed = false;
        try {
            final Path newRoot = fresh.getRootDirectories().iterator().next();
            final Map<String, String> before = hashes(oldRoot);
            final Map<String, String> after = hashes(newRoot);
            final Changes changes = changes(before, after);
            final Manifest oldManifest = manifest(oldRoot);
            final Manifest newManifest = manifest(newRoot);
            if (LiveForgeMods.LOGGER.isDebugEnabled() && old.getManifest() != null) {
                LiveForgeMods.LOGGER.debug("{}: running manifest {}, file manifest {}", jar.getFileName(),
                        old.getManifest().getMainAttributes().entrySet(), oldManifest == null ? null : oldManifest.getMainAttributes().entrySet());
            }
            checkStartOnly(changes, oldManifest, newManifest, oldRoot, newRoot, old.getPackages());

            final Instrumentation instrumentation = LiveInstrumentation.get();
            final Map<String, ClassNode[]> raw = new HashMap<>();
            final Map<Class<?>, byte[]> definitions = new LinkedHashMap<>();
            prepare(changes.classes, oldRoot, newRoot, raw, definitions, instrumentation);

            final Swap swap = Swap.of(old);
            final Path primary = wasLive ? staged : jar;
            try {
                swap.apply(newRoot, primary);
                prepare(changes.classes, oldRoot, newRoot, raw, definitions, instrumentation);
                if (!definitions.isEmpty()) {
                    final List<ClassDefinition> all = new ArrayList<>();
                    definitions.forEach((type, bytes) -> all.add(new ClassDefinition(type, bytes)));
                    instrumentation.redefineClasses(all.toArray(ClassDefinition[]::new));
                }
            } catch (final Exception | LinkageError e) {
                swap.revert();
                if (e instanceof Refused refused) {
                    throw refused;
                }
                LiveForgeMods.LOGGER.warn("Java refused the new classes of {}", jar.getFileName(), e);
                throw new Refused("Java refused its new classes (" + LiveModLoad.rootMessage(e) + ")");
            }
            committed = true;
            updateVersions(running, jar, newManifest);
            if (wasLive) {
                LiveForgeMods.replaceSource(modIds, jar);
            }
            final Reloaded reloaded = reload(changes);
            final StringBuilder detail = new StringBuilder();
            if (changes.classes.isEmpty()) {
                detail.append("no code changed");
            } else {
                detail.append(changes.classes.size()).append(changes.classes.size() == 1 ? " class" : " classes").append(" changed");
                if (!definitions.isEmpty()) {
                    detail.append(", ").append(definitions.size()).append(" swapped in place");
                }
            }
            if (reloaded.assets() || reloaded.data()) {
                detail.append(reloaded.assets() && reloaded.data() ? "; data and resources reloaded" : reloaded.data() ? "; data reloaded" : "; resources reloaded");
            }
            reloaded.warnings().forEach(warning -> detail.append("; ").append(warning));
            LiveForgeMods.LOGGER.info("Updated {} live: {}", jar.getFileName(), detail);
            return new Outcome(true, detail.toString());
        } finally {
            if (!committed) {
                try {
                    fresh.close();
                    Files.deleteIfExists(staged);
                } catch (final IOException e) {
                    LiveForgeMods.LOGGER.debug("Could not remove the copy of {}", jar.getFileName(), e);
                }
            }
        }
    }

    private static ModFile runningFile(final Set<String> modIds) throws Refused {
        ModFile running = null;
        for (final String id : modIds) {
            final IModFileInfo info = ModList.getModFileById(id);
            if (info == null) {
                throw new Refused("the new version adds the mod " + id);
            }
            if (!(info.getFile() instanceof ModFile file) || running != null && running != file) {
                throw new Refused("its mods run from more than one jar");
            }
            running = file;
        }
        final Set<String> runningIds = new HashSet<>();
        running.getModInfos().forEach(info -> runningIds.add(info.getModId()));
        if (!runningIds.equals(modIds)) {
            throw new Refused("the new version has other mods in it (" + String.join(", ", modIds) + " instead of "
                    + String.join(", ", runningIds) + ")");
        }
        return running;
    }

    private static final class Changes {
        final List<String> classes = new ArrayList<>();
        final List<String> added = new ArrayList<>();
        final List<String> files = new ArrayList<>();
        boolean assets;
        boolean data;
    }

    private static Changes changes(final Map<String, String> before, final Map<String, String> after) {
        final Changes changes = new Changes();
        final Set<String> names = new TreeSet<>(before.keySet());
        names.addAll(after.keySet());
        for (final String name : names) {
            final String a = before.get(name);
            final String b = after.get(name);
            if (Objects.equals(a, b)) {
                continue;
            }
            if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                final String internal = name.substring(0, name.length() - ".class".length());
                if (a != null && b != null) {
                    changes.classes.add(internal);
                } else if (b != null) {
                    changes.added.add(internal);
                }
                continue;
            }
            changes.files.add(name);
            changes.assets |= name.startsWith("assets/") || name.equals("pack.mcmeta") || name.equals("pack.png");
            changes.data |= name.startsWith("data/") || name.equals("pack.mcmeta");
        }
        return changes;
    }

    private static void checkStartOnly(final Changes changes, final @Nullable Manifest oldManifest, final @Nullable Manifest newManifest,
            final Path oldRoot, final Path newRoot, final Set<String> packages) throws Refused, IOException {
        for (final String name : changes.files) {
            final String upper = name.toUpperCase(java.util.Locale.ROOT);
            if (upper.startsWith("META-INF/") && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA")
                    || upper.endsWith(".EC"))) {
                throw new Refused("it is a signed jar");
            }
            for (final String prefix : START_ONLY) {
                if (name.startsWith(prefix)) {
                    throw new Refused(switch (prefix) {
                        case "META-INF/jarjar/" -> "the libraries bundled in it changed";
                        case "META-INF/services/" -> "its service registrations changed";
                        case "META-INF/versions/" -> "its Java-version-specific classes changed";
                        case "META-INF/accesstransformer.cfg" -> "its access transformer changed";
                        default -> "its core mods changed";
                    });
                }
            }
            if (name.endsWith(".js") && name.startsWith("META-INF/") || name.endsWith("refmap.json")) {
                throw new Refused("its mixins or core mods changed");
            }
        }
        for (final String key : START_ATTRIBUTES) {
            if (!Objects.equals(attribute(oldManifest, key), attribute(newManifest, key))) {
                throw new Refused("its manifest entry " + key + " changed");
            }
        }
        final Set<String> mixinPackages = new HashSet<>();
        for (final Path root : List.of(oldRoot, newRoot)) {
            mixinPackages.addAll(mixinPackages(root));
        }
        for (final String name : changes.files) {
            if (name.endsWith(".json") && !name.contains("/") && isMixinConfig(name, oldRoot, newRoot)) {
                throw new Refused("its mixins changed");
            }
        }
        for (final List<String> list : List.of(changes.classes, changes.added)) {
            for (final String internal : list) {
                for (final String mixins : mixinPackages) {
                    if (internal.startsWith(mixins)) {
                        throw new Refused("its mixins changed");
                    }
                }
            }
        }
        for (final String internal : changes.added) {
            final int slash = internal.lastIndexOf('/');
            final String pkg = slash < 0 ? "" : internal.substring(0, slash).replace('/', '.');
            if (!packages.contains(pkg)) {
                throw new Refused("it adds the package " + pkg);
            }
            final ClassNode added = read(Files.readAllBytes(newRoot.resolve(internal + ".class")), ClassReader.SKIP_CODE);
            if (!forgeAnnotations(added).isEmpty()) {
                throw new Refused("its new class " + internal.replace('/', '.') + " has Forge annotations, read only at a start");
            }
        }
        for (final String internal : changes.classes) {
            final ClassNode a = read(Files.readAllBytes(oldRoot.resolve(internal + ".class")), ClassReader.SKIP_CODE);
            final ClassNode b = read(Files.readAllBytes(newRoot.resolve(internal + ".class")), ClassReader.SKIP_CODE);
            if (!forgeAnnotations(a).equals(forgeAnnotations(b))) {
                throw new Refused("the Forge annotations of " + internal.replace('/', '.') + " changed, which are read only at a start");
            }
        }
    }

    private static @Nullable String attribute(final @Nullable Manifest manifest, final String key) {
        return manifest == null ? null : manifest.getMainAttributes().getValue(new Attributes.Name(key));
    }

    private static boolean isMixinConfig(final String name, final Path oldRoot, final Path newRoot) {
        for (final Path root : List.of(oldRoot, newRoot)) {
            final Path file = root.resolve(name);
            if (Files.isRegularFile(file) && mixinPackage(file) != null) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> mixinPackages(final Path root) throws IOException {
        final Set<String> packages = new HashSet<>();
        try (Stream<Path> files = Files.list(root)) {
            for (final Path file : files.toList()) {
                final String name = file.getFileName() == null ? "" : file.getFileName().toString();
                if (name.endsWith(".json") && Files.isRegularFile(file)) {
                    final String pkg = mixinPackage(file);
                    if (pkg != null && !pkg.isBlank()) {
                        packages.add(pkg.replace('.', '/') + "/");
                    }
                }
            }
        }
        return packages;
    }

    private static @Nullable String mixinPackage(final Path file) {
        try {
            final com.google.gson.JsonElement json = com.google.gson.JsonParser.parseString(Files.readString(file));
            if (json.isJsonObject() && json.getAsJsonObject().has("package")) {
                return json.getAsJsonObject().get("package").getAsString();
            }
        } catch (final IOException | RuntimeException ignored) {
        }
        return null;
    }

    private static Set<String> forgeAnnotations(final ClassNode node) {
        final Set<String> found = new TreeSet<>();
        addForge(found, "", node.visibleAnnotations);
        addForge(found, "", node.invisibleAnnotations);
        for (final FieldNode field : node.fields) {
            addForge(found, field.name, field.visibleAnnotations);
            addForge(found, field.name, field.invisibleAnnotations);
        }
        for (final MethodNode method : node.methods) {
            addForge(found, method.name + method.desc, method.visibleAnnotations);
            addForge(found, method.name + method.desc, method.invisibleAnnotations);
        }
        return found;
    }

    private static void addForge(final Set<String> found, final String member, final @Nullable List<AnnotationNode> annotations) {
        if (annotations == null) {
            return;
        }
        for (final AnnotationNode annotation : annotations) {
            if (annotation.desc.startsWith("Lnet/minecraftforge/")) {
                found.add(member + "@" + annotation.desc + "=" + annotation.values);
            }
        }
    }

    private static void prepare(final List<String> changed, final Path oldRoot, final Path newRoot, final Map<String, ClassNode[]> raw,
            final Map<Class<?>, byte[]> definitions, final Instrumentation instrumentation) throws Refused, IOException {
        final Map<String, Class<?>> loaded = new LinkedHashMap<>();
        for (final String internal : changed) {
            final Class<?> type = GameLayer.loadedClass(internal.replace('/', '.'));
            if (type != null && !definitions.containsKey(type) && instrumentation.isModifiableClass(type)) {
                loaded.put(internal, type);
            }
        }
        if (loaded.isEmpty()) {
            return;
        }
        for (final String internal : loaded.keySet()) {
            final ClassNode[] pair = raw.computeIfAbsent(internal, name -> new ClassNode[2]);
            if (pair[0] == null) {
                pair[0] = read(Files.readAllBytes(oldRoot.resolve(internal + ".class")), 0);
                pair[1] = read(Files.readAllBytes(newRoot.resolve(internal + ".class")), 0);
            }
            final String shape = shapeChange(pair[0], pair[1]);
            if (shape != null) {
                throw new Refused("the loaded class " + internal.replace('/', '.') + " changed its " + shape);
            }
        }
        final Map<Class<?>, byte[]> current = LiveMixins.capture(instrumentation, loaded.values());
        for (final Map.Entry<String, Class<?>> entry : loaded.entrySet()) {
            final byte[] bytes = current.get(entry.getValue());
            if (bytes == null) {
                throw new Refused("the running class " + entry.getKey().replace('/', '.') + " could not be read");
            }
            final ClassNode[] pair = raw.get(entry.getKey());
            final byte[] rebuilt = rebuild(entry.getKey(), bytes, pair[0], pair[1]);
            if (rebuilt != null) {
                definitions.put(entry.getValue(), rebuilt);
            }
        }
    }

    private static @Nullable String shapeChange(final ClassNode a, final ClassNode b) {
        if (a.access != b.access) {
            return "modifiers";
        }
        if (!Objects.equals(a.superName, b.superName)) {
            return "superclass";
        }
        if (!Objects.equals(a.interfaces, b.interfaces)) {
            return "interfaces";
        }
        if (!Objects.equals(a.nestHostClass, b.nestHostClass) || !Objects.equals(a.nestMembers, b.nestMembers)
                || !Objects.equals(a.permittedSubclasses, b.permittedSubclasses)) {
            return "nested or sealed classes";
        }
        if (!Objects.equals(components(a.recordComponents), components(b.recordComponents))) {
            return "record components";
        }
        if (!fields(a).equals(fields(b))) {
            return "fields";
        }
        if (!methods(a).equals(methods(b))) {
            return "methods (some were added, removed or renamed)";
        }
        return null;
    }

    private static List<String> components(final @Nullable List<RecordComponentNode> components) {
        if (components == null) {
            return List.of();
        }
        return components.stream().map(component -> component.name + component.descriptor).toList();
    }

    private static Map<String, String> fields(final ClassNode node) {
        final Map<String, String> fields = new HashMap<>();
        for (final FieldNode field : node.fields) {
            fields.put(field.name + field.desc, field.access + "=" + field.value);
        }
        return fields;
    }

    private static Map<String, Integer> methods(final ClassNode node) {
        final Map<String, Integer> methods = new HashMap<>();
        for (final MethodNode method : node.methods) {
            methods.put(method.name + method.desc, method.access);
        }
        return methods;
    }

    private static byte @Nullable [] rebuild(final String internal, final byte[] current, final ClassNode before, final ClassNode after)
            throws Refused {
        final ClassReader reader = new ClassReader(current);
        final ClassNode node = new ClassNode();
        reader.accept(node, 0);
        final Map<String, MethodNode> old = new HashMap<>();
        before.methods.forEach(method -> old.put(method.name + method.desc, method));
        final Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < node.methods.size(); i++) {
            index.put(node.methods.get(i).name + node.methods.get(i).desc, i);
        }
        boolean changed = false;
        for (final MethodNode fresh : after.methods) {
            final String key = fresh.name + fresh.desc;
            final MethodNode was = old.get(key);
            if (was == null || body(was).equals(body(fresh))) {
                continue;
            }
            if (key.equals("<clinit>()V")) {
                throw new Refused("the static set-up of the loaded class " + internal.replace('/', '.') + " changed");
            }
            final Integer at = index.get(key);
            if (at == null) {
                continue;
            }
            final MethodNode running = node.methods.get(at);
            if (!body(running).equals(body(was))) {
                throw new Refused(internal.replace('/', '.') + "." + fresh.name + " was changed by another mod (a mixin or a transformer)");
            }
            fresh.access = running.access;
            node.methods.set(at, fresh);
            changed = true;
        }
        if (!changed) {
            return null;
        }
        final ClassWriter writer = new ClassWriter(reader, 0);
        node.accept(writer);
        return writer.toByteArray();
    }

    static String body(final MethodNode method) {
        final Map<LabelNode, Integer> labels = new IdentityHashMap<>();
        final Set<LabelNode> used = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof JumpInsnNode jump) {
                used.add(jump.label);
            } else if (insn instanceof TableSwitchInsnNode table) {
                used.add(table.dflt);
                used.addAll(table.labels);
            } else if (insn instanceof LookupSwitchInsnNode lookup) {
                used.add(lookup.dflt);
                used.addAll(lookup.labels);
            }
        }
        for (final TryCatchBlockNode block : method.tryCatchBlocks) {
            used.add(block.start);
            used.add(block.end);
            used.add(block.handler);
        }
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof LabelNode label && used.contains(label)) {
                labels.put(label, labels.size());
            }
        }
        final StringBuilder out = new StringBuilder();
        for (final AbstractInsnNode insn : method.instructions) {
            switch (insn) {
                case LabelNode label -> {
                    final Integer id = labels.get(label);
                    if (id != null) {
                        out.append('L').append(id);
                    }
                }
                case LineNumberNode ignored -> {
                    continue;
                }
                case FrameNode ignored -> {
                    continue;
                }
                case InsnNode plain -> out.append(plain.getOpcode());
                case IntInsnNode value -> out.append(value.getOpcode()).append(' ').append(value.operand);
                case VarInsnNode variable -> out.append(variable.getOpcode()).append(' ').append(variable.var);
                case IincInsnNode iinc -> out.append("iinc ").append(iinc.var).append(' ').append(iinc.incr);
                case TypeInsnNode type -> out.append(type.getOpcode()).append(' ').append(type.desc);
                case FieldInsnNode field -> out.append(field.getOpcode()).append(' ').append(field.owner).append('.').append(field.name)
                        .append(field.desc);
                case MethodInsnNode call -> out.append(call.getOpcode()).append(' ').append(call.owner).append('.').append(call.name)
                        .append(call.desc).append(call.itf ? " i" : "");
                case InvokeDynamicInsnNode indy -> out.append("indy ").append(indy.name).append(indy.desc).append(' ').append(indy.bsm)
                        .append(java.util.Arrays.deepToString(indy.bsmArgs));
                case JumpInsnNode jump -> out.append(jump.getOpcode()).append(" L").append(labels.get(jump.label));
                case LdcInsnNode ldc -> out.append("ldc ").append(ldc.cst.getClass().getSimpleName()).append(':').append(ldc.cst);
                case TableSwitchInsnNode table -> {
                    out.append("table ").append(table.min).append(' ').append(table.max).append(" L").append(labels.get(table.dflt));
                    table.labels.forEach(label -> out.append(" L").append(labels.get(label)));
                }
                case LookupSwitchInsnNode lookup -> {
                    out.append("lookup ").append(lookup.keys).append(" L").append(labels.get(lookup.dflt));
                    lookup.labels.forEach(label -> out.append(" L").append(labels.get(label)));
                }
                case MultiANewArrayInsnNode array -> out.append("multianewarray ").append(array.desc).append(' ').append(array.dims);
                default -> out.append(insn.getClass().getSimpleName()).append(' ').append(insn.getOpcode());
            }
            out.append(';');
        }
        for (final TryCatchBlockNode block : method.tryCatchBlocks) {
            out.append("try L").append(labels.get(block.start)).append(" L").append(labels.get(block.end)).append(" L")
                    .append(labels.get(block.handler)).append(' ').append(block.type).append(';');
        }
        return out.toString();
    }

    private static ClassNode read(final byte[] bytes, final int flags) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, flags);
        return node;
    }

    private record Swap(Jar jar, Field root, Field rootUri, Field primary, Object[] before) {
        static Swap of(final Jar jar) {
            final Field root = Access.field(Jar.class, "filesystemRoot");
            final Field rootUri = Access.field(Jar.class, "filesystemRootUri");
            final Field primary = Access.field(Jar.class, "filesystemPrimary");
            final Object[] before = {Access.get(root, jar), Access.get(rootUri, jar), Access.get(primary, jar)};
            return new Swap(jar, root, rootUri, primary, before);
        }

        void apply(final Path newRoot, final Path newPrimary) {
            final URI uri = Access.invoke(Access.method(Jar.class, "fixUri", Path.class), null, newRoot);
            Access.set(rootUri, jar, uri);
            Access.set(primary, jar, newPrimary);
            Access.set(root, jar, newRoot);
        }

        void revert() {
            Access.set(root, jar, before[0]);
            Access.set(rootUri, jar, before[1]);
            Access.set(primary, jar, before[2]);
        }
    }

    private static @Nullable Manifest manifest(final Path root) throws IOException {
        final Path file = root.resolve("META-INF/MANIFEST.MF");
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            return new Manifest(in);
        }
    }

    private static Map<String, String> hashes(final Path root) throws IOException {
        final Map<String, String> hashes = new HashMap<>();
        final MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-1");
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (final Path file : files.toList()) {
                if (!Files.isRegularFile(file)) {
                    continue;
                }
                String name = root.relativize(file).toString().replace('\\', '/');
                if (name.startsWith("/")) {
                    name = name.substring(1);
                }
                if (name.equals("META-INF/MANIFEST.MF") || name.equals("META-INF/mods.toml")) {
                    continue;
                }
                hashes.put(name, HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file))));
            }
        }
        return hashes;
    }

    private static void updateVersions(final ModFile running, final Path jar, final @Nullable Manifest manifest) {
        final LiveCompanions.Declared declared = LiveCompanions.declared(jar);
        if (declared == null) {
            return;
        }
        for (final IModInfo info : running.getModInfos()) {
            final String version = declared.versions().get(info.getModId());
            if (version != null && info.getVersion() instanceof DefaultArtifactVersion artifact) {
                artifact.parseVersion(version);
            }
        }
        final String jarVersion = attribute(manifest, "Implementation-Version");
        if (jarVersion != null) {
            try {
                Access.set(Access.field(ModFile.class, "jarVersion"), running, jarVersion);
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.debug("Could not update the jar version of {}", jar.getFileName(), e);
            }
        }
    }

    private record Reloaded(boolean data, boolean assets, List<String> warnings) {}

    private static Reloaded reload(final Changes changes) {
        final List<String> warnings = new ArrayList<>();
        final List<CompletableFuture<?>> waits = new ArrayList<>();
        final MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        final boolean data = changes.data && server != null && server.isRunning();
        final boolean assets = changes.assets && FMLEnvironment.dist.isClient();
        if (data) {
            final CompletableFuture<Void> dataDone = new CompletableFuture<>();
            server.execute(() -> {
                try {
                    final PackRepository repository = server.getPackRepository();
                    repository.reload();
                    server.reloadResources(repository.getSelectedIds()).whenComplete((done, error) -> {
                        if (error != null) {
                            dataDone.completeExceptionally(error);
                        } else {
                            dataDone.complete(null);
                        }
                    });
                } catch (final Throwable t) {
                    dataDone.completeExceptionally(t);
                }
            });
            waits.add(dataDone.exceptionally(error -> {
                LiveForgeMods.LOGGER.warn("Reloading data after a live update failed", error);
                warnings.add("reloading data failed: " + LiveModLoad.rootMessage(error));
                return null;
            }));
        }
        if (assets) {
            final CompletableFuture<Void> resources = new CompletableFuture<>();
            LiveClient.execute(() -> {
                try {
                    LiveClient.reloadResources(List.of()).whenComplete((done, error) -> {
                        if (error != null) {
                            resources.completeExceptionally(error);
                        } else {
                            resources.complete(null);
                        }
                    });
                } catch (final Throwable t) {
                    resources.completeExceptionally(t);
                }
            });
            waits.add(resources.exceptionally(error -> {
                LiveForgeMods.LOGGER.warn("Reloading resources after a live update failed", error);
                warnings.add("reloading resources failed: " + LiveModLoad.rootMessage(error));
                return null;
            }));
        }
        try {
            CompletableFuture.allOf(waits.toArray(CompletableFuture[]::new)).get(5, TimeUnit.MINUTES);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (final Exception e) {
            warnings.add("the reload did not finish: " + LiveModLoad.rootMessage(e));
        }
        return new Reloaded(data, assets, warnings);
    }
}
