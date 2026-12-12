package com.afterburner.loader.forge;

import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.io.InputStream;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.Attributes;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigSource;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.service.MixinService;

final class LiveMixins {
    private static final String TRANSFORMER = "org.spongepowered.asm.mixin.transformer.";
    private static final ThreadLocal<Boolean> PRETEND_UNLOADED = ThreadLocal.withInitial(() -> false);
    private static final AtomicInteger COMPANIONS = new AtomicInteger();
    private static final Object LOCK = new Object();

    private static final Map<String, BytecodeRewriter.Moved> MOVED = new ConcurrentHashMap<>();
    private static final Set<String> ADDED_INTERFACES = ConcurrentHashMap.newKeySet();
    private static final Set<String> LIVE_FIELDS = ConcurrentHashMap.newKeySet();
    private static final Set<String> MOVED_METHOD_NAMES = ConcurrentHashMap.newKeySet();
    private static final Set<String> MOVED_FIELD_NAMES = ConcurrentHashMap.newKeySet();
    private static final Set<Module> LIVE_MODULES = ConcurrentHashMap.newKeySet();
    private static final Set<Module> NETWORK_MODULES = ConcurrentHashMap.newKeySet();
    private static final boolean CLIENT = net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient();
    private static final Set<String> AT_OWNERS = ConcurrentHashMap.newKeySet();
    private static final Map<String, Map<String, String>> INTERFACE_FIELDS = new ConcurrentHashMap<>();
    private static volatile Needles gameNeedles = Needles.NONE;
    private static volatile Needles modNeedles = Needles.NONE;
    private static boolean laterClassesInstalled;
    private static boolean trackerPatched;

    private LiveMixins() {}

    record Declared(List<String> configs, List<String> connectors) {
        boolean isEmpty() {
            return configs.isEmpty() && connectors.isEmpty();
        }
    }

    static Declared declared(final List<SecureJar> jars) {
        final List<String> configs = new ArrayList<>();
        final List<String> connectors = new ArrayList<>();
        for (final SecureJar jar : jars) {
            final Attributes attributes = jar.moduleDataProvider().getManifest().getMainAttributes();
            final String names = attributes.getValue("MixinConfigs");
            if (names != null) {
                for (final String name : names.split(",")) {
                    if (!name.isBlank() && !configs.contains(name.strip())) {
                        configs.add(name.strip());
                    }
                }
            }
            final String connector = attributes.getValue("MixinConnector");
            if (connector != null && !connector.isBlank()) {
                connectors.add(connector.strip());
            }
        }
        return new Declared(configs, connectors);
    }

    static void apply(final LiveModFile file, final ModuleLayer layer, final List<String> warnings) {
        final Declared declared = declared(file.jars);
        final List<String[]> openedFinals = new ArrayList<>();
        final Set<String> atOwners = accessTransformerOwners(file, warnings, openedFinals);
        if (declared.isEmpty() && atOwners.isEmpty()) {
            watchNetwork(layer);
            return;
        }
        final Instrumentation instrumentation;
        try {
            instrumentation = LiveInstrumentation.get();
        } catch (final IllegalStateException e) {
            if (!declared.isEmpty()) {
                throw new LiveLoadException.NeedsRestart(file.displayName() + " changes Minecraft's code with Mixin, and " + e.getMessage()
                        + "; it takes effect at the next start.");
            }
            warnings.add(file.displayName() + " widens access to game classes; " + e.getMessage() + ", so code relying on that may fail until restart");
            return;
        }
        synchronized (LOCK) {
            LIVE_MODULES.addAll(GameLayer.modules(layer));
            AT_OWNERS.addAll(atOwners);
            readGameModules(instrumentation, layer);
            if (!declared.isEmpty()) {
                applyMixins(file, layer, declared, instrumentation, warnings);
            }
            if (!openedFinals.isEmpty()) {
                LiveFinalOverrides.open(openedFinals, instrumentation, warnings);
            }
            final List<LiveRelocation.Pending> relocations = atOwners.isEmpty() ? List.of()
                    : LiveRelocation.plan(file.jars, LiveMixins::hiddenFrom, warnings);
            updateNeedles();
            installLaterClasses(instrumentation);
            LiveRelocation.define(relocations, warnings);
        }
    }

    private static void installLaterClasses(final Instrumentation instrumentation) {
        if (!laterClassesInstalled) {
            rewriteLater(null, "afterburner/Warmup", warmupClass());
            LiveNetwork.rewrite(new ClassNode());
            LiveNetwork.mentionedBy("");
            instrumentation.addTransformer(new LaterClasses(), false);
            laterClassesInstalled = true;
        }
    }

    private static void watchNetwork(final ModuleLayer layer) {
        if (!CLIENT) {
            return;
        }
        final Instrumentation instrumentation;
        try {
            instrumentation = LiveInstrumentation.get();
        } catch (final IllegalStateException e) {
            return;
        }
        synchronized (LOCK) {
            NETWORK_MODULES.addAll(GameLayer.modules(layer));
            installLaterClasses(instrumentation);
        }
    }

