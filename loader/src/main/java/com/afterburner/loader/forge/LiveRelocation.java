package com.afterburner.loader.forge;

import cpw.mods.jarhandling.SecureJar;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

final class LiveRelocation {
    private static final Map<String, String> RENAMED = new ConcurrentHashMap<>();
    private static final Set<String> MOVED = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> SUPERS = new ConcurrentHashMap<>();
    private static final Set<String> WIDENED_PACKAGES = ConcurrentHashMap.newKeySet();
    private static final Set<String> WIDENED_MEMBERS = ConcurrentHashMap.newKeySet();
    private static volatile Remapper remapper = new SimpleRemapper(Map.of());

    private LiveRelocation() {}

    record Pending(String oldName, String newName, String host, byte[] bytes) {}

    static List<Pending> plan(final List<SecureJar> jars, final BiPredicate<String, String> hidden, final List<String> warnings) {
        final Map<String, byte[]> classes = new LinkedHashMap<>();
        final Map<String, String> hosts = new LinkedHashMap<>();
        for (final SecureJar jar : jars) {
            final Path root = jar.getRootPath();
            try (Stream<Path> paths = Files.walk(root)) {
                for (final Path path : (Iterable<Path>) paths::iterator) {
                    final String relative = root.relativize(path).toString().replace('\\', '/');
                    if (!relative.endsWith(".class") || relative.startsWith("META-INF/")) {
                        continue;
                    }
                    final byte[] bytes = Files.readAllBytes(path);
                    final ClassReader reader = new ClassReader(bytes);
                    final String name = reader.getClassName();
                    classes.putIfAbsent(name, bytes);
                    final String host = hostFor(name, reader.getSuperName(), reader.getInterfaces(), hidden, warnings);
                    if (host != null) {
                        hosts.put(name, host);
                    }
                }
            } catch (final IOException | RuntimeException e) {
                LiveForgeMods.LOGGER.debug("Could not read the classes of {}", root, e);
            }
        }
        if (hosts.isEmpty()) {
            return List.of();
        }
        final Map<String, String> renamed = new LinkedHashMap<>();
        for (final Map.Entry<String, String> entry : hosts.entrySet()) {
            final String host = entry.getValue();
            renamed.put(entry.getKey(), host.substring(0, host.lastIndexOf('/') + 1) + entry.getKey().replace('/', '$'));
        }
        final Map<String, String> all = new HashMap<>(RENAMED);
        all.putAll(renamed);
        final Remapper next = new SimpleRemapper(all);
        final Map<String, ClassNode> nodes = new HashMap<>();
        for (final String moved : renamed.keySet()) {
            final ClassNode node = node(classes, nodes, moved);
            final String hostName = node.nestHostClass != null ? node.nestHostClass : moved;
            final ClassNode nestHost = node(classes, nodes, hostName);
            if (nestHost == null) {
                continue;
            }
            final List<String> nest = new ArrayList<>();
            nest.add(hostName);
            if (nestHost.nestMembers != null) {
                nest.addAll(nestHost.nestMembers);
            }
            final boolean dissolved = renamed.containsKey(hostName);
            for (final String user : nest) {
                final ClassNode userNode = node(classes, nodes, user);
                if (userNode == null) {
                    continue;
                }
                for (final String[] use : uses(userNode)) {
                    final String owner = use[0];
                    if (owner.equals(user) || !nest.contains(owner) || !(dissolved || renamed.containsKey(user) || renamed.containsKey(owner))) {
                        continue;
                    }
                    final ClassNode ownerNode = node(classes, nodes, owner);
                    if (ownerNode != null && isPrivate(ownerNode, use[1], use[2])) {
                        WIDENED_MEMBERS.add(next.mapType(owner) + " " + use[1] + " " + (use[2].startsWith("(") ? next.mapMethodDesc(use[2])
                                : next.mapDesc(use[2])));
                    }
                }
            }
        }
        final List<Pending> pending = new ArrayList<>();
        for (final Map.Entry<String, String> entry : renamed.entrySet()) {
            WIDENED_PACKAGES.add(packageOf(entry.getKey()));
            final String superName = new ClassReader(classes.get(entry.getKey())).getSuperName();
            SUPERS.put(entry.getValue(), superName == null ? "java/lang/Object" : next.mapType(superName));
            pending.add(new Pending(entry.getKey(), entry.getValue(), hosts.get(entry.getKey()), classes.get(entry.getKey())));
        }
        RENAMED.putAll(renamed);
        MOVED.addAll(renamed.values());
        remapper = next;
        pending.sort((a, b) -> Integer.compare(depth(a.oldName(), classes, renamed), depth(b.oldName(), classes, renamed)));
        return pending;
    }

    static void define(final List<Pending> pending, final List<String> warnings) {
        for (final Pending moved : pending) {
            try {
                final Class<?> host = Class.forName(moved.host().replace('/', '.'), false, GameLayer.gameClassLoader());
                final ClassNode node = new ClassNode();
                new ClassReader(moved.bytes()).accept(new ClassRemapper(node, remapper), 0);
                adjust(node);
                final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                node.accept(writer);
                final MethodHandles.Lookup lookup = LiveMixinBootstraps.trusted().in(host);
                lookup.defineClass(writer.toByteArray());
                LiveForgeMods.LOGGER.info("Defined {} as {}: it builds on {}, which its access transformer opens but which was loaded before",
                        moved.oldName(), moved.newName(), moved.host());
            } catch (final Throwable t) {
                LiveForgeMods.LOGGER.warn("Could not define {} next to {}", moved.oldName(), moved.host(), t);
                warnings.add("Could not move " + moved.oldName().replace('/', '.') + " next to " + moved.host().replace('/', '.') + ", which "
                        + "it builds on: " + LiveModLoad.rootMessage(t));
            }
        }
    }

