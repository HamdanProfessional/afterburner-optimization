package com.afterburner.loader.legacy;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

final class VerifyGuard {
    private static final String OBJECT = "java/lang/Object";
    private static final boolean VERIFY_ALL = Boolean.getBoolean("afterburner.legacy.verifyAll");

    private final ClassModel model;
    private final LegacyReport.Mod mod;
    private final Map<String, Boolean> unloadable = new HashMap<>();
    private final Map<String, ClassModel.Info> translated = new HashMap<>();

    VerifyGuard(final ClassModel model, final LegacyReport.Mod mod) {
        this.model = model;
        this.mod = mod;
    }

    int apply(final Map<String, byte[]> entries) {
        headers(entries);
        int changed = 0;
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!LegacyJar.isClass(entry.getKey()) || entry.getKey().endsWith("module-info.class")) {
                continue;
            }
            try {
                final byte[] out = check(entry.getValue());
                if (out != null) {
                    entry.setValue(out);
                    changed++;
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not check the types in " + entry.getKey() + ": " + e);
            }
        }
        return changed;
    }

    private void headers(final Map<String, byte[]> entries) {
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (LegacyJar.isClass(entry.getKey()) && !entry.getKey().endsWith("module-info.class")) {
                try {
                    new ClassReader(entry.getValue()).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public void visit(final int version, final int access, final String name, final String signature,
                                final String superName, final String[] interfaces) {
                            translated.put(name, new ClassModel.Info(name, superName,
                                    interfaces == null ? List.of() : Arrays.asList(interfaces), access, Map.of(), Map.of(), false));
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                } catch (final RuntimeException ignored) {
                }
            } else if (LegacyJar.isNestedJar(entry.getKey())) {
                try {
                    headers(LegacyJar.read(entry.getValue()));
                } catch (final IOException ignored) {
                }
            }
        }
    }

    private ClassModel.Info info(final String name) {
        final ClassModel.Info own = translated.get(name);
        return own != null ? own : model.info(name);
    }

    private boolean isLegacy(final String name) {
        return translated.containsKey(name) || model.isLegacy(name);
    }

    private boolean knownChain(final String name) {
        String current = name;
        for (int depth = 0; depth < 64 && current != null; depth++) {
            if (OBJECT.equals(current)) {
                return true;
            }
            final ClassModel.Info info = info(current);
            if (info == null) {
                return false;
            }
            current = info.superName();
        }
        return current == null;
    }

    private boolean isAssignable(final String to, final String from) {
        if (to.equals(from) || OBJECT.equals(to)) {
            return true;
        }
        final Set<String> seen = new HashSet<>();
        final Deque<String> queue = new ArrayDeque<>();
        queue.add(from);
        while (!queue.isEmpty()) {
            final String current = queue.poll();
            if (!seen.add(current)) {
                continue;
            }
            if (current.equals(to)) {
                return true;
            }
            final ClassModel.Info info = info(current);
            if (info != null) {
                if (info.superName() != null) {
                    queue.add(info.superName());
                }
                queue.addAll(info.interfaces());
            }
        }
        return false;
    }

    private byte[] check(final byte[] bytes) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        if (isMixin(node) || unloadable(node.name)) {
            return null;
        }
        boolean frames = false;
        boolean cut = false;
        for (final MethodNode method : node.methods) {
            if (method.instructions.size() == 0) {
                continue;
            }
            if (!mentionsUnloadable(method)) {
                final boolean standIn = mentionsStandIn(method);
                if (VERIFY_ALL || standIn) {
                    final Check audit = new Check(node);
                    try {
                        new Analyzer<>(audit).analyze(node.name, method);
                    } catch (final AnalyzerException | RuntimeException e) {
                        continue;
                    }
                    reportMismatch(node, method, audit, standIn);
                    if (standIn && audit.mismatch != null) {
                        cutMismatch(node, method, audit.mismatch);
                        cut = true;
                    }
                }
                continue;
            }
            final String badCatch = unloadableCatch(method);
            if (badCatch != null) {
                cut(node, method, badCatch);
                cut = true;
                continue;
            }
            cut |= standInLambdas(node, method);
            cut |= standInClassLiterals(method);
            final Check check = new Check(node);
            try {
                new Analyzer<>(check).analyze(node.name, method);
            } catch (final AnalyzerException | RuntimeException e) {
                continue;
            }
            reportMismatch(node, method, check, true);
            if (check.failure != null) {
                cut(node, method, check.failure);
                cut = true;
            } else if (check.mismatch != null) {
                cutMismatch(node, method, check.mismatch);
                cut = true;
            } else if (check.merges) {
                frames = true;
            }
        }
        if (!cut && !frames) {
            return null;
        }
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private boolean standInLambdas(final ClassNode owner, final MethodNode method) {
        boolean changed = false;
        for (final AbstractInsnNode insn : method.instructions.toArray()) {
            if (!(insn instanceof InvokeDynamicInsnNode indy)) {
                continue;
            }
            final String type = lambdaUnloadable(indy);
            if (type == null) {
                continue;
            }
            final Type made = Type.getReturnType(indy.desc);
            String target = "";
            for (final Object arg : indy.bsmArgs) {
                if (arg instanceof Handle handle) {
                    target = " from " + handle.getOwner().replace('/', '.') + "." + handle.getName();
                    break;
                }
            }
            final String message = owner.name.replace('/', '.') + "." + method.name + " makes a " + made.getClassName() + target
                    + ", which uses " + type.replace('/', '.') + " (it can't load in 26.3); it gets a stand-in that throws when called";
            final InsnList code = new InsnList();
            final Type[] captured = Type.getArgumentTypes(indy.desc);
            for (int i = captured.length - 1; i >= 0; i--) {
                code.add(new InsnNode(captured[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
            }
            code.add(new LdcInsnNode(made));
            code.add(new LdcInsnNode(message));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyMissing", "lambda",
                    "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;", false));
            code.add(new TypeInsnNode(Opcodes.CHECKCAST, made.getInternalName()));
            method.instructions.insert(indy, code);
            method.instructions.remove(indy);
            mod.methodsCut.add(message);
            changed = true;
        }
        return changed;
    }

    private boolean standInClassLiterals(final MethodNode method) {
        boolean changed = false;
        for (final AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Type type && type.getSort() == Type.OBJECT
                    && unloadable(type.getInternalName())) {
                final InsnList code = new InsnList();
                code.add(new LdcInsnNode(type.getInternalName()));
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyMissing", "type",
                        "(Ljava/lang/String;)Ljava/lang/Class;", false));
                method.instructions.insert(ldc, code);
                method.instructions.remove(ldc);
                changed = true;
            }
        }
        return changed;
    }

    private String lambdaUnloadable(final InvokeDynamicInsnNode indy) {
        if (!"java/lang/invoke/LambdaMetafactory".equals(indy.bsm.getOwner())) {
            return null;
        }
        final Type made = Type.getReturnType(indy.desc);
        if (made.getSort() != Type.OBJECT || unloadable(made.getInternalName())) {
            return null;
        }
        for (final Object arg : indy.bsmArgs) {
            String found = null;
            if (arg instanceof Type type && type.getSort() == Type.METHOD) {
                found = firstUnloadable(type);
            } else if (arg instanceof Handle handle) {
                found = unloadable(handle.getOwner()) ? handle.getOwner()
                        : firstUnloadable(handle.getDesc().startsWith("(") ? Type.getMethodType(handle.getDesc()) : Type.getType(handle.getDesc()));
            }
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private String firstUnloadable(final Type type) {
        if (type.getSort() == Type.METHOD) {
            for (final Type arg : type.getArgumentTypes()) {
                final String found = firstUnloadable(arg);
                if (found != null) {
                    return found;
                }
            }
            return firstUnloadable(type.getReturnType());
        }
        final Type element = type.getSort() == Type.ARRAY ? type.getElementType() : type;
        return element.getSort() == Type.OBJECT && unloadable(element.getInternalName()) ? element.getInternalName() : null;
    }

    private String unloadableCatch(final MethodNode method) {
        for (final TryCatchBlockNode block : method.tryCatchBlocks) {
            if (block.type != null && unloadable(block.type)) {
                return block.type;
            }
        }
        return null;
    }

    private static boolean isMixin(final ClassNode node) {
        return hasMixin(node.invisibleAnnotations) || hasMixin(node.visibleAnnotations);
    }

    private static boolean hasMixin(final List<AnnotationNode> annotations) {
        if (annotations != null) {
            for (final AnnotationNode annotation : annotations) {
                if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(annotation.desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean mentionsUnloadable(final MethodNode method) {
        for (final TryCatchBlockNode block : method.tryCatchBlocks) {
            if (block.type != null && unloadable(block.type)) {
                return true;
            }
        }
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                if (unloadable(call.owner) || descMentions(call.desc)) {
                    return true;
                }
            } else if (insn instanceof FieldInsnNode field) {
                if (unloadable(field.owner) || typeMentions(Type.getType(field.desc))) {
                    return true;
                }
            } else if (insn instanceof TypeInsnNode type) {
                if (typeMentions(type.desc.startsWith("[") ? Type.getType(type.desc) : Type.getObjectType(type.desc))) {
                    return true;
                }
            } else if (insn instanceof MultiANewArrayInsnNode array) {
                if (typeMentions(Type.getType(array.desc))) {
                    return true;
                }
            } else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Type type && type.getSort() != Type.METHOD) {
                if (typeMentions(type)) {
                    return true;
                }
            } else if (insn instanceof InvokeDynamicInsnNode indy) {
                if (descMentions(indy.desc) || lambdaUnloadable(indy) != null) {
                    return true;
                }
            }
        }
        return descMentions(method.desc);
    }

    private static final String STAND_INS = "com/afterburner/loader/legacy/runtime/";

    private static boolean mentionsStandIn(final MethodNode method) {
        if (method.desc.contains(STAND_INS)) {
            return true;
        }
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                if (call.owner.contains(STAND_INS) || call.desc.contains(STAND_INS)) {
                    return true;
                }
            } else if (insn instanceof FieldInsnNode field) {
                if (field.owner.contains(STAND_INS) || field.desc.contains(STAND_INS)) {
                    return true;
                }
            } else if (insn instanceof TypeInsnNode type) {
                if (type.desc.contains(STAND_INS)) {
                    return true;
                }
            } else if (insn instanceof InvokeDynamicInsnNode indy) {
                if (indy.desc.contains(STAND_INS)) {
                    return true;
                }
                for (final Object arg : indy.bsmArgs) {
                    if (arg instanceof Handle handle && (handle.getOwner().contains(STAND_INS) || handle.getDesc().contains(STAND_INS))
                            || arg instanceof Type type && type.getDescriptor().contains(STAND_INS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean descMentions(final String desc) {
        for (final Type arg : Type.getArgumentTypes(desc)) {
            if (typeMentions(arg)) {
                return true;
            }
        }
        return typeMentions(Type.getReturnType(desc));
    }

    private boolean typeMentions(final Type type) {
        final Type element = type.getSort() == Type.ARRAY ? type.getElementType() : type;
        return element.getSort() == Type.OBJECT && unloadable(element.getInternalName());
    }

    boolean unloadable(final String name) {
        if (name.startsWith("[")) {
            final Type element = Type.getType(name).getElementType();
            return element.getSort() == Type.OBJECT && unloadable(element.getInternalName());
        }
        final Boolean known = unloadable.get(name);
        if (known != null) {
            return known;
        }
        unloadable.put(name, false);
        final ClassModel.Info info = info(name);
        final boolean result;
        if (info == null) {
            result = ApiCheck.isGameName(name) && !isLegacy(name);
        } else if (!isLegacy(name)) {
            result = false;
        } else {
            boolean broken = false;
            if (info.superName() != null) {
                final ClassModel.Info parent = info(info.superName());
                broken = unloadable(info.superName()) || parent != null && parent.isInterface();
            }
            for (final String itf : info.interfaces()) {
                final ClassModel.Info type = info(itf);
                broken |= unloadable(itf) || type != null && !type.isInterface();
            }
            result = broken;
        }
        unloadable.put(name, result);
        return result;
    }

    private void cut(final ClassNode owner, final MethodNode method, final String type) {
        final String message = owner.name.replace('/', '.') + "." + method.name + " uses " + type.replace('/', '.')
                + ", which can't load in 26.3";
        final InsnList code = new InsnList();
        code.add(new TypeInsnNode(Opcodes.NEW, "java/lang/NoClassDefFoundError"));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new LdcInsnNode(message));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/NoClassDefFoundError", "<init>", "(Ljava/lang/String;)V", false));
        code.add(new InsnNode(Opcodes.ATHROW));
        method.instructions = code;
        method.tryCatchBlocks.clear();
        method.localVariables = null;
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.visibleTypeAnnotations = null;
        method.invisibleTypeAnnotations = null;
        method.maxStack = 3;
        mod.methodsCut.add(message);
    }

    private void reportMismatch(final ClassNode node, final MethodNode method, final Check check, final boolean cuts) {
        if (VERIFY_ALL && check.mismatch != null && check.failure == null) {
            mod.problems.add("type mismatch in " + node.name.replace('/', '.') + "." + method.name + method.desc + ": " + check.mismatch
                    + (cuts ? " (method cut)" : " (the JVM refuses the whole class)"));
        }
    }

    private void cutMismatch(final ClassNode owner, final MethodNode method, final String mismatch) {
        final String message = owner.name.replace('/', '.') + "." + method.name + " passes " + mismatch
                + " in 26.3; it throws instead of the JVM refusing the whole class";
        final InsnList code = new InsnList();
        code.add(new TypeInsnNode(Opcodes.NEW, "java/lang/IncompatibleClassChangeError"));
        code.add(new InsnNode(Opcodes.DUP));
        code.add(new LdcInsnNode(message));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/IncompatibleClassChangeError", "<init>", "(Ljava/lang/String;)V",
                false));
        code.add(new InsnNode(Opcodes.ATHROW));
        method.instructions = code;
        method.tryCatchBlocks.clear();
        method.localVariables = null;
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.visibleTypeAnnotations = null;
        method.invisibleTypeAnnotations = null;
        method.maxStack = 3;
        mod.methodsCut.add(message);
    }

    private final class Check extends SimpleVerifier {
        String failure;
        boolean merges;
        String mismatch;

        Check(final ClassNode owner) {
            super(Opcodes.ASM9, Type.getObjectType(owner.name), owner.superName == null ? null : Type.getObjectType(owner.superName),
                    owner.interfaces.stream().map(Type::getObjectType).toList(), (owner.access & Opcodes.ACC_INTERFACE) != 0);
        }

        @Override
        protected boolean isSubTypeOf(final BasicValue value, final BasicValue expected) {
            final Type to = expected.getType();
            final Type from = value.getType();
            if (to != null && from != null && isReference(to) && isReference(from)) {
                if (failure == null) {
                    failure = loadsUnloadable(to, from);
                }
                if (mismatch == null && failure == null) {
                    mismatch = mismatch(to, from);
                }
                return true;
            }
            return super.isSubTypeOf(value, expected);
        }

        @Override
        public BasicValue merge(final BasicValue value1, final BasicValue value2) {
            final Type a = value1.getType();
            final Type b = value2.getType();
            if (a != null && b != null && isReference(a) && isReference(b) && !a.equals(b)
                    && (loadsUnloadable(a, b) != null || loadsUnloadable(b, a) != null)) {
                merges = true;
            }
            return super.merge(value1, value2);
        }

        private String loadsUnloadable(final Type to, final Type from) {
            if (to.equals(from) || "null".equals(from.getInternalName())) {
                return null;
            }
            if (to.getSort() == Type.ARRAY) {
                if (from.getSort() != Type.ARRAY) {
                    return null;
                }
                final Type toPart = Type.getType(to.getDescriptor().substring(1));
                final Type fromPart = Type.getType(from.getDescriptor().substring(1));
                return isReference(toPart) && isReference(fromPart) ? loadsUnloadable(toPart, fromPart) : null;
            }
            final String target = to.getInternalName();
            if (OBJECT.equals(target)) {
                return null;
            }
            if (unloadable(target)) {
                return target;
            }
            final ClassModel.Info info = info(target);
            if (info != null && info.isInterface()) {
                return null;
            }
            if (from.getSort() == Type.OBJECT && unloadable(from.getInternalName())) {
                return from.getInternalName();
            }
            return null;
        }

        private String mismatch(final Type to, final Type from) {
            if (to.equals(from) || "null".equals(from.getInternalName())) {
                return null;
            }
            if (to.getSort() == Type.ARRAY || from.getSort() == Type.ARRAY) {
                if (to.getSort() != Type.ARRAY || from.getSort() != Type.ARRAY) {
                    return to.getSort() == Type.ARRAY ? to.getClassName() + " expected, " + from.getClassName() + " given" : null;
                }
                final Type toPart = Type.getType(to.getDescriptor().substring(1));
                final Type fromPart = Type.getType(from.getDescriptor().substring(1));
                return isReference(toPart) && isReference(fromPart) ? mismatch(toPart, fromPart) : null;
            }
            final String target = to.getInternalName();
            final ClassModel.Info toInfo = info(target);
            final ClassModel.Info fromInfo = info(from.getInternalName());
            if (OBJECT.equals(target) || toInfo == null || toInfo.isInterface()) {
                return null;
            }
            if (fromInfo == null) {
                return (toInfo.access() & Opcodes.ACC_FINAL) != 0 ? from.getClassName() + " where final " + to.getClassName() + " is expected"
                        : null;
            }
            if (isAssignable(target, from.getInternalName()) || !knownChain(from.getInternalName())) {
                return null;
            }
            return from.getClassName() + " where " + to.getClassName() + " is expected";
        }

        private static boolean isReference(final Type type) {
            return type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY;
        }

        @Override
        protected boolean isInterface(final Type type) {
            final ClassModel.Info info = info(type.getInternalName());
            return info != null && info.isInterface();
        }

        @Override
        protected Type getSuperClass(final Type type) {
            if (OBJECT.equals(type.getInternalName())) {
                return null;
            }
            final ClassModel.Info info = info(type.getInternalName());
            return Type.getObjectType(info == null || info.superName() == null ? OBJECT : info.superName());
        }

        @Override
        protected boolean isAssignableFrom(final Type type1, final Type type2) {
            if (type1.equals(type2) || OBJECT.equals(type1.getInternalName())) {
                return true;
            }
            if (type1.getSort() == Type.ARRAY || type2.getSort() == Type.ARRAY) {
                if (type1.getSort() != Type.ARRAY || type2.getSort() != Type.ARRAY) {
                    return false;
                }
                final Type a = Type.getType(type1.getDescriptor().substring(1));
                final Type b = Type.getType(type2.getDescriptor().substring(1));
                return isReference(a) && isReference(b) ? isAssignableFrom(a, b) : a.equals(b);
            }
            return isAssignable(type1.getInternalName(), type2.getInternalName());
        }

        @Override
        protected Class<?> getClass(final Type type) {
            throw new IllegalStateException("no class loading here: " + type);
        }
    }
}
