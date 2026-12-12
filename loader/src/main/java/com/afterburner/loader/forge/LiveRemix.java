package com.afterburner.loader.forge;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.service.MixinService;

final class LiveRemix {
    interface Applier {
        List<String> apply(ClassNode node, SortedSet<Object> mixins);
    }

    record Result(ClassNode mixed, Set<AbstractInsnNode> before, Set<AbstractInsnNode> boundary) {}

    private LiveRemix() {}

    static @Nullable Result remix(final String name, final SortedSet<Object> added, final SortedSet<Object> startup,
            final Applier applier) {
        final ClassNode fresh = unmixed(name);
        if (fresh == null) {
            return null;
        }
        final Set<AbstractInsnNode> boundary = MixinFlattener.instructions(fresh);
        final SortedSet<Object> all = new TreeSet<>(startup);
        all.addAll(added);
        if (!applyFresh(name, fresh, all, applier)) {
            return null;
        }
        final Set<AbstractInsnNode> before = Collections.newSetFromMap(new IdentityHashMap<>());
        before.addAll(boundary);
        final MethodNode init = staticInit(fresh);
        if (init != null && !added(init, boundary).isEmpty()) {
            final ClassNode startupOnly = unmixed(name);
            if (startupOnly == null) {
                return null;
            }
            final Set<AbstractInsnNode> startupBoundary = MixinFlattener.instructions(startupOnly);
            if (!applyFresh(name, startupOnly, startup, applier)) {
                return null;
            }
            final MethodNode startupInit = staticInit(startupOnly);
            before.addAll(startupPart(init, boundary, startupInit == null ? List.of() : added(startupInit, startupBoundary)));
        }
        LiveForgeMods.LOGGER.info("Mixed {} again from its unmixed class, with its {} startup mixin(s) and {} new one(s)", name,
                startup.size(), added.size());
        return new Result(fresh, before, boundary);
    }

