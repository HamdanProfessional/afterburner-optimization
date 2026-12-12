package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;
import org.objectweb.asm.tree.analysis.Frame;

final class StaticInitGuard {
    private static final String HOOK_OWNER = "com/afterburner/loader/legacy/runtime/LegacyMissing";
    private static final int MAX_GUARDED = 400;

    private final ClassModel model;
    private final LegacyReport.Mod mod;

    StaticInitGuard(final ClassModel model, final LegacyReport.Mod mod) {
        this.model = model;
        this.mod = mod;
    }

    int apply(final Map<String, byte[]> entries) {
        int changed = 0;
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (!LegacyJar.isClass(entry.getKey()) || entry.getKey().endsWith("module-info.class")) {
                continue;
            }
            try {
                final byte[] out = guard(entry.getValue());
                if (out != null) {
                    entry.setValue(out);
                    changed++;
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not guard the static initializer of " + entry.getKey() + ": " + e);
            }
        }
        return changed;
    }

    private byte[] guard(final byte[] bytes) {
        final ClassReader reader = new ClassReader(bytes);
        final ClassNode node = new ClassNode();
        reader.accept(node, ClassReader.SKIP_FRAMES);
        if (hasMixin(node.invisibleAnnotations) || hasMixin(node.visibleAnnotations)) {
            return null;
        }
        MethodNode clinit = null;
        for (final MethodNode method : node.methods) {
            if ("<clinit>".equals(method.name)) {
                clinit = method;
            }
        }
        if (clinit == null || clinit.instructions.size() == 0) {
            return null;
        }
        final Frame<BasicValue>[] frames;
        try {
            frames = new Analyzer<>(new BasicInterpreter()).analyze(node.name, clinit);
        } catch (final AnalyzerException e) {
            return null;
        }
        final AbstractInsnNode[] code = clinit.instructions.toArray();
        final List<int[]> statements = statements(code, frames);
        final Shape shape = new Shape(clinit, code);
        final List<int[]> safe = new ArrayList<>();
        for (final int[] statement : statements) {
            if (shape.isSelfContained(statement[0], statement[1])) {
                safe.add(statement);
            }
        }
        if (safe.size() > MAX_GUARDED) {
            safe.removeIf(statement -> !touchesGame(code, statement[0], statement[1]));
            if (safe.size() > MAX_GUARDED) {
                safe.subList(MAX_GUARDED, safe.size()).clear();
            }
        }
        if (safe.isEmpty()) {
            return null;
        }
        final String owner = node.name.replace('/', '.');
        for (final int[] statement : safe) {
            wrap(clinit, code[statement[0]], code[statement[1]], owner, ((FieldInsnNode) code[statement[1]]).name);
        }
        clinit.maxStack = Math.max(clinit.maxStack, 3);
        try {
            new Analyzer<>(new BasicVerifier()).analyze(node.name, clinit);
        } catch (final AnalyzerException e) {
            return null;
        }
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static List<int[]> statements(final AbstractInsnNode[] code, final Frame<BasicValue>[] frames) {
        final List<int[]> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < code.length; i++) {
            if (code[i].getOpcode() != Opcodes.PUTSTATIC || frames[i] == null) {
                continue;
            }
            final int valueSize = frames[i].getStackSize();
            if (valueSize != 1) {
                start = i + 1;
                continue;
            }
            if (frames[start] != null && frames[start].getStackSize() == 0 && hasRealCode(code, start, i)) {
                out.add(new int[] {start, i});
            }
            start = i + 1;
        }
        return out;
    }

