package com.afterburner.loader.legacy;

import java.util.HashMap;
import java.util.Map;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

final class LegacyButtons {
    private static final String ABSTRACT_BUTTON = "net/minecraft/client/gui/components/AbstractButton";
    private static final String HOOK = "com/afterburner/loader/legacy/runtime/LegacyButtonHooks";
    private static final String GRAPHICS = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;";
    private static final String DRAW = "(" + GRAPHICS + "IIF)V";
    private static final String STRING = "(" + GRAPHICS + "Lnet/minecraft/client/gui/Font;I)V";
    private static final String CONTENTS = "extractContents";
    private static final String PLAIN = "legacy$plainButton";

    private final ClassModel model;
    private final LegacyReport.Mod mod;
    private final Map<String, ClassNode> headers = new HashMap<>();

    LegacyButtons(final ClassModel model, final LegacyReport.Mod mod) {
        this.model = model;
        this.mod = mod;
    }

    void apply(final Map<String, byte[]> entries) {
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            final String path = entry.getKey();
            final byte[] bytes = entry.getValue();
            if (bytes == null || !LegacyJar.isClass(path)) {
                continue;
            }
            try {
                final byte[] out = patch(entries, bytes);
                if (out != null) {
                    entry.setValue(out);
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not let the button in " + path + " draw on 26.3: " + e);
            }
        }
    }