    private static void applyMixins(final LiveModFile file, final ModuleLayer layer, final Declared declared,
            final Instrumentation instrumentation, final List<String> warnings) {
        final MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
        final Object processor = processor(environment);
        final Thread thread = Thread.currentThread();
        final ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(new JarResources(GameLayer.gameClassLoader(), file.jars));
        final List<Object> ours = new ArrayList<>();
        Prepared prepared = null;
        try {
            prepared = underMixinLocks(processor, () -> {
                patchTracker();
                final Set<Config> before = new HashSet<>(Mixins.getConfigs());
                final IMixinConfigSource source = new IMixinConfigSource() {
                    @Override
                    public String getId() {
                        return file.modIds().isEmpty() ? file.displayName() : file.modIds().getFirst();
                    }

                    @Override
                    public String getDescription() {
                        return file.displayName() + " (loaded live)";
                    }
                };
                for (final String name : declared.configs()) {
                    Mixins.addConfiguration(name, source);
                }
                for (final String connector : declared.connectors()) {
                    runConnector(connector);
                }
                final List<Config> added = new ArrayList<>(Mixins.getConfigs());
                added.removeAll(before);
                if (added.isEmpty()) {
                    warnings.add("Its Mixin configs " + declared.configs() + " could not be read or were already registered");
                    return null;
                }
                final int transformed = Access.get(processor, Reflection.PROCESSOR, "transformedCount");
                Access.set(processor, Reflection.PROCESSOR, "transformedCount", Math.max(1, transformed));
                PRETEND_UNLOADED.set(true);
                try {
                    Access.invoke(Reflection.SELECT, processor, environment);
                } finally {
                    PRETEND_UNLOADED.set(false);
                }
                final List<?> selected = Access.get(processor, Reflection.PROCESSOR, "configs");
                for (final Config handle : added) {
                    final Object config = handle.getConfig();
                    if (selected.contains(config)) {
                        ours.add(config);
                    } else {
                        warnings.add("Mixin config " + handle.getName() + " is for another phase and was not applied");
                    }
                }
                return prepare(environment, processor, ours, instrumentation, warnings);
            });
            if (prepared != null) {
                commit(prepared, layer, instrumentation, warnings);
            }
            APPLIED.put(file, new Applied(processor, List.copyOf(ours), prepared));
        } catch (final RuntimeException | Error e) {
            removeConfigs(processor, ours);
            if (prepared != null) {
                prepared.forget();
            }
            if (e instanceof LiveLoadException) {
                throw e;
            }
            LiveForgeMods.LOGGER.error("Applying the mixins of {} failed", file.displayName(), e);
            throw new LiveLoadException(file.displayName() + "'s mixins could not be applied: " + LiveModLoad.rootMessage(e));
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static <T> T underMixinLocks(final Object processor, final java.util.function.Supplier<T> body) {
        final List<?> processors = launchPluginProcessors();
        if (processors == null) {
            synchronized (processor) {
                return body.get();
            }
        }
        synchronized (processors) {
            return nestedLocks(new ArrayList<>(processors), 0, processor, body);
        }
    }

    private static <T> T nestedLocks(final List<?> locks, final int index, final Object processor, final java.util.function.Supplier<T> body) {
        if (index == locks.size()) {
            synchronized (processor) {
                return body.get();
            }
        }
        synchronized (locks.get(index)) {
            return nestedLocks(locks, index + 1, processor, body);
        }
    }

    private static @Nullable List<?> pluginProcessors;
    private static boolean pluginProcessorsLooked;

    private static synchronized @Nullable List<?> launchPluginProcessors() {
        if (!pluginProcessorsLooked) {
            pluginProcessorsLooked = true;
            try {
                final Class<?> launcherType = Class.forName("cpw.mods.modlauncher.Launcher", false, LiveMixins.class.getClassLoader());
                final Object launcher = launcherType.getField("INSTANCE").get(null);
                final Object handler = Access.get(launcher, launcherType, "launchPlugins");
                final Map<?, ?> plugins = Access.get(handler, handler.getClass(), "plugins");
                final Object plugin = plugins.get("mixin");
                for (Class<?> type = plugin == null ? null : plugin.getClass(); type != null; type = type.getSuperclass()) {
                    try {
                        type.getDeclaredField("processors");
                    } catch (final NoSuchFieldException e) {
                        continue;
                    }
                    pluginProcessors = Access.get(plugin, type, "processors");
                    break;
                }
            } catch (final ReflectiveOperationException | RuntimeException e) {
                LiveForgeMods.LOGGER.debug("Mixin's launch plugin was not found; live mixins take only the processor lock", e);
            }
            if (pluginProcessors == null) {
                LiveForgeMods.LOGGER.warn("Mixin's launch plugin was not found; a class loading on another thread during a live mixin load could deadlock");
            }
        }
        return pluginProcessors;
    }

    private static void runConnector(final String className) {
        try {
            final Class<?> type = Class.forName(className, true, Thread.currentThread().getContextClassLoader());
            final Object connector = type.getDeclaredConstructor().newInstance();
            type.getMethod("connect").invoke(connector);
        } catch (final InvocationTargetException e) {
            throw Access.rethrow(e.getCause() == null ? e : e.getCause());
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Mixin connector " + className + " could not run", e);
        }
    }

    private record Applied(Object processor, List<Object> configs, @Nullable Prepared prepared) {
    }

    private static final Map<LiveModFile, Applied> APPLIED = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    record JoinHook(String owner, MethodHandle handle) {
    }

    static List<JoinHook> joinHooks(final LiveModFile file) {
        final Applied applied = APPLIED.get(file);
        return applied != null && applied.prepared() != null ? List.copyOf(applied.prepared().joinHooks) : List.of();
    }

    static void keep(final LiveModFile file) {
        APPLIED.remove(file);
    }

    static void undo(final LiveModFile file) {
        final Applied applied = APPLIED.remove(file);
        if (applied == null) {
            return;
        }
        if (applied.prepared() != null) {
            try {
                restore(applied.prepared(), LiveInstrumentation.get());
                LiveForgeMods.LOGGER.info("Put back {} game classes the failed mod's mixins had changed", applied.prepared().originals.size());
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.error("Could not put back the classes the failed mod's mixins changed", e);
            }
            synchronized (LOCK) {
                applied.prepared().forget();
                updateNeedles();
            }
        }
        removeConfigs(applied.processor(), applied.configs());
    }

    private static void removeConfigs(final Object processor, final List<Object> configs) {
        if (configs.isEmpty()) {
            return;
        }
        synchronized (processor) {
            final List<?> selected = Access.get(processor, Reflection.PROCESSOR, "configs");
            selected.removeAll(configs);
        }
    }

    private static final class Prepared {
        final List<MixinFlattener> targets = new ArrayList<>();
        final Map<String, BytecodeRewriter.Moved> moved = new HashMap<>();
        final Set<String> newInterfaces = new HashSet<>();
        final Map<String, Map<String, String>> interfaceFields = new HashMap<>();
        final Map<Class<?>, byte[]> originals = new HashMap<>();
        final List<JoinHook> joinHooks = new ArrayList<>();

        void forget() {
            for (final String owner : moved.keySet()) {
                MOVED.remove(owner);
            }
            ADDED_INTERFACES.removeAll(newInterfaces);
            for (final String owner : interfaceFields.keySet()) {
                INTERFACE_FIELDS.remove(owner);
            }
        }
    }

    private static @Nullable Prepared prepare(final MixinEnvironment environment, final Object processor, final List<Object> configs,
            final Instrumentation instrumentation, final List<String> warnings) {
        final Map<String, SortedSet<Object>> mixins = new LinkedHashMap<>();
        final Map<String, Class<?>> loaded = new LinkedHashMap<>();
        final Map<String, Boolean> required = new HashMap<>();
        for (final Object config : configs) {
            final boolean isRequired = Access.invoke(Reflection.IS_REQUIRED, config);
            final Set<String> targets = Access.invoke(Reflection.GET_TARGETS, config);
            for (final String target : targets) {
                final Class<?> type = GameLayer.loadedClass(target);
                if (type == null) {
                    continue;
                }
                if (!instrumentation.isModifiableClass(type)) {
                    warnings.add("Can't change " + target + ", so its mixins are skipped");
                    continue;
                }
                loaded.put(target, type);
                final List<?> forTarget = Access.invoke(Reflection.GET_MIXINS_FOR, config, target);
                mixins.computeIfAbsent(target, ignored -> new TreeSet<>()).addAll(forTarget);
                required.merge(target, isRequired, Boolean::logicalOr);
            }
        }
        mixins.values().removeIf(Set::isEmpty);
        if (mixins.isEmpty()) {
            return null;
        }
        final Map<Class<?>, byte[]> current = capture(instrumentation, loaded.values());
        final Prepared prepared = new Prepared();
        final Object extensions = Access.get(processor, Reflection.PROCESSOR, "extensions");
        final String sessionId = Access.get(processor, Reflection.PROCESSOR, "sessionId");
        final List<?> selected = Access.get(processor, Reflection.PROCESSOR, "configs");
        for (final Map.Entry<String, SortedSet<Object>> entry : mixins.entrySet()) {
            final String name = entry.getKey();
            final Class<?> type = loaded.get(name);
            final byte[] bytes = current.get(type);
            if (bytes == null) {
                fail(required.get(name), "Could not read the loaded class " + name, warnings);
                continue;
            }
            final ClassNode original = read(bytes);
            ClassNode mixed = read(bytes);
            restoreMethodOrder(name, original, mixed);
            Set<AbstractInsnNode> before = MixinFlattener.instructions(mixed);
            Set<AbstractInsnNode> boundary = before;
            final LiveRemix.Applier applier = (node, set) -> applyTo(environment, extensions, sessionId, name, node, set);
            List<String> problems;
            Throwable failure = null;
            boolean alone = false;
            try {
                problems = applier.apply(mixed, entry.getValue());
            } catch (final RuntimeException | Error e) {
                if (e instanceof LiveLoadException) {
                    throw e;
                }
                problems = List.of("Mixins into " + name + " failed: " + LiveModLoad.rootMessage(e));
                failure = e;
            }
            if (!problems.isEmpty()) {
                LiveForgeMods.LOGGER.debug("Applying mixins to the loaded class {} as it is failed: {}", name, problems, failure);
                final LiveRemix.Result remixed = remix(name, entry.getValue(), selected, configs, applier);
                if (remixed != null) {
                    mixed = remixed.mixed();
                    before = remixed.before();
                    boundary = remixed.boundary();
                    problems = List.of();
                    failure = null;
                } else {
                    alone = startupMixins(name, selected, configs).isEmpty() && !MOVED.containsKey(name.replace('.', '/'));
                    if (failure != null) {
                        LiveForgeMods.LOGGER.error("Applying mixins to the loaded class {} failed", name, failure);
                    }
                }
            }
            final boolean failed = failure != null;
            if (failed && alone && Boolean.TRUE.equals(required.get(name))) {
                throw new LiveLoadException.Incompatible(incompatible(name, failure), failure);
            }
            for (final String problem : problems) {
                fail(required.get(name), problem, warnings);
            }
            if (failed) {
                continue;
            }
            final MixinFlattener flattener = new MixinFlattener(type, bytes, original, mixed, before, boundary, COMPANIONS.incrementAndGet());
            if (flattener.changed()) {
                prepared.targets.add(flattener);
                prepared.originals.put(type, bytes);
            }
        }
        if (prepared.targets.isEmpty()) {
            return null;
        }
        for (final MixinFlattener target : prepared.targets) {
            prepared.moved.put(target.original.name, target.plan());
            for (final String iface : target.addedInterfaces) {
                if (ADDED_INTERFACES.add(iface)) {
                    prepared.newInterfaces.add(iface);
                }
            }
        }
        for (final MixinFlattener target : prepared.targets) {
            if (!target.addedInterfaces.isEmpty()) {
                final Map<String, String> fields = interfaceFields(target.original, target.addedInterfaces);
                if (!fields.isEmpty()) {
                    prepared.interfaceFields.put(target.original.name, fields);
                }
            }
        }
        MOVED.putAll(prepared.moved);
        for (final BytecodeRewriter.Moved moved : prepared.moved.values()) {
            MOVED_METHOD_NAMES.addAll(moved.methods().keySet());
            MOVED_FIELD_NAMES.addAll(moved.fields().keySet());
        }
        INTERFACE_FIELDS.putAll(prepared.interfaceFields);
        final Map<String, ClassNode> originals = new HashMap<>();
        for (final MixinFlattener target : prepared.targets) {
            originals.put(target.original.name, target.original);
        }
        for (final MixinFlattener target : prepared.targets) {
            target.build(MOVED::get, ADDED_INTERFACES::contains, policy(target.original.name, false, originals),
                    policy(target.original.name, true, originals));
            for (final String warning : target.warnings) {
                warnings.add("A mixin " + warning);
            }
        }
        return prepared;
    }

    private static List<String> applyTo(final MixinEnvironment environment, final Object extensions, final String sessionId,
            final String name, final ClassNode node, final SortedSet<Object> mixins) {
        final Object context;
        try {
            context = Reflection.CONTEXT.newInstance(environment, extensions, sessionId, name, node, mixins);
        } catch (final InvocationTargetException e) {
            throw Access.rethrow(e.getCause() == null ? e : e.getCause());
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("This Mixin version is not supported", e);
        }
        Access.invoke(Reflection.APPLY, context);
        final List<?> suppressed = Access.invoke(Reflection.SUPPRESSED, context);
        final List<String> problems = new ArrayList<>();
        for (final Object problem : suppressed) {
            problems.add("Mixin into " + name + ": " + ((Throwable) problem).getMessage());
        }
        return problems;
    }

    private static LiveRemix.@Nullable Result remix(final String name, final SortedSet<Object> added, final List<?> selected,
            final List<Object> ours, final LiveRemix.Applier applier) {
        if (LIVE_FIELDS.contains(name.replace('.', '/'))) {
            LiveForgeMods.LOGGER.warn("Not mixing {} again: mixins of mods loaded live before added fields to it", name);
            return null;
        }
        final SortedSet<Object> startup = startupMixins(name, selected, ours);
        startup.removeAll(added);
        if (startup.isEmpty()) {
            return null;
        }
        return LiveRemix.remix(name, added, startup, applier);
    }

    private static SortedSet<Object> startupMixins(final String name, final List<?> selected, final List<Object> ours) {
        final SortedSet<Object> startup = new TreeSet<>();
        for (final Object config : selected) {
            if (!ours.contains(config) && Access.<Boolean>invoke(Reflection.HAS_MIXINS_FOR, config, name)) {
                startup.addAll(Access.<List<?>>invoke(Reflection.GET_MIXINS_FOR, config, name));
            }
        }
        return startup;
    }

    private static String incompatible(final String className, final Throwable failure) {
        final String target = className.substring(className.lastIndexOf('.') + 1);
        final String message = String.valueOf(LiveModLoad.rootMessage(failure));
        final java.util.regex.Matcher which = java.util.regex.Pattern.compile("[\\w.-]+\\.json:([\\w$.]+)").matcher(message);
        final String mixin = which.find() ? which.group(1) : null;
        final boolean noTarget = message.contains("failed injection check") || message.contains("did not match the required number");
        return "it doesn't work with this Minecraft and Forge version: "
                + (mixin == null ? "its mixins into " + target + " fail" : "its mixin " + mixin + (noTarget ? " finds nothing to change in " : " fails on ") + target)
                + ", which would stop the game at a normal start too";
    }

    static boolean isMovedMethod(final String nameAndDesc) {
        return MOVED_METHOD_NAMES.contains(nameAndDesc);
    }

    static boolean isMovedField(final String nameAndDesc) {
        return MOVED_FIELD_NAMES.contains(nameAndDesc);
    }

    private static Map<String, String> interfaceFields(final ClassNode original, final Collection<String> added) {
        final Map<String, String> found = new HashMap<>();
        final java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>(added);
        final Set<String> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            final String iface = queue.poll();
            if (!seen.add(iface)) {
                continue;
            }
            final ClassNode node;
            try {
                node = MixinService.getService().getBytecodeProvider().getClassNode(iface);
            } catch (final ClassNotFoundException | IOException e) {
                continue;
            }
            for (final FieldNode field : node.fields) {
                if ((field.access & Opcodes.ACC_STATIC) != 0) {
                    found.putIfAbsent(field.name + ":" + field.desc, iface);
                }
            }
            if (node.interfaces != null) {
                queue.addAll(node.interfaces);
            }
        }
        found.keySet().removeIf(key -> {
            final int colon = key.indexOf(':');
            return reachesField(original, key.substring(0, colon), key.substring(colon + 1));
        });
        return found;
    }

    private static boolean reachesField(final ClassNode original, final String name, final String desc) {
        for (final FieldNode field : original.fields) {
            if (field.name.equals(name) && field.desc.equals(desc)) {
                return true;
            }
        }
        final Set<String> interfaces = new HashSet<>(original.interfaces != null ? original.interfaces : List.of());
        String superName = original.superName;
        for (int depth = 0; superName != null && depth < 64; depth++) {
            final ClassInfo info = ClassInfo.forName(superName);
            if (info == null) {
                break;
            }
            if (info.findField(name, desc, ClassInfo.INCLUDE_ALL) != null) {
                return true;
            }
            interfaces.addAll(info.getInterfaces());
            superName = info.getSuperName();
        }
        final java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>(interfaces);
        final Set<String> seen = new HashSet<>();
        while (!queue.isEmpty()) {
            final String iface = queue.poll();
            if (!seen.add(iface)) {
                continue;
            }
            final ClassInfo info = ClassInfo.forName(iface);
            if (info == null) {
                continue;
            }
            if (info.findField(name, desc, ClassInfo.INCLUDE_ALL) != null) {
                return true;
            }
            queue.addAll(info.getInterfaces());
        }
        return false;
    }

    static @Nullable String interfaceField(final String owner, final String name, final String desc) {
        if (INTERFACE_FIELDS.isEmpty()) {
            return null;
        }
        final String key = name + ":" + desc;
        String current = owner;
        for (int depth = 0; current != null && depth < 64; depth++) {
            final Map<String, String> fields = INTERFACE_FIELDS.get(current);
            final String iface = fields != null ? fields.get(key) : null;
            if (iface != null) {
                return iface;
            }
            if (depth == 0 && !mayReachInterfaceField(key)) {
                return null;
            }
            if (current.startsWith("java/")) {
                return null;
            }
            final ClassInfo info = ClassInfo.forName(current);
            current = info != null ? info.getSuperName() : null;
        }
        return null;
    }

    private static boolean mayReachInterfaceField(final String key) {
        for (final Map<String, String> fields : INTERFACE_FIELDS.values()) {
            if (fields.containsKey(key)) {
                return true;
            }
        }
        return false;
    }

    private static void fail(final @Nullable Boolean required, final String message, final List<String> warnings) {
        if (Boolean.TRUE.equals(required)) {
            throw new LiveLoadException(message);
        }
        warnings.add(message);
    }

    static Map<Class<?>, byte[]> capture(final Instrumentation instrumentation, final Collection<Class<?>> classes) {
        final Map<Class<?>, byte[]> captured = new ConcurrentHashMap<>();
        final Set<Class<?>> wanted = Set.copyOf(classes);
        final ClassFileTransformer capture = new ClassFileTransformer() {
            @Override
            public byte @Nullable [] transform(final Module module, final ClassLoader loader, final String name, final Class<?> redefining,
                    final ProtectionDomain domain, final byte[] bytes) {
                if (redefining != null && wanted.contains(redefining)) {
                    captured.put(redefining, bytes.clone());
                }
                return null;
            }
        };
        instrumentation.addTransformer(capture, true);
        try {
            instrumentation.retransformClasses(classes.toArray(Class<?>[]::new));
        } catch (final Exception e) {
            throw new IllegalStateException("Could not read the loaded classes: " + e.getMessage(), e);
        } finally {
            instrumentation.removeTransformer(capture);
        }
        return captured;
    }

    private static void commit(final Prepared prepared, final ModuleLayer layer, final Instrumentation instrumentation,
            final List<String> warnings) {
        final Set<Module> targetModules = new LinkedHashSet<>();
        for (final MixinFlattener target : prepared.targets) {
            targetModules.add(target.type.getModule());
        }
        readModules(instrumentation, targetModules, layer);

        final List<MethodHandles.Lookup> companions = new ArrayList<>();
        for (final MixinFlattener target : prepared.targets) {
            final LiveMixinBootstraps.Store store = target.hasInstanceFields ? LiveMixinBootstraps.newStore(target.key) : null;
            final MethodHandles.Lookup lookup;
            try {
                lookup = LiveMixinBootstraps.trusted().in(target.type).defineHiddenClass(target.companion, false,
                        MethodHandles.Lookup.ClassOption.NESTMATE);
                final Class<?> companion = lookup.lookupClass();
                if (store != null) {
                    store.factory = lookup.findConstructor(companion, MethodType.methodType(void.class))
                            .asType(MethodType.methodType(Object.class));
                    if (target.hasFieldInitializer) {
                        store.initializer = lookup.findStatic(companion, MixinFlattener.INIT_FIELDS, MethodType.methodType(void.class, target.type))
                                .asType(MethodType.methodType(void.class, Object.class));
                    }
                }
            } catch (final ReflectiveOperationException | LinkageError e) {
                LiveForgeMods.LOGGER.error("The mixin companion of {} is invalid", target.javaName(), e);
                throw new LiveLoadException("Mixins into " + target.javaName() + " could not be set up: " + LiveModLoad.rootMessage(e));
            }
            LiveMixinBootstraps.register(new LiveMixinBootstraps.Companion(target.key, target.type, lookup, target.addedInterfaces,
                    target.movedMethods));
            companions.add(lookup);
            for (final String[] handler : target.joinHandlers) {
                try {
                    prepared.joinHooks.add(new JoinHook(target.original.name, lookup.findStatic(lookup.lookupClass(), handler[0],
                            MethodType.fromMethodDescriptorString(handler[1], target.type.getClassLoader()))));
                } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LiveForgeMods.LOGGER.warn("Could not find the mixin handler {} of {}", handler[0], target.javaName(), e);
                }
            }
        }

        final List<ClassDefinition> definitions = new ArrayList<>();
        for (final MixinFlattener target : prepared.targets) {
            definitions.add(new ClassDefinition(target.type, LiveFinalOverrides.withPrologues(target.original.name, target.redefined)));
        }
        try {
            instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
        } catch (final Exception | LinkageError e) {
            LiveForgeMods.LOGGER.error("Redefining the classes mixins target failed", e);
            dumpOnFailure(prepared);
            throw new LiveLoadException("Java refused the changed game classes: " + LiveModLoad.rootMessage(e));
        }
        try {
            for (final MethodHandles.Lookup companion : companions) {
                companion.ensureInitialized(companion.lookupClass());
            }
        } catch (final Throwable t) {
            LiveForgeMods.LOGGER.error("A mixin's static initializer failed", t);
            restore(prepared, instrumentation);
            throw new LiveLoadException("A mixin's static initializer failed: " + LiveModLoad.rootMessage(t));
        }
        for (final MixinFlattener target : prepared.targets) {
            if (!target.addedStatic.isEmpty() || !target.addedInstance.isEmpty()) {
                LIVE_FIELDS.add(target.original.name);
            }
        }
        LiveForgeMods.LOGGER.info("Applied live mixins to {} loaded classes", prepared.targets.size());
        warnings.add("Applied its mixins to " + prepared.targets.size() + " already loaded game classes");
    }

