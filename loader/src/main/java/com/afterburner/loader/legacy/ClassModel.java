package com.afterburner.loader.legacy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

public final class ClassModel {
    public record Info(String name, String superName, List<String> interfaces, int access, Map<String, Integer> methods,
            Map<String, Integer> fields, boolean game) {
        public boolean isInterface() {
            return (access & Opcodes.ACC_INTERFACE) != 0;
        }
    }

    public record Lookup(Info owner, boolean unknown) {
        public boolean found() {
            return owner != null;
        }

        public boolean missing() {
            return owner == null && !unknown;
        }
    }

    private static final Info ABSENT = new Info("", null, List.of(), 0, Map.of(), Map.of(), false);

    private final Function<String, byte[]> gameSource;
    private final Map<String, Info> game = new ConcurrentHashMap<>();
    private final Map<String, Info> legacy = new ConcurrentHashMap<>();

    public ClassModel(final Function<String, byte[]> gameSource) {
        this.gameSource = gameSource;
    }

    public void addLegacy(final byte[] bytes, final Rules rules) {
        final Info info = read(bytes, rules, false);
        if (info != null && !isGame(info.name())) {
            legacy.put(info.name(), info);
        }
    }

    public boolean isLegacy(final String name) {
        return legacy.containsKey(name);
    }

    public boolean isGame(final String name) {
        return gameInfo(name) != null;
    }

    public Info info(final String name) {
        if (name == null) {
            return null;
        }
        final Info own = legacy.get(name);
        return own != null ? own : gameInfo(name);
    }

    private Info gameInfo(final String name) {
        if (name == null || name.isEmpty() || name.charAt(0) == '[') {
            return null;
        }
        final Info cached = game.get(name);
        if (cached != null) {
            return cached == ABSENT ? null : cached;
        }
        Info info = null;
        try {
            final byte[] bytes = gameSource.apply(name);
            if (bytes != null) {
                info = read(bytes, null, true);
            }
        } catch (final RuntimeException ignored) {
        }
        game.put(name, info == null ? ABSENT : info);
        return info;
    }

    private final Map<String, Optional<Set<String>>> bodies = new ConcurrentHashMap<>();

    public Set<String> bodyReferences(final String owner, final String name, final String desc) {
        return bodies.computeIfAbsent(owner + "." + name + desc, key -> Optional.ofNullable(readBody(owner, name, desc))).orElse(null);
    }