    static boolean isMoved(final String name) {
        return MOVED.contains(name);
    }

    static String superName(final String movedName) {
        return SUPERS.getOrDefault(movedName, "java/lang/Object");
    }

    static Set<String> oldNames() {
        return RENAMED.keySet();
    }

    static boolean widens(final String className) {
        return !WIDENED_PACKAGES.isEmpty() && WIDENED_PACKAGES.contains(packageOf(className));
    }

    static ClassNode read(final byte[] bytes, final boolean mentionsMoved) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(mentionsMoved ? new ClassRemapper(node, remapper) : node, 0);
        return node;
    }

    static boolean adjust(final ClassNode node) {
        if (RENAMED.isEmpty()) {
            return false;
        }
        boolean changed = false;
        final boolean moved = MOVED.contains(node.name);
        if (moved) {
            changed |= node.nestHostClass != null || node.nestMembers != null || node.outerClass != null;
            node.nestHostClass = null;
            node.nestMembers = null;
            node.outerClass = null;
            node.outerMethod = null;
            node.outerMethodDesc = null;
        } else {
            if (node.nestHostClass != null && MOVED.contains(node.nestHostClass)) {
                node.nestHostClass = null;
                changed = true;
            }
            if (node.nestMembers != null && node.nestMembers.removeIf(MOVED::contains)) {
                changed = true;
            }
            if (node.outerClass != null && MOVED.contains(node.outerClass)) {
                node.outerClass = null;
                node.outerMethod = null;
                node.outerMethodDesc = null;
                changed = true;
            }
        }
        if (node.innerClasses != null && node.innerClasses.removeIf(inner -> MOVED.contains(inner.name)
                || (inner.outerName != null && MOVED.contains(inner.outerName)))) {
            changed = true;
        }
        final boolean widenAll = moved || WIDENED_PACKAGES.contains(packageOf(node.name));
        if (widenAll && (node.access & Opcodes.ACC_PUBLIC) == 0) {
            node.access = (node.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PUBLIC;
            changed = true;
        }
        for (final FieldNode field : node.fields) {
            final int access = widened(field.access, widenAll, node.name + " " + field.name + " " + field.desc);
            changed |= access != field.access;
            field.access = access;
        }
        for (final MethodNode method : node.methods) {
            if (method.name.equals("<clinit>")) {
                continue;
            }
            final int access = widened(method.access, widenAll, node.name + " " + method.name + " " + method.desc);
            changed |= access != method.access;
            method.access = access;
        }
        return changed;
    }

    private static int widened(final int access, final boolean widenAll, final String key) {
        if ((access & Opcodes.ACC_PUBLIC) != 0) {
            return access;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return WIDENED_MEMBERS.contains(key) ? (access & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC : access;
        }
        return widenAll ? (access & ~Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC : access;
    }

    private static @Nullable String hostFor(final String name, final @Nullable String superName, final String[] interfaces,
            final BiPredicate<String, String> hidden, final List<String> warnings) {
        String host = superName != null && hidden.test(name, superName) ? superName : null;
        for (final String type : interfaces) {
            if (!hidden.test(name, type)) {
                continue;
            }
            if (host == null) {
                host = type;
            } else if (!packageOf(host).equals(packageOf(type))) {
                warnings.add(name.replace('/', '.') + " builds on " + host.replace('/', '.') + " and " + type.replace('/', '.')
                        + ", which its access transformer opens but which were loaded before it; as they are in different packages, "
                        + "it can't use both until the next start");
                return null;
            }
        }
        return host;
    }

    private static @Nullable ClassNode node(final Map<String, byte[]> classes, final Map<String, ClassNode> nodes, final String name) {
        final byte[] bytes = classes.get(name);
        if (bytes == null) {
            return null;
        }
        return nodes.computeIfAbsent(name, n -> {
            final ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
            return node;
        });
    }

    private static List<String[]> uses(final ClassNode node) {
        final List<String[]> uses = new ArrayList<>();
        for (final MethodNode method : node.methods) {
            if (method.instructions == null) {
                continue;
            }
            for (final AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode field) {
                    uses.add(new String[] {field.owner, field.name, field.desc});
                } else if (insn instanceof MethodInsnNode call) {
                    uses.add(new String[] {call.owner, call.name, call.desc});
                } else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Handle handle) {
                    uses.add(new String[] {handle.getOwner(), handle.getName(), handle.getDesc()});
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (final Object arg : indy.bsmArgs) {
                        if (arg instanceof Handle handle) {
                            uses.add(new String[] {handle.getOwner(), handle.getName(), handle.getDesc()});
                        }
                    }
                }
            }
        }
        return uses;
    }

    private static boolean isPrivate(final ClassNode node, final String name, final String desc) {
        if (desc.startsWith("(")) {
            return node.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_PRIVATE) != 0);
        }
        return node.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(desc) && (f.access & Opcodes.ACC_PRIVATE) != 0);
    }

    private static int depth(final String name, final Map<String, byte[]> classes, final Map<String, String> renamed) {
        int depth = 0;
        final Set<String> seen = new HashSet<>();
        for (String current = name; current != null && renamed.containsKey(current) && seen.add(current); depth++) {
            final byte[] bytes = classes.get(current);
            current = bytes == null ? null : new ClassReader(bytes).getSuperName();
        }
        return depth;
    }

    private static String packageOf(final String name) {
        final int slash = name.lastIndexOf('/');
        return slash < 0 ? "" : name.substring(0, slash);
    }
}