    private static void restore(final Prepared prepared, final Instrumentation instrumentation) {
        final List<ClassDefinition> definitions = new ArrayList<>();
        for (final Map.Entry<Class<?>, byte[]> entry : prepared.originals.entrySet()) {
            definitions.add(new ClassDefinition(entry.getKey(), entry.getValue()));
        }
        try {
            instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
        } catch (final Exception | LinkageError e) {
            LiveForgeMods.LOGGER.error("Could not undo the mixin changes", e);
        }
    }

    private static void dumpOnFailure(final Prepared prepared) {
        try {
            final Path dir = net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve("afterburner").resolve("cache").resolve("mixin-dump");
            Files.createDirectories(dir);
            for (final MixinFlattener target : prepared.targets) {
                Files.write(dir.resolve(target.original.name.replace('/', '.') + ".class"), target.redefined);
                Files.write(dir.resolve(target.companionName.replace('/', '.') + ".class"), target.companion);
            }
            LiveForgeMods.LOGGER.error("Wrote the refused classes to {}", dir);
        } catch (final IOException | RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not write the refused classes", e);
        }
    }

    private static void readModules(final Instrumentation instrumentation, final Set<Module> targets, final ModuleLayer layer) {
        final Set<Module> needed = new LinkedHashSet<>(GameLayer.modules(layer));
        needed.add(LiveMixins.class.getModule());
        for (final Module module : targets) {
            if (!module.isNamed()) {
                continue;
            }
            final Set<Module> missing = new HashSet<>();
            for (final Module other : needed) {
                if (!module.canRead(other)) {
                    missing.add(other);
                }
            }
            if (!missing.isEmpty()) {
                instrumentation.redefineModule(module, missing, Map.of(), Map.of(), Set.of(), Map.of());
            }
        }
        for (final Module module : GameLayer.modules(layer)) {
            exportAll(instrumentation, module, targets);
        }
    }