    private Set<String> readBody(final String owner, final String name, final String desc) {
        final byte[] bytes;
        try {
            bytes = gameSource.apply(owner);
        } catch (final RuntimeException e) {
            return null;
        }
        if (bytes == null) {
            return null;
        }
        final Set<String> out = new HashSet<>();
        final boolean[] seen = new boolean[1];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int acc, final String n, final String d, final String signature, final String[] exceptions) {
                if (!n.equals(name) || !d.equals(desc) || (acc & Opcodes.ACC_ABSTRACT) != 0) {
                    return null;
                }
                seen[0] = true;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(final int opcode, final String o, final String mn, final String md, final boolean itf) {
                        add("M " + o + " " + mn + " " + md);
                    }

                    @Override
                    public void visitFieldInsn(final int opcode, final String o, final String fn, final String fd) {
                        add("F " + o + " " + fn + " " + fd);
                    }

                    private void add(final String reference) {
                        if (!out.add(reference)) {
                            out.add("2 " + reference);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return seen[0] ? out : null;
    }

    public Lookup method(final String owner, final String name, final String desc) {
        return member(owner, name + " " + desc, true);
    }

    public Lookup field(final String owner, final String name, final String desc) {
        return member(owner, name + " " + desc, false);
    }

    private Lookup member(final String owner, final String key, final boolean method) {
        if (method && key.startsWith("<init> ")) {
            final Info info = info(owner);
            if (info == null) {
                return new Lookup(null, true);
            }
            return info.methods().containsKey(key) ? new Lookup(info, false) : new Lookup(null, false);
        }
        boolean unknown = false;
        final Set<String> seen = new HashSet<>();
        final List<String> interfaces = new ArrayList<>();
        String current = owner;
        while (current != null) {
            if (!seen.add(current)) {
                break;
            }
            final Info info = info(current);
            if (info == null) {
                unknown = true;
                break;
            }
            if ((method ? info.methods() : info.fields()).containsKey(key)) {
                return new Lookup(info, false);
            }
            interfaces.addAll(info.interfaces());
            current = info.superName();
        }
        final Deque<String> queue = new ArrayDeque<>(interfaces);
        while (!queue.isEmpty()) {
            final String itf = queue.poll();
            if (!seen.add(itf)) {
                continue;
            }
            final Info info = info(itf);
            if (info == null) {
                unknown = true;
                continue;
            }
            if ((method ? info.methods() : info.fields()).containsKey(key)) {
                return new Lookup(info, false);
            }
            queue.addAll(info.interfaces());
        }
        return new Lookup(null, unknown);
    }

    public List<String> supertypes(final String name) {
        final List<String> out = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        final List<String> interfaces = new ArrayList<>();
        String current = name;
        while (current != null && seen.add(current)) {
            out.add(current);
            final Info info = info(current);
            if (info == null) {
                break;
            }
            interfaces.addAll(info.interfaces());
            current = info.superName();
        }
        final Deque<String> queue = new ArrayDeque<>(interfaces);
        while (!queue.isEmpty()) {
            final String itf = queue.poll();
            if (!seen.add(itf)) {
                continue;
            }
            out.add(itf);
            final Info info = info(itf);
            if (info != null) {
                queue.addAll(info.interfaces());
            }
        }
        return out;
    }

    public boolean isAssignable(final String to, final String from) {
        if (to.equals(from) || "java/lang/Object".equals(to)) {
            return true;
        }
        return supertypes(from).contains(to);
    }

    public String commonSuperClass(final String a, final String b) {
        if (isAssignable(a, b)) {
            return a;
        }
        if (isAssignable(b, a)) {
            return b;
        }
        final Info ia = info(a);
        final Info ib = info(b);
        if (ia == null || ib == null || ia.isInterface() || ib.isInterface()) {
            return "java/lang/Object";
        }
        String current = ia.superName();
        while (current != null) {
            if (isAssignable(current, b)) {
                return current;
            }
            final Info info = info(current);
            current = info == null ? null : info.superName();
        }
        return "java/lang/Object";
    }

    public Optional<String> firstGameSuperclass(final String name) {
        String current = name;
        final Set<String> seen = new HashSet<>();
        while (current != null && seen.add(current)) {
            if (isGame(current)) {
                return Optional.of(current);
            }
            final Info info = info(current);
            if (info == null) {
                return Optional.empty();
            }
            current = info.superName();
        }
        return Optional.empty();
    }

    private static Info read(final byte[] bytes, final Rules rules, final boolean game) {
        final ClassReader reader;
        try {
            reader = new ClassReader(bytes);
        } catch (final RuntimeException e) {
            return null;
        }
        final Map<String, Integer> methods = new HashMap<>();
        final Map<String, Integer> fields = new HashMap<>();
        final Info[] out = new Info[1];
        final String[] head = new String[2];
        final List<String> interfaces = new ArrayList<>();
        final int[] access = new int[1];
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(final int version, final int acc, final String name, final String signature, final String superName,
                    final String[] itfs) {
                head[0] = name;
                head[1] = superName == null ? null : rules == null ? superName : rules.mapParent(rules.mapClass(superName));
                access[0] = acc;
                if (itfs != null) {
                    for (final String itf : itfs) {
                        interfaces.add(rules == null ? itf : rules.mapClass(itf));
                    }
                }
            }

            @Override
            public FieldVisitor visitField(final int acc, final String name, final String desc, final String signature, final Object value) {
                fields.put(name + " " + (rules == null ? desc : rules.mapDesc(desc)), acc);
                return null;
            }

            @Override
            public MethodVisitor visitMethod(final int acc, final String name, final String desc, final String signature,
                    final String[] exceptions) {
                methods.put(name + " " + (rules == null ? desc : rules.mapDesc(desc)), acc);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (head[0] == null) {
            return null;
        }
        out[0] = new Info(head[0], head[1], List.copyOf(interfaces), access[0], Map.copyOf(methods), Map.copyOf(fields), game);
        return out[0];
    }
}