    private byte[] patch(final Map<String, byte[]> entries, final byte[] bytes) {
        final ClassReader reader = new ClassReader(bytes);
        if ((reader.getAccess() & Opcodes.ACC_INTERFACE) != 0 || !isButton(entries, reader.getSuperName())) {
            return null;
        }
        final ClassNode node = new ClassNode();
        reader.accept(node, 0);
        final String widget = declared(node, "renderWidget", DRAW) ? "renderWidget"
                : declared(node, "legacy$extractWidgetRenderState", DRAW) ? "legacy$extractWidgetRenderState" : null;
        final boolean string = declared(node, "renderString", STRING);
        final boolean plainOnly = widget == null && !string;
        if (declared(node, CONTENTS, DRAW) || plainOnly && !contentsAbstract(entries, node.superName)) {
            return null;
        }
        boolean changed = rewriteSuperDraws(entries, node);
        if (widget != null || string || plainOnly) {
            node.methods.add(contents(node, widget, string));
            changed = true;
        }
        if (changed && !declared(node, PLAIN, DRAW)) {
            node.methods.add(plain(node));
        }
        if (!changed) {
            return null;
        }
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static MethodNode contents(final ClassNode node, final String widget, final boolean string) {
        final MethodNode method = new MethodNode(Opcodes.ACC_PROTECTED, CONTENTS, DRAW, null, null);
        final InsnList code = method.instructions;
        final LabelNode plain = new LabelNode();
        if (widget == null && !string) {
            code.add(callPlain(node));
            code.add(new InsnNode(Opcodes.RETURN));
            return method;
        }
        if (string) {
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "extractDefaultSprite", "(" + GRAPHICS + ")V", false));
        }
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "broken", "(Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFNE, plain));
        final LabelNode start = new LabelNode();
        final LabelNode end = new LabelNode();
        final LabelNode handler = new LabelNode();
        code.add(start);
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        if (widget != null) {
            code.add(new VarInsnNode(Opcodes.ILOAD, 2));
            code.add(new VarInsnNode(Opcodes.ILOAD, 3));
            code.add(new VarInsnNode(Opcodes.FLOAD, 4));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, widget, DRAW, false));
        } else {
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "font", "()Lnet/minecraft/client/gui/Font;", false));
            code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "labelColor", "(Ljava/lang/Object;)I", false));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "renderString", STRING, false));
        }
        code.add(end);
        code.add(new InsnNode(Opcodes.RETURN));
        code.add(handler);
        code.add(new VarInsnNode(Opcodes.ASTORE, 5));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 5));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "failed", "(Ljava/lang/Object;Ljava/lang/Throwable;)V", false));
        code.add(plain);
        if (string) {
            code.add(label(node));
        } else {
            code.add(callPlain(node));
        }
        code.add(new InsnNode(Opcodes.RETURN));
        method.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler, "java/lang/Throwable"));
        return method;
    }

    private static MethodNode plain(final ClassNode node) {
        final MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE, PLAIN, DRAW, null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "extractDefaultSprite", "(" + GRAPHICS + ")V", false));
        method.instructions.add(label(node));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private static InsnList label(final ClassNode node) {
        final InsnList code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new FieldInsnNode(Opcodes.GETSTATIC, "net/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects", "NONE",
                "Lnet/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects;"));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/client/gui/GuiGraphicsExtractor", "textRendererForWidget",
                "(Lnet/minecraft/client/gui/components/AbstractWidget;Lnet/minecraft/client/gui/GuiGraphicsExtractor$HoveredTextEffects;)"
                        + "Lnet/minecraft/client/gui/ActiveTextCollector;", false));
        code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "extractDefaultLabel", "(Lnet/minecraft/client/gui/ActiveTextCollector;)V", false));
        return code;
    }

    private static InsnList callPlain(final ClassNode node) {
        final InsnList code = new InsnList();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new VarInsnNode(Opcodes.ILOAD, 2));
        code.add(new VarInsnNode(Opcodes.ILOAD, 3));
        code.add(new VarInsnNode(Opcodes.FLOAD, 4));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, PLAIN, DRAW, false));
        return code;
    }

    private boolean rewriteSuperDraws(final Map<String, byte[]> entries, final ClassNode node) {
        boolean changed = false;
        for (final MethodNode method : node.methods) {
            for (final AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKESPECIAL || !(insn instanceof MethodInsnNode call)
                        || !"extractWidgetRenderState".equals(call.name) || !DRAW.equals(call.desc) || call.owner.equals(node.name)) {
                    continue;
                }
                final String legacy = legacyDrawer(entries, call.owner);
                if (legacy != null) {
                    call.owner = legacy;
                    call.name = declaredIn(entries, legacy, "renderWidget") ? "renderWidget" : "legacy$extractWidgetRenderState";
                } else {
                    call.owner = node.name;
                    call.name = PLAIN;
                }
                changed = true;
            }
        }
        return changed;
    }

    private String legacyDrawer(final Map<String, byte[]> entries, final String owner) {
        for (String type = owner; type != null; ) {
            final ClassNode header = header(entries, type);
            if (header == null) {
                return null;
            }
            if (declared(header, "renderWidget", DRAW) || declared(header, "legacy$extractWidgetRenderState", DRAW)) {
                return type;
            }
            type = header.superName;
        }
        return null;
    }

    private boolean declaredIn(final Map<String, byte[]> entries, final String type, final String name) {
        final ClassNode header = header(entries, type);
        return header != null && declared(header, name, DRAW);
    }

    private boolean isButton(final Map<String, byte[]> entries, final String type) {
        for (String current = type; current != null; ) {
            if (ABSTRACT_BUTTON.equals(current)) {
                return true;
            }
            final ClassNode header = header(entries, current);
            if (header != null) {
                current = header.superName;
                continue;
            }
            final ClassModel.Info info = model.info(current);
            current = info == null ? null : info.superName();
        }
        return false;
    }

    private boolean contentsAbstract(final Map<String, byte[]> entries, final String type) {
        for (String current = type; current != null; ) {
            if (header(entries, current) != null) {
                return false;
            }
            final ClassModel.Info info = model.info(current);
            if (info == null) {
                return false;
            }
            final Integer access = info.methods().get(CONTENTS + " " + DRAW);
            if (access != null) {
                return (access & Opcodes.ACC_ABSTRACT) != 0;
            }
            current = info.superName();
        }
        return false;
    }

    private ClassNode header(final Map<String, byte[]> entries, final String type) {
        if (headers.containsKey(type)) {
            return headers.get(type);
        }
        final byte[] bytes = entries.get(type + ".class");
        ClassNode header = null;
        if (bytes != null) {
            header = new ClassNode();
            new ClassReader(bytes).accept(header, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        headers.put(type, header);
        return header;
    }

    private static boolean declared(final ClassNode node, final String name, final String desc) {
        for (final MethodNode method : node.methods) {
            if (name.equals(method.name) && desc.equals(method.desc) && (method.access & Opcodes.ACC_STATIC) == 0) {
                return true;
            }
        }
        return false;
    }
}