    private boolean touchesGame(final AbstractInsnNode[] code, final int from, final int store) {
        for (int i = from; i < store; i++) {
            final AbstractInsnNode insn = code[i];
            final String owner;
            if (insn instanceof MethodInsnNode call) {
                owner = call.owner;
            } else if (insn instanceof FieldInsnNode field) {
                owner = field.owner;
            } else if (insn instanceof org.objectweb.asm.tree.TypeInsnNode type) {
                owner = type.desc;
            } else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof org.objectweb.asm.Type type
                    && type.getSort() == org.objectweb.asm.Type.OBJECT) {
                owner = type.getInternalName();
            } else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode) {
                return true;
            } else {
                continue;
            }
            if (!owner.startsWith("java/") && !model.isLegacy(owner)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRealCode(final AbstractInsnNode[] code, final int from, final int store) {
        for (int i = from; i < store; i++) {
            final int op = code[i].getOpcode();
            if (op >= 0 && !(code[i] instanceof LdcInsnNode) && !(op >= Opcodes.ACONST_NULL && op <= Opcodes.SIPUSH)) {
                return true;
            }
        }
        return false;
    }

    private static final class Shape {
        private final MethodNode method;
        private final AbstractInsnNode[] code;
        private final Map<AbstractInsnNode, Integer> index = new HashMap<>();
        private final Map<LabelNode, List<Integer>> jumpsTo = new HashMap<>();
        private final Map<Integer, List<Integer>> reads = new HashMap<>();

        Shape(final MethodNode method, final AbstractInsnNode[] code) {
            this.method = method;
            this.code = code;
            for (int i = 0; i < code.length; i++) {
                index.put(code[i], i);
                for (final LabelNode target : targets(code[i])) {
                    jumpsTo.computeIfAbsent(target, k -> new ArrayList<>()).add(i);
                }
                if (code[i] instanceof VarInsnNode var && var.getOpcode() >= Opcodes.ILOAD && var.getOpcode() <= Opcodes.ALOAD) {
                    reads.computeIfAbsent(var.var, k -> new ArrayList<>()).add(i);
                } else if (code[i] instanceof IincInsnNode iinc) {
                    reads.computeIfAbsent(iinc.var, k -> new ArrayList<>()).add(i);
                }
            }
        }

        private boolean within(final List<Integer> indices, final int from, final int to) {
            if (indices != null) {
                for (final int i : indices) {
                    if (i < from || i > to) {
                        return false;
                    }
                }
            }
            return true;
        }

        private int at(final AbstractInsnNode insn) {
            final Integer i = index.get(insn);
            return i == null ? -1 : i;
        }

        boolean isSelfContained(final int from, final int to) {
            for (int i = from; i <= to; i++) {
                final AbstractInsnNode insn = code[i];
                final int op = insn.getOpcode();
                if (op == Opcodes.RETURN || op == Opcodes.JSR || op == Opcodes.RET) {
                    return false;
                }
                for (final LabelNode target : targets(insn)) {
                    final int t = at(target);
                    if (t < from || t > to) {
                        return false;
                    }
                }
                if (insn instanceof LabelNode label && i != from && !within(jumpsTo.get(label), from, to)) {
                    return false;
                }
                if (insn instanceof VarInsnNode var && op >= Opcodes.ISTORE && op <= Opcodes.ASTORE && !within(reads.get(var.var), from, to)
                        || insn instanceof IincInsnNode iinc && !within(reads.get(iinc.var), from, to)) {
                    return false;
                }
            }
            for (final TryCatchBlockNode block : method.tryCatchBlocks) {
                final int start = at(block.start);
                final int end = at(block.end);
                final int handler = at(block.handler);
                if (start <= to && end >= from || handler >= from && handler <= to) {
                    return false;
                }
            }
            return true;
        }
    }

    private static List<LabelNode> targets(final AbstractInsnNode insn) {
        if (insn instanceof JumpInsnNode jump) {
            return List.of(jump.label);
        }
        if (insn instanceof TableSwitchInsnNode table) {
            final List<LabelNode> out = new ArrayList<>(table.labels);
            out.add(table.dflt);
            return out;
        }
        if (insn instanceof LookupSwitchInsnNode lookup) {
            final List<LabelNode> out = new ArrayList<>(lookup.labels);
            out.add(lookup.dflt);
            return out;
        }
        return List.of();
    }

    private static void wrap(final MethodNode method, final AbstractInsnNode first, final AbstractInsnNode store, final String owner,
            final String field) {
        final LabelNode start = new LabelNode();
        final LabelNode end = new LabelNode();
        final LabelNode handler = new LabelNode();
        final LabelNode after = new LabelNode();
        method.instructions.insertBefore(first, start);
        final InsnList tail = new InsnList();
        tail.add(end);
        tail.add(new JumpInsnNode(Opcodes.GOTO, after));
        tail.add(handler);
        tail.add(new LdcInsnNode(owner));
        tail.add(new LdcInsnNode(field));
        tail.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "staticFailed",
                "(Ljava/lang/Throwable;Ljava/lang/String;Ljava/lang/String;)V", false));
        tail.add(after);
        method.instructions.insert(store, tail);
        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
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
}