    private static void readGameModules(final Instrumentation instrumentation, final ModuleLayer layer) {
        final Module ours = LiveMixins.class.getModule();
        final Set<Module> game = new LinkedHashSet<>(FMLLoader.getGameLayer().modules());
        game.addAll(GameLayer.modules(layer));
        for (final Module module : game) {
            if (module.isNamed() && !module.canRead(ours)) {
                instrumentation.redefineModule(module, Set.of(ours), Map.of(), Map.of(), Set.of(), Map.of());
            }
        }
        exportAll(instrumentation, ours, game);
    }

    private static void exportAll(final Instrumentation instrumentation, final Module module, final Set<Module> to) {
        if (!module.isNamed() || module.getDescriptor() == null || module.getDescriptor().isAutomatic() || module.getDescriptor().isOpen()) {
            return;
        }
        final Map<String, Set<Module>> exports = new HashMap<>();
        for (final String pkg : module.getPackages()) {
            exports.put(pkg, to);
        }
        instrumentation.redefineModule(module, Set.of(), exports, Map.of(), Set.of(), Map.of());
    }

    private static BytecodeRewriter.AccessPolicy policy(final String caller, final boolean companion, final Map<String, ClassNode> originals) {
        return (method, opcode, owner, name, desc) -> !accessible(caller, companion, method, opcode, owner, name, desc, originals);
    }

