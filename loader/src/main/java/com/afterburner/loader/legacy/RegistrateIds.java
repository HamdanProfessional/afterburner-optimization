package com.afterburner.loader.legacy;

import java.util.Map;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

final class RegistrateIds {
    private static final String SUFFIX = "/AbstractRegistrate$Registration";
    private static final String HOOK = "com/afterburner/loader/legacy/runtime/LegacyHooks";
    private static final String KEY = "Lnet/minecraft/resources/ResourceKey;";
    private static final String ID = "Lnet/minecraft/resources/Identifier;";

    private final ClassModel model;
    private final LegacyReport.Mod mod;

    RegistrateIds(final ClassModel model, final LegacyReport.Mod mod) {
        this.model = model;
        this.mod = mod;
    }

    void apply(final Map<String, byte[]> entries) {
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            final String path = entry.getKey();
            if (!path.endsWith(SUFFIX + ".class")) {
                continue;
            }
            try {
                final byte[] out = patch(entry.getValue());
                if (out != null) {
                    entry.setValue(out);
                } else {
                    mod.problems.add(path + ": Registrate's register method has a shape the id hook doesn't know; its blocks and items may lack their id");
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not give Registrate's entries their ids in " + path + ": " + e);
            }
        }
    }

    private byte[] patch(final byte[] bytes) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if (!hasField(node, "type", KEY) || !hasField(node, "name", ID)) {
            return null;
        }
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            if (!"register".equals(method.name) || !method.desc.endsWith("RegisterEvent;)V")) {
                continue;
            }
            boolean hooked = false;
            for (final AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && insn instanceof MethodInsnNode call && "get".equals(call.name)
                        && "()Ljava/lang/Object;".equals(call.desc) && readsCreator(node, call.getPrevious())) {
                    final InsnList hook = new InsnList();
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "type", KEY));
                    hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    hook.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "name", ID));
                    hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "makeEntry",
                            "(Ljava/util/function/Supplier;" + KEY + ID + ")Ljava/lang/Object;", false));
                    method.instructions.insertBefore(call, hook);
                    method.instructions.remove(call);
                    hooked = true;
                }
            }
            if (hooked) {
                guard(node, method);
                changed = true;
            }
        }
        if (!changed) {
            return null;
        }
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void guard(final ClassNode node, final MethodNode method) {
        final LabelNode start = new LabelNode();
        final LabelNode end = new LabelNode();
        final LabelNode handler = new LabelNode();
        method.instructions.insert(start);
        method.instructions.add(end);
        method.instructions.add(handler);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "name", ID));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "registrateEntryFailed", "(Ljava/lang/Throwable;" + ID + ")V", false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
    }

    private static boolean readsCreator(final ClassNode node, final AbstractInsnNode previous) {
        return previous instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETFIELD && node.name.equals(field.owner)
                && "creator".equals(field.name);
    }

    private static boolean hasField(final ClassNode node, final String name, final String desc) {
        for (final FieldNode field : node.fields) {
            if (name.equals(field.name) && desc.equals(field.desc)) {
                return true;
            }
        }
        return false;
    }
}
