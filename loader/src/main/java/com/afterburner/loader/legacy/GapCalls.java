package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

final class GapCalls {
    private static final String HOOK = "com/afterburner/loader/legacy/runtime/LegacyHooks";
    private static final String FLAG = "legacy$gap$";

    private final ClassModel model;
    private final LegacyReport.Mod mod;
    private final Map<String, ClassNode> classes = new HashMap<>();
    private final Map<String, String> paths = new HashMap<>();
    private final Map<String, Boolean> broken = new HashMap<>();

    GapCalls(final ClassModel model, final LegacyReport.Mod mod) {
        this.model = model;
        this.mod = mod;
    }

    private static final class Call {
        final MethodNode caller;
        final ClassNode owner;
        final MethodInsnNode insn;
        final String callee;
        boolean plain;
        boolean checked;

        Call(final MethodNode caller, final ClassNode owner, final MethodInsnNode insn, final String callee, final boolean plain) {
            this.caller = caller;
            this.owner = owner;
            this.insn = insn;
            this.callee = callee;
            this.plain = plain;
        }

        String callerKey() {
            return key(owner.name, caller.name, caller.desc);
        }
    }

    private final Map<MethodNode, Frame<BasicValue>[]> frames = new HashMap<>();

    void apply(final Map<String, byte[]> entries) {
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            final String path = entry.getKey();
            if (!LegacyJar.isClass(path) || path.endsWith("module-info.class") || entry.getValue() == null) {
                continue;
            }
            try {
                final ClassNode node = new ClassNode();
                new ClassReader(entry.getValue()).accept(node, ClassReader.SKIP_FRAMES);
                if (!isMixin(node)) {
                    classes.put(node.name, node);
                    paths.put(node.name, path);
                }
            } catch (final RuntimeException e) {
            }
        }
        final Set<String> gappy = new HashSet<>();
        final List<Call> calls = new ArrayList<>();
        for (final ClassNode node : classes.values()) {
            for (final MethodNode method : node.methods) {
                final String key = key(node.name, method.name, method.desc);
                if (isBroken(node.name) || usesMissing(method)) {
                    gappy.add(key);
                }
                collectCalls(node, method, calls);
            }
        }
        final Map<String, List<Call>> byCallee = new HashMap<>();
        for (final Call call : calls) {
            byCallee.computeIfAbsent(call.callee, k -> new ArrayList<>()).add(call);
        }
        final List<String> queue = new ArrayList<>(gappy);
        while (!queue.isEmpty()) {
            final String callee = queue.remove(queue.size() - 1);
            for (final Call call : byCallee.getOrDefault(callee, List.of())) {
                if (call.plain && !call.checked) {
                    call.checked = true;
                    call.plain = startsStatement(call);
                }
                if (!call.plain && gappy.add(call.callerKey())) {
                    queue.add(call.callerKey());
                }
            }
        }
        final Map<ClassNode, List<Call>> guarded = new HashMap<>();
        for (final Call call : calls) {
            if (call.plain && gappy.contains(call.callee)) {
                guarded.computeIfAbsent(call.owner, k -> new ArrayList<>()).add(call);
            }
        }
        int sites = 0;
        for (final Map.Entry<ClassNode, List<Call>> entry : guarded.entrySet()) {
            final ClassNode node = entry.getKey();
            try {
                final int done = guard(node, entry.getValue());
                if (done > 0) {
                    for (final Call call : entry.getValue()) {
                        new Analyzer<>(new BasicVerifier()).analyze(node.name, call.caller);
                    }
                    final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
                    node.accept(writer);
                    entries.put(paths.get(node.name), writer.toByteArray());
                    sites += done;
                }
            } catch (final RuntimeException | AnalyzerException e) {
                mod.problems.add("could not guard the calls of " + node.name.replace('/', '.') + " against 26.3's gaps: " + e);
            }
        }
        mod.gapCalls += sites;
    }

    private boolean startsStatement(final Call call) {
        if (!frames.containsKey(call.caller)) {
            Frame<BasicValue>[] analysed;
            try {
                analysed = new Analyzer<>(new BasicInterpreter()).analyze(call.owner.name, call.caller);
            } catch (final AnalyzerException e) {
                analysed = null;
            }
            frames.put(call.caller, analysed);
        }
        final Frame<BasicValue>[] analysed = frames.get(call.caller);
        if (analysed == null) {
            return false;
        }
        final InsnList instructions = call.caller.instructions;
        final int index = instructions.indexOf(call.insn);
        for (final TryCatchBlockNode block : call.caller.tryCatchBlocks) {
            if (block.type != null && CATCHES_LINKAGE.contains(block.type) && instructions.indexOf(block.start) <= index
                    && index < instructions.indexOf(block.end)) {
                return false;
            }
        }
        final int first = argumentStart(instructions.toArray(), index, call.insn);
        return first >= 0 && first < analysed.length && analysed[first] != null && analysed[first].getStackSize() == 0;
    }

    private static final Set<String> CATCHES_LINKAGE = Set.of("java/lang/Throwable", "java/lang/Error", "java/lang/LinkageError",
            "java/lang/IncompatibleClassChangeError", "java/lang/NoClassDefFoundError", "java/lang/NoSuchMethodError",
            "java/lang/NoSuchFieldError", "java/lang/AbstractMethodError");

    private void collectCalls(final ClassNode node, final MethodNode method, final List<Call> calls) {
        if (method.instructions.size() == 0) {
            return;
        }
        final AbstractInsnNode[] code = method.instructions.toArray();
        for (int i = 0; i < code.length; i++) {
            if (!(code[i] instanceof MethodInsnNode insn) || insn.owner.startsWith("[") || "<init>".equals(insn.name)) {
                continue;
            }
            final String declaring = declaring(insn.owner, insn.name, insn.desc);
            if (declaring == null) {
                continue;
            }
            final String callee = key(declaring, insn.name, insn.desc);
            final boolean plain = Type.getReturnType(insn.desc) == Type.VOID_TYPE && !declaring.equals(node.name)
                    && !insn.owner.equals(node.name) && (node.access & Opcodes.ACC_INTERFACE) == 0
                    && !"<clinit>".equals(method.name) && !"<init>".equals(method.name) && argumentStart(code, i, insn) >= 0;
            calls.add(new Call(method, node, insn, callee, plain));
        }
    }

    private static int argumentStart(final AbstractInsnNode[] code, final int call, final MethodInsnNode insn) {
        int values = Type.getArgumentTypes(insn.desc).length + (insn.getOpcode() == Opcodes.INVOKESTATIC ? 0 : 1);
        int first = call;
        for (int i = call - 1; values > 0 && i >= 0; i--) {
            final AbstractInsnNode prior = code[i];
            if (prior.getOpcode() < 0) {
                if (prior instanceof LabelNode) {
                    return -1;
                }
                continue;
            }
            if (!isPlainPush(prior)) {
                return -1;
            }
            values--;
            first = i;
        }
        if (values > 0) {
            return -1;
        }
        return first;
    }

    private static boolean isPlainPush(final AbstractInsnNode insn) {
        final int op = insn.getOpcode();
        return op >= Opcodes.ACONST_NULL && op <= Opcodes.LDC || op >= Opcodes.ILOAD && op <= Opcodes.ALOAD || op == Opcodes.GETSTATIC;
    }

    private int guard(final ClassNode node, final List<Call> calls) {
        int next = 0;
        for (final FieldNode field : node.fields) {
            if (field.name.startsWith(FLAG)) {
                next = Math.max(next, Integer.parseInt(field.name.substring(FLAG.length())) + 1);
            }
        }
        int done = 0;
        for (final Call call : calls) {
            final AbstractInsnNode[] code = call.caller.instructions.toArray();
            final int index = call.caller.instructions.indexOf(call.insn);
            final int first = index < 0 ? -1 : argumentStart(code, index, call.insn);
            if (first < 0) {
                continue;
            }
            final String flag = FLAG + next++;
            node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, flag, "Z", null, null));
            wrap(node, call, code[first], flag);
            done++;
        }
        return done;
    }

    private static void wrap(final ClassNode node, final Call call, final AbstractInsnNode first, final String flag) {
        final MethodNode method = call.caller;
        final LabelNode start = new LabelNode();
        final LabelNode end = new LabelNode();
        final LabelNode handler = new LabelNode();
        final LabelNode after = new LabelNode();
        final InsnList head = new InsnList();
        head.add(new FieldInsnNode(Opcodes.GETSTATIC, node.name, flag, "Z"));
        head.add(new JumpInsnNode(Opcodes.IFNE, after));
        head.add(start);
        method.instructions.insertBefore(first, head);
        final InsnList tail = new InsnList();
        tail.add(end);
        tail.add(new JumpInsnNode(Opcodes.GOTO, after));
        tail.add(handler);
        tail.add(new LdcInsnNode(node.name.replace('/', '.') + "." + method.name + " -> "
                + call.insn.owner.replace('/', '.') + "." + call.insn.name));
        tail.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "gapCall", "(Ljava/lang/Throwable;Ljava/lang/String;)V", false));
        tail.add(new InsnNode(Opcodes.ICONST_1));
        tail.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, flag, "Z"));
        tail.add(after);
        method.instructions.insert(call.insn, tail);
        method.tryCatchBlocks.add(0, new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        method.maxStack = Math.max(method.maxStack, 2);
    }

    private boolean usesMissing(final MethodNode method) {
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                if (missingMethod(call.owner, call.name, call.desc)) {
                    return true;
                }
            } else if (insn instanceof FieldInsnNode field) {
                if (ApiCheck.isGapOwner(field.owner) && (model.info(field.owner) == null || model.field(field.owner, field.name, field.desc).missing())) {
                    return true;
                }
            } else if (insn instanceof TypeInsnNode type) {
                if ("java/lang/NoClassDefFoundError".equals(type.desc) && type.getOpcode() == Opcodes.NEW) {
                    return true;
                }
                if (missingType(type.desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean missingMethod(final String owner, final String name, final String desc) {
        if (owner.startsWith("[")) {
            return false;
        }
        if (ApiCheck.isGapOwner(owner)) {
            return model.info(owner) == null || model.method(owner, name, desc).missing();
        }
        return classes.containsKey(owner) && isBroken(owner);
    }

    private boolean missingType(final String type) {
        String name = type;
        while (name.startsWith("[")) {
            name = name.substring(1);
        }
        if (name.startsWith("L") && name.endsWith(";")) {
            name = name.substring(1, name.length() - 1);
        }
        return ApiCheck.isGameName(name) && model.info(name) == null;
    }

    private boolean isBroken(final String name) {
        final Boolean known = broken.get(name);
        if (known != null) {
            return known;
        }
        broken.put(name, false);
        boolean result = false;
        final ClassNode node = classes.get(name);
        if (node != null) {
            final List<String> supers = new ArrayList<>(node.interfaces);
            if (node.superName != null) {
                supers.add(node.superName);
            }
            for (final String type : supers) {
                if (ApiCheck.isGameName(type) ? model.info(type) == null : classes.containsKey(type) && isBroken(type)) {
                    result = true;
                    break;
                }
            }
        }
        broken.put(name, result);
        return result;
    }

    private String declaring(final String owner, final String name, final String desc) {
        for (String type = owner; type != null; ) {
            final ClassNode node = classes.get(type);
            if (node == null) {
                return null;
            }
            for (final MethodNode method : node.methods) {
                if (method.name.equals(name) && method.desc.equals(desc)) {
                    return (method.access & Opcodes.ACC_ABSTRACT) != 0 ? null : type;
                }
            }
            type = node.superName;
        }
        return null;
    }

    private static String key(final String owner, final String name, final String desc) {
        return owner + "." + name + desc;
    }

    private static boolean isMixin(final ClassNode node) {
        for (final List<AnnotationNode> list : java.util.Arrays.asList(node.invisibleAnnotations, node.visibleAnnotations)) {
            if (list != null) {
                for (final AnnotationNode annotation : list) {
                    if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(annotation.desc)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
