package com.afterburner.loader.forge;

import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

public final class LiveFinalOverrides {
    static final String PREFIX = "afterburner$override$";
    private static final String SELF = "com/afterburner/loader/forge/LiveFinalOverrides";
    private static final String OVERRIDE_DESC = "(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/invoke/MethodHandle;";

    private static final Map<String, Set<String>> OPENED = new ConcurrentHashMap<>();
    private static final Set<String> NAMES = ConcurrentHashMap.newKeySet();
    private static final Map<String, Set<String>> UNLOADED = new ConcurrentHashMap<>();

    private static final AtomicInteger SUPERS = new AtomicInteger();
    private static final ThreadLocal<int[]> SUPER = ThreadLocal.withInitial(() -> new int[1]);

    private static final ClassValue<Map<String, MethodHandle>> OVERRIDES = new ClassValue<>() {
        @Override
        protected Map<String, MethodHandle> computeValue(final Class<?> type) {
            Map<String, MethodHandle> found = null;
            for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
                for (final Method method : current.getDeclaredMethods()) {
                    if (!method.getName().startsWith(PREFIX) || Modifier.isStatic(method.getModifiers())) {
                        continue;
                    }
                    final String key = method.getName().substring(PREFIX.length()) + Type.getMethodDescriptor(method);
                    if (found == null) {
                        found = new HashMap<>();
                    }
                    if (!found.containsKey(key)) {
                        try {
                            method.setAccessible(true);
                            found.put(key, MethodHandles.lookup().unreflect(method));
                        } catch (final RuntimeException | IllegalAccessException e) {
                            LiveForgeMods.LOGGER.error("Could not reach {}.{}", current.getName(), method.getName(), e);
                        }
                    }
                }
            }
            return found == null ? Map.of() : Map.copyOf(found);
        }
    };

    private LiveFinalOverrides() {
    }

    public static @Nullable MethodHandle override(final Object self, final String key) {
        if (SUPERS.get() != 0) {
            final int[] pending = SUPER.get();
            if (pending[0] > 0) {
                pending[0]--;
                SUPERS.decrementAndGet();
                return null;
            }
        }
        return OVERRIDES.get(self.getClass()).get(key);
    }

    public static void superCall() {
        SUPER.get()[0]++;
        SUPERS.incrementAndGet();
    }

    static void open(final List<String[]> entries, final Instrumentation instrumentation, final List<String> warnings) {
        final Map<Class<?>, Set<String>> loaded = new LinkedHashMap<>();
        for (final String[] entry : entries) {
            final String owner = entry[0];
            final String member = entry[1];
            if (OPENED.getOrDefault(owner, Set.of()).contains(member)) {
                continue;
            }
            final Class<?> type = GameLayer.loadedClass(owner.replace('/', '.'));
            if (type == null) {
                UNLOADED.computeIfAbsent(owner, key -> ConcurrentHashMap.newKeySet()).add(member);
                continue;
            }
            final Method method = declared(type, member);
            if (method == null) {
                continue;
            }
            final int modifiers = method.getModifiers();
            if (Modifier.isFinal(modifiers) && !Modifier.isStatic(modifiers) && !Modifier.isPrivate(modifiers)) {
                loaded.computeIfAbsent(type, key -> new LinkedHashSet<>()).add(member);
            }
        }
        if (loaded.isEmpty()) {
            return;
        }
        final Map<Class<?>, byte[]> current = LiveMixins.capture(instrumentation, loaded.keySet());
        final List<ClassDefinition> definitions = new ArrayList<>();
        for (final Map.Entry<Class<?>, Set<String>> entry : loaded.entrySet()) {
            final byte[] bytes = current.get(entry.getKey());
            if (bytes != null) {
                definitions.add(new ClassDefinition(entry.getKey(), addPrologues(bytes, entry.getValue())));
            }
        }
        try {
            instrumentation.redefineClasses(definitions.toArray(ClassDefinition[]::new));
        } catch (final Exception | LinkageError e) {
            LiveForgeMods.LOGGER.error("Could not open the final methods {} for overriding", loaded.values(), e);
            warnings.add("Its classes that override game methods its access transformer makes non-final may fail to load: "
                    + LiveModLoad.rootMessage(e));
            return;
        }
        for (final ClassDefinition definition : definitions) {
            final Set<String> members = loaded.get(definition.getDefinitionClass());
            OPENED.computeIfAbsent(Type.getInternalName(definition.getDefinitionClass()), key -> ConcurrentHashMap.newKeySet()).addAll(members);
            for (final String member : members) {
                NAMES.add(member.substring(0, member.indexOf('(')));
            }
        }
        LiveForgeMods.LOGGER.info("Opened final game methods for overriding by mods loaded live: {}", loaded.values());
    }

    private static @Nullable Method declared(final Class<?> type, final String member) {
        for (final Method method : type.getDeclaredMethods()) {
            if (member.equals(method.getName() + Type.getMethodDescriptor(method))) {
                return method;
            }
        }
        return null;
    }

    static Set<String> names() {
        return NAMES;
    }

    static Set<String> unloadedOwners() {
        return UNLOADED.keySet();
    }

    static byte[] withPrologues(final String className, final byte[] bytes) {
        final Set<String> members = OPENED.get(className);
        return members == null ? bytes : addPrologues(bytes, members);
    }

    private static byte[] addPrologues(final byte[] bytes, final Set<String> members) {
        final ClassNode node = new ClassNode();
        final ClassReader reader = new ClassReader(bytes);
        reader.accept(node, 0);
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            final String member = method.name + method.desc;
            if (members.contains(member) && method.instructions != null && method.instructions.size() > 0 && !hasPrologue(method)) {
                method.instructions.insert(prologue(node.name, method, member));
                changed = true;
            }
        }
        if (!changed) {
            return bytes;
        }
        final ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hasPrologue(final MethodNode method) {
        int seen = 0;
        for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null && seen < 3; insn = insn.getNext()) {
            if (insn.getOpcode() < 0) {
                continue;
            }
            if (insn instanceof MethodInsnNode call && call.owner.equals(SELF)) {
                return true;
            }
            seen++;
        }
        return false;
    }

    private static InsnList prologue(final String owner, final MethodNode method, final String member) {
        final InsnList code = new InsnList();
        final LabelNode own = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new LdcInsnNode(member));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "override", OVERRIDE_DESC, false));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new JumpInsnNode(Opcodes.IFNULL, own));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (final Type argument : Type.getArgumentTypes(method.desc)) {
            code.add(new VarInsnNode(argument.getOpcode(Opcodes.ILOAD), slot));
            slot += argument.getSize();
        }
        final Type returned = Type.getReturnType(method.desc);
        final String invokeDesc = "(L" + owner + ";" + method.desc.substring(1);
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/invoke/MethodHandle", "invoke", invokeDesc, false));
        code.add(new InsnNode(returned.getOpcode(Opcodes.IRETURN)));
        code.add(own);
        code.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/invoke/MethodHandle"}));
        code.add(new InsnNode(Opcodes.POP));
        return code;
    }

    static boolean stripFinal(final ClassNode node) {
        final Set<String> members = UNLOADED.get(node.name);
        if (members == null) {
            return false;
        }
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_FINAL) != 0 && members.contains(method.name + method.desc)) {
                method.access &= ~Opcodes.ACC_FINAL;
                changed = true;
            }
        }
        return changed;
    }

    private enum Target { NONE, RENAMED, OPENED }

    static boolean rewriteModClass(final ClassNode node) {
        if (OPENED.isEmpty() || node.superName == null) {
            return false;
        }
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) != 0 || !NAMES.contains(method.name)) {
                continue;
            }
            if (inheritsOpened(node.superName, method.name + method.desc)) {
                method.name = PREFIX + method.name;
                changed = true;
            }
        }
        for (final MethodNode method : node.methods) {
            if (method.instructions == null) {
                continue;
            }
            for (final AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL || !NAMES.contains(call.name)) {
                    continue;
                }
                switch (superTarget(call.owner, call.name, call.desc)) {
                    case RENAMED -> {
                        call.name = PREFIX + call.name;
                        changed = true;
                    }
                    case OPENED -> {
                        method.instructions.insertBefore(call, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "superCall", "()V", false));
                        changed = true;
                    }
                    case NONE -> {
                    }
                }
            }
        }
        return changed;
    }

    private static boolean inheritsOpened(final String superName, final String member) {
        for (ClassInfo info = ClassInfo.forName(superName); info != null; info = info.getSuperClass()) {
            if (OPENED.getOrDefault(info.getName(), Set.of()).contains(member)) {
                return true;
            }
        }
        return false;
    }

    private static Target superTarget(final String owner, final String name, final String desc) {
        boolean overridden = false;
        for (ClassInfo info = ClassInfo.forName(owner); info != null; info = info.getSuperClass()) {
            if (OPENED.getOrDefault(info.getName(), Set.of()).contains(name + desc)) {
                return overridden ? Target.RENAMED : Target.OPENED;
            }
            if (info.findMethod(name, desc, ClassInfo.INCLUDE_ALL) != null || info.findMethod(PREFIX + name, desc, ClassInfo.INCLUDE_ALL) != null) {
                overridden = true;
            }
        }
        return Target.NONE;
    }
}