    private static boolean accessible(final String caller, final boolean companion, final MethodNode method, final int opcode,
            final String owner, final String name, final String desc, final Map<String, ClassNode> originals) {
        if (owner.startsWith("[") || owner.startsWith("java/") || owner.startsWith("javax/") || owner.startsWith("jdk/")
                || owner.startsWith("sun/")) {
            return true;
        }
        if (owner.contains(MixinFlattener.COMPANION_MARKER)) {
            return true;
        }
        final boolean field = opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTFIELD || opcode == Opcodes.GETSTATIC
                || opcode == Opcodes.PUTSTATIC;
        final boolean write = opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC;
        final ClassInfo info = ClassInfo.forName(owner);
        if (info == null) {
            return true;
        }
        int access;
        String declaring;
        if (field) {
            final ClassInfo.Field member = info.findFieldInHierarchy(name, desc, ClassInfo.SearchType.ALL_CLASSES, ClassInfo.Traversal.NONE,
                    ClassInfo.INCLUDE_ALL);
            if (member == null) {
                return true;
            }
            access = member.getAccess();
            declaring = member.getOwner().getName();
        } else {
            final ClassInfo.Method member = info.findMethodInHierarchy(name, desc, ClassInfo.SearchType.ALL_CLASSES,
                    ClassInfo.Traversal.NONE, ClassInfo.INCLUDE_ALL);
            if (member == null) {
                return true;
            }
            access = member.getAccess();
            declaring = member.getOwner().getName();
        }
        final ClassNode node = originals.get(declaring);
        if (node != null) {
            final Integer real = field ? fieldAccess(node, name, desc) : methodAccess(node, name, desc);
            if (real != null) {
                access = real;
            }
        }
        if ((info.getAccess() & Opcodes.ACC_PUBLIC) == 0 && !samePackage(owner, caller)) {
            return false;
        }
        if (write && (access & Opcodes.ACC_FINAL) != 0) {
            final boolean initializer = !companion && declaring.equals(caller)
                    && (opcode == Opcodes.PUTFIELD ? method.name.equals("<init>") : method.name.equals("<clinit>"));
            if (!initializer) {
                return false;
            }
        }
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return true;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return topLevel(declaring).equals(topLevel(caller));
        }
        if (samePackage(declaring, caller)) {
            return true;
        }
        if ((access & Opcodes.ACC_PROTECTED) != 0 && !companion) {
            final ClassInfo callerInfo = ClassInfo.forName(caller);
            if (callerInfo == null || !callerInfo.hasSuperClass(declaring)) {
                return false;
            }
            final boolean instance = opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTFIELD || opcode == Opcodes.INVOKEVIRTUAL
                    || opcode == Opcodes.INVOKEINTERFACE;
            if (!instance || owner.equals(caller)) {
                return true;
            }
            final ClassInfo ownerInfo = ClassInfo.forName(owner);
            return ownerInfo != null && ownerInfo.hasSuperClass(caller);
        }
        return false;
    }

    private static @Nullable Integer fieldAccess(final ClassNode node, final String name, final String desc) {
        for (final FieldNode field : node.fields) {
            if (field.name.equals(name) && field.desc.equals(desc)) {
                return field.access;
            }
        }
        return null;
    }

    private static @Nullable Integer methodAccess(final ClassNode node, final String name, final String desc) {
        for (final MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method.access;
            }
        }
        return null;
    }

    private static boolean samePackage(final String a, final String b) {
        final int ia = a.lastIndexOf('/');
        final int ib = b.lastIndexOf('/');
        return ia == ib && (ia < 0 || a.regionMatches(0, b, 0, ia));
    }

    private static String topLevel(final String name) {
        final int dollar = name.indexOf('$', name.lastIndexOf('/') + 1);
        return dollar < 0 ? name : name.substring(0, dollar);
    }

    private static Set<String> accessTransformerOwners(final LiveModFile file, final List<String> warnings, final List<String[]> finals) {
        final Set<String> owners = new HashSet<>();
        for (final ModFile mod : file.mods) {
            for (final Path at : mod.getAccessTransformers()) {
                try {
                    for (final String line : Files.readAllLines(at, StandardCharsets.UTF_8)) {
                        final String trimmed = line.strip();
                        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                            continue;
                        }
                        final String[] parts = trimmed.split("\\s+");
                        if (parts.length >= 2) {
                            owners.add(parts[1].replace('.', '/'));
                        }
                        if (parts.length >= 3 && parts[0].endsWith("-f") && parts[2].contains("(")) {
                            finals.add(new String[] {parts[1].replace('.', '/'), parts[2]});
                        }
                    }
                } catch (final IOException e) {
                    warnings.add("Could not read access transformer " + at + ": " + e.getMessage());
                }
            }
        }
        return owners;
    }

    record Needles(List<String> names, List<String[]> pairs) {
        static final Needles NONE = new Needles(List.of(), List.of());

        boolean isEmpty() {
            return names.isEmpty() && pairs.isEmpty();
        }

        boolean mentionedBy(final String text) {
            for (final String name : names) {
                if (text.contains(name)) {
                    return true;
                }
            }
            for (final String[] pair : pairs) {
                if (text.contains(pair[1]) && text.contains(pair[0])) {
                    return true;
                }
            }
            return false;
        }
    }

    private static void updateNeedles() {
        final Set<String> names = new LinkedHashSet<>(ADDED_INTERFACES);
        final Map<String, String[]> pairs = new LinkedHashMap<>();
        for (final BytecodeRewriter.Moved moved : MOVED.values()) {
            for (final String member : moved.methods().keySet()) {
                final String name = member.substring(0, member.indexOf('('));
                pairs.putIfAbsent(moved.target() + " " + name, new String[] {moved.target(), name});
            }
            for (final String member : moved.fields().keySet()) {
                final String name = member.substring(0, member.indexOf(':'));
                pairs.putIfAbsent(moved.target() + " " + name, new String[] {moved.target(), name});
            }
        }
        for (final Map.Entry<String, Map<String, String>> entry : INTERFACE_FIELDS.entrySet()) {
            for (final String member : entry.getValue().keySet()) {
                names.add(member.substring(0, member.indexOf(':')));
            }
        }
        final Set<String> mod = new LinkedHashSet<>(names);
        mod.addAll(LiveFinalOverrides.names());
        names.addAll(LiveFinalOverrides.unloadedOwners());
        mod.addAll(MOVED.keySet());
        if (!MOVED_FIELD_NAMES.isEmpty()) {
            mod.add("java/lang/reflect/Field");
            mod.addAll(List.of("findGetter", "findSetter", "findStaticGetter", "findStaticSetter"));
        }
        mod.addAll(INTERFACE_FIELDS.keySet());
        mod.addAll(AT_OWNERS);
        mod.addAll(LiveRelocation.oldNames());
        names.addAll(LiveRelocation.oldNames());
        gameNeedles = new Needles(List.copyOf(names), List.copyOf(pairs.values()));
        modNeedles = new Needles(List.copyOf(mod), List.<String[]>of(new String[] {BytecodeRewriter.SYNCHED_DATA, "defineId"}));
    }

    private static final class LaterClasses implements ClassFileTransformer {
        private final ClassLoader game = GameLayer.gameClassLoader();

        @Override
        public byte @Nullable [] transform(final Module module, final ClassLoader loader, final String className, final Class<?> redefining,
                final ProtectionDomain domain, final byte[] bytes) {
            if (redefining != null || loader != game || className == null || className.startsWith("com/afterburner/loader/")) {
                return null;
            }
            try {
                return rewriteLater(module, className, bytes);
            } catch (final Throwable t) {
                LiveForgeMods.LOGGER.error("Could not adjust {} to the live-loaded mixins", className, t);
                return null;
            }
        }
    }

    static byte @Nullable [] rewriteLater(final @Nullable Module module, final String className, final byte[] bytes) {
        final boolean moved = LiveRelocation.isMoved(className);
        final boolean live = module != null && (LIVE_MODULES.contains(module) || moved);
        final Needles needles = live ? modNeedles : gameNeedles;
        final boolean widened = moved || (live && LiveRelocation.widens(className));
        final boolean watched = CLIENT && module != null && (live || NETWORK_MODULES.contains(module));
        if (!widened && !watched && needles.isEmpty() && module != null) {
            return null;
        }
        final String text = new String(bytes, StandardCharsets.ISO_8859_1);
        final boolean network = watched && LiveNetwork.mentionedBy(text);
        if (!widened && !network && module != null && !needles.mentionedBy(text)) {
            return null;
        }
        final boolean renames = !LiveRelocation.oldNames().contains(className)
                && LiveRelocation.oldNames().stream().anyMatch(text::contains);
        final ClassNode node = LiveRelocation.read(bytes, renames);
        final boolean relocated = LiveRelocation.adjust(node) | renames;
        final boolean finals = live ? LiveFinalOverrides.rewriteModClass(node) : LiveFinalOverrides.stripFinal(node);
        final BytecodeRewriter.AccessPolicy access = live && !AT_OWNERS.isEmpty() ? laterPolicy(node) : BytecodeRewriter.AccessPolicy.NONE;
        final BytecodeRewriter rewriter = new BytecodeRewriter(BytecodeRewriter.Mode.OTHER, className, null, MOVED::get,
                ADDED_INTERFACES::contains, access, null);
        if (live && !AT_OWNERS.isEmpty()) {
            rewriter.hiding(name -> hiddenFrom(className, name));
        }
        if (live && !MOVED_FIELD_NAMES.isEmpty()) {
            rewriter.reflection();
        }
        for (final MethodNode method : node.methods) {
            rewriter.rewrite(method);
        }
        final boolean waits = network && LiveNetwork.rewrite(node);
        if (waits) {
            LiveForgeMods.LOGGER.debug("{}: its calls that wait on the network run beside a held game thread", className);
        }
        if (!rewriter.changed && !finals && !relocated && !waits) {
            return null;
        }
        final ClassWriter writer;
        if (rewriter.needsFrames) {
            for (final MethodNode method : node.methods) {
                if (method.instructions != null) {
                    for (final AbstractInsnNode insn : method.instructions.toArray()) {
                        if (insn instanceof FrameNode) {
                            method.instructions.remove(insn);
                        }
                    }
                }
            }
            writer = MixinFlattener.frameWriter();
        } else {
            writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        }
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hiddenFrom(final String caller, final String name) {
        if (!AT_OWNERS.contains(name) || samePackage(name, caller)) {
            return false;
        }
        final ClassInfo info;
        try {
            info = ClassInfo.forName(name);
        } catch (final RuntimeException e) {
            return false;
        }
        return info != null && (info.getAccess() & Opcodes.ACC_PUBLIC) == 0;
    }

    private static BytecodeRewriter.AccessPolicy laterPolicy(final ClassNode node) {
        final String caller = node.name;
        final Map<String, ClassNode> none = Map.of();
        return (method, opcode, owner, name, desc) -> {
            String target = owner;
            if (owner.equals(caller) && node.superName != null && !declares(node, opcode, name, desc)) {
                target = node.superName;
            } else if (LiveRelocation.isMoved(owner)) {
                target = LiveRelocation.superName(owner);
            }
            return (AT_OWNERS.contains(target) || MOVED.containsKey(target) || extendsAtOwner(target))
                    && !accessible(caller, false, method, opcode, target, name, desc, none);
        };
    }

    private static boolean declares(final ClassNode node, final int opcode, final String name, final String desc) {
        if (opcode == Opcodes.GETFIELD || opcode == Opcodes.PUTFIELD || opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC) {
            return node.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(desc));
        }
        return node.methods.stream().anyMatch(method -> method.name.equals(name) && method.desc.equals(desc));
    }

    private static boolean extendsAtOwner(final String owner) {
        if (owner.startsWith("[") || owner.startsWith("java/")) {
            return false;
        }
        final ClassInfo info = ClassInfo.forName(owner);
        for (ClassInfo type = info == null ? null : info.getSuperClass(); type != null; type = type.getSuperClass()) {
            if (AT_OWNERS.contains(type.getName())) {
                return true;
            }
        }
        return false;
    }

    private static byte[] warmupClass() {
        final ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "afterburner/Warmup";
        node.superName = "java/lang/Object";
        final MethodNode method = new MethodNode(Opcodes.ACC_STATIC, "run", "(Ljava/lang/Object;)Z", null, null);
        method.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.INSTANCEOF, "java/lang/Runnable"));
        method.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.IRETURN));
        node.methods.add(method);
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static Object processor(final MixinEnvironment environment) {
        final Object transformer = environment.getActiveTransformer();
        if (transformer == null || !Reflection.TRANSFORMER_CLASS.isInstance(transformer)) {
            throw new IllegalStateException("Mixin is not running");
        }
        return Access.get(transformer, Reflection.TRANSFORMER_CLASS, "processor");
    }

    private static void patchTracker() {
        if (trackerPatched) {
            return;
        }
        final Object tracker = MixinService.getService().getClassTracker();
        if (tracker != null) {
            try {
                final Field field = Access.field(tracker.getClass(), "loadedClasses");
                @SuppressWarnings("unchecked")
                final Set<String> old = (Set<String>) Access.get(field, tracker);
                final Set<String> patched = new HashSet<>() {
                    @Override
                    public boolean contains(final Object o) {
                        return !PRETEND_UNLOADED.get() && super.contains(o);
                    }
                };
                synchronized (old) {
                    patched.addAll(old);
                    Access.set(field, tracker, patched);
                }
                synchronized (old) {
                    synchronized (patched) {
                        patched.addAll(old);
                    }
                }
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("Could not adjust Mixin's class tracker; mixins into loaded classes may be refused", e);
            }
        }
        trackerPatched = true;
    }

    private static void restoreMethodOrder(final String name, final ClassNode... nodes) {
        final ClassNode file;
        try {
            file = MixinService.getService().getBytecodeProvider().getClassNode(name.replace('.', '/'), true);
        } catch (final Exception e) {
            LiveForgeMods.LOGGER.debug("Could not read the class file of {} for its method order", name, e);
            return;
        }
        final Map<String, Integer> order = new HashMap<>();
        for (int i = 0; i < file.methods.size(); i++) {
            final MethodNode method = file.methods.get(i);
            order.putIfAbsent(method.name + method.desc, i);
        }
        for (final ClassNode node : nodes) {
            node.methods.sort(java.util.Comparator.comparingInt(method -> order.getOrDefault(method.name + method.desc, Integer.MAX_VALUE)));
        }
    }

    private static ClassNode read(final byte[] bytes) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.EXPAND_FRAMES);
        return node;
    }

    private static final class JarResources extends ClassLoader {
        private final List<SecureJar> jars;

        JarResources(final ClassLoader parent, final List<SecureJar> jars) {
            super(parent);
            this.jars = jars;
        }

        @Override
        public @Nullable InputStream getResourceAsStream(final String name) {
            for (final SecureJar jar : jars) {
                try {
                    final Path path = jar.getPath(name);
                    if (Files.isRegularFile(path)) {
                        return Files.newInputStream(path);
                    }
                } catch (final IOException | RuntimeException ignored) {
                }
            }
            return super.getResourceAsStream(name);
        }
    }

    private static final class Reflection {
        static final Class<?> TRANSFORMER_CLASS = type("MixinTransformer");
        static final Class<?> PROCESSOR = type("MixinProcessor");
        static final Class<?> CONFIG = type("MixinConfig");
        static final Method SELECT = Access.method(PROCESSOR, "select", MixinEnvironment.class);
        static final Method IS_REQUIRED = Access.method(CONFIG, "isRequired");
        static final Method GET_TARGETS = Access.method(CONFIG, "getTargets");
        static final Method GET_MIXINS_FOR = Access.method(CONFIG, "getMixinsFor", String.class);
        static final Method HAS_MIXINS_FOR = Access.method(CONFIG, "hasMixinsFor", String.class);
        static final Class<?> CONTEXT_CLASS = type("TargetClassContext");
        static final Constructor<?> CONTEXT = Access.constructor(CONTEXT_CLASS, MixinEnvironment.class, type("ext.Extensions"), String.class,
                String.class, ClassNode.class, SortedSet.class);
        static final Method APPLY = Access.method(CONTEXT_CLASS, "applyMixins");
        static final Method SUPPRESSED = Access.method(CONTEXT_CLASS, "getSuppressedExceptions");

        private static Class<?> type(final String name) {
            try {
                return Class.forName(TRANSFORMER + name, false, MixinEnvironment.class.getClassLoader());
            } catch (final ClassNotFoundException e) {
                throw new IllegalStateException("This Mixin version is not supported (no " + name + ")", e);
            }
        }
    }
}