    private static @Nullable ClassNode unmixed(final String name) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(name.replace('.', '/'), true);
        } catch (final Exception e) {
            LiveForgeMods.LOGGER.debug("The unmixed class {} could not be read", name, e);
            return null;
        }
    }

    private static boolean applyFresh(final String name, final ClassNode node, final SortedSet<Object> mixins, final Applier applier) {
        final Map<String, ClassInfo> cache = Access.get(null, ClassInfo.class, "cache");
        final ClassInfo saved = cache.get(node.name);
        try {
            cache.remove(node.name);
            final ClassInfo fresh = Access.invoke(Reflection.FROM_CLASS_NODE, null, node);
            if (saved != null && fresh != null) {
                final Set<Object> targeting = Access.get(saved, ClassInfo.class, "mixins");
                final Set<Object> freshTargeting = Access.get(fresh, ClassInfo.class, "mixins");
                freshTargeting.addAll(targeting);
            }
            final List<String> problems = applier.apply(node, mixins);
            if (!problems.isEmpty()) {
                LiveForgeMods.LOGGER.warn("Mixing {} again from its unmixed class still failed: {}", name, problems);
                return false;
            }
            return true;
        } catch (final RuntimeException | Error e) {
            if (e instanceof LiveLoadException) {
                throw e;
            }
            LiveForgeMods.LOGGER.warn("Mixing {} again from its unmixed class failed too", name, e);
            return false;
        } finally {
            if (saved != null) {
                cache.put(node.name, saved);
            } else {
                cache.remove(node.name);
            }
        }
    }

    private static @Nullable MethodNode staticInit(final ClassNode node) {
        for (final MethodNode method : node.methods) {
            if (method.name.equals("<clinit>") && method.instructions != null) {
                return method;
            }
        }
        return null;
    }

    private static List<AbstractInsnNode> added(final MethodNode method, final Set<AbstractInsnNode> boundary) {
        final List<AbstractInsnNode> added = new ArrayList<>();
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() >= 0 && !boundary.contains(insn)) {
                added.add(insn);
            }
        }
        return added;
    }

    private static Set<AbstractInsnNode> startupPart(final MethodNode init, final Set<AbstractInsnNode> boundary,
            final List<AbstractInsnNode> startup) {
        final List<AbstractInsnNode> mine = added(init, boundary);
        final List<String> mineKeys = keys(mine);
        final List<String> startupKeys = keys(startup);
        final boolean[] matched = match(mineKeys, startupKeys);
        final Set<AbstractInsnNode> part = Collections.newSetFromMap(new IdentityHashMap<>());
        for (int i = 0; i < mine.size(); i++) {
            if (matched[i]) {
                part.add(mine.get(i));
            }
        }
        final List<AbstractInsnNode> pending = new ArrayList<>();
        boolean previousStartup = true;
        for (final AbstractInsnNode insn : init.instructions) {
            if (insn.getOpcode() < 0) {
                if (!boundary.contains(insn)) {
                    pending.add(insn);
                }
                continue;
            }
            final boolean isStartup = part.contains(insn);
            if (isStartup && previousStartup) {
                part.addAll(pending);
            }
            pending.clear();
            previousStartup = isStartup || boundary.contains(insn);
        }
        return part;
    }

    private static boolean[] match(final List<String> mine, final List<String> theirs) {
        final int n = mine.size();
        final int m = theirs.size();
        final boolean[] matched = new boolean[n];
        if ((long) (n + 1) * (m + 1) > 16_000_000L) {
            int j = 0;
            for (int i = 0; i < n && j < m; i++) {
                final int found = theirs.subList(j, m).indexOf(mine.get(i));
                if (found >= 0) {
                    matched[i] = true;
                    j += found + 1;
                }
            }
            return matched;
        }
        final int[][] lengths = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--) {
            for (int j = m - 1; j >= 0; j--) {
                lengths[i][j] = mine.get(i).equals(theirs.get(j)) ? lengths[i + 1][j + 1] + 1
                        : Math.max(lengths[i + 1][j], lengths[i][j + 1]);
            }
        }
        for (int i = 0, j = 0; i < n && j < m;) {
            if (mine.get(i).equals(theirs.get(j))) {
                matched[i] = true;
                i++;
                j++;
            } else if (lengths[i + 1][j] >= lengths[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }
        return matched;
    }

    private static List<String> keys(final List<AbstractInsnNode> insns) {
        final List<String> keys = new ArrayList<>(insns.size());
        for (final AbstractInsnNode insn : insns) {
            keys.add(key(insn));
        }
        return keys;
    }

    private static String key(final AbstractInsnNode insn) {
        final StringBuilder key = new StringBuilder().append(insn.getOpcode()).append(' ');
        switch (insn) {
            case FieldInsnNode field -> key.append(field.owner).append('.').append(plain(field.name)).append(field.desc);
            case MethodInsnNode call -> key.append(call.owner).append('.').append(plain(call.name)).append(call.desc);
            case TypeInsnNode type -> key.append(type.desc);
            case LdcInsnNode ldc -> key.append(ldc.cst.getClass().getSimpleName()).append(':').append(ldc.cst);
            case IntInsnNode value -> key.append(value.operand);
            case IincInsnNode iinc -> key.append(iinc.incr);
            case InvokeDynamicInsnNode dynamic -> key.append(plain(dynamic.name)).append(dynamic.desc).append(dynamic.bsm);
            case MultiANewArrayInsnNode array -> key.append(array.desc).append(array.dims);
            default -> {
            }
        }
        return key.toString();
    }

    private static String plain(final String name) {
        int end = name.length();
        while (end > 0 && Character.isDigit(name.charAt(end - 1))) {
            end--;
        }
        return end < name.length() && end > 0 && name.charAt(end - 1) == '$' ? name.substring(0, end) : name;
    }

    private static final class Reflection {
        static final Method FROM_CLASS_NODE = Access.method(ClassInfo.class, "fromClassNode", ClassNode.class);
    }
}
