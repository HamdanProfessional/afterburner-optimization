package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class DistCleaner {
    private static final Set<String> ONLY_IN = Set.of("Lnet/neoforged/api/distmarker/OnlyIn;",
            "Lnet/minecraftforge/api/distmarker/OnlyIn;");
    private static final Set<String> ONLY_INS = Set.of("Lnet/neoforged/api/distmarker/OnlyIns;",
            "Lnet/minecraftforge/api/distmarker/OnlyIns;");

    private DistCleaner() {
    }

    public static byte[] strip(final byte[] bytes, final String otherSide) {
        if (!mentionsOnlyIn(bytes)) {
            return bytes;
        }
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        if (node.interfaces != null) {
            for (final AnnotationNode annotation : unpack(node.visibleAnnotations)) {
                final Type removed = (Type) value(annotation, "_interface");
                if (removed != null && otherSide.equals(dist(annotation))) {
                    changed |= node.interfaces.remove(removed.getInternalName());
                }
            }
        }
        for (final Iterator<FieldNode> fields = node.fields.iterator(); fields.hasNext(); ) {
            if (forSide(fields.next().visibleAnnotations, otherSide)) {
                fields.remove();
                changed = true;
            }
        }
        List<Handle> lambdas = new ArrayList<>();
        for (final Iterator<MethodNode> methods = node.methods.iterator(); methods.hasNext(); ) {
            final MethodNode method = methods.next();
            if (forSide(method.visibleAnnotations, otherSide)) {
                methods.remove();
                lambdas(method, node.name, lambdas);
                changed = true;
            }
        }
        while (!lambdas.isEmpty()) {
            final Set<String> wanted = new HashSet<>();
            for (final Handle handle : lambdas) {
                wanted.add(handle.getName() + handle.getDesc());
            }
            lambdas = new ArrayList<>();
            for (final Iterator<MethodNode> methods = node.methods.iterator(); methods.hasNext(); ) {
                final MethodNode method = methods.next();
                if ((method.access & Opcodes.ACC_SYNTHETIC) != 0 && wanted.contains(method.name + method.desc)
                        && !usedElsewhere(node, method)) {
                    methods.remove();
                    lambdas(method, node.name, lambdas);
                }
            }
        }
        if (!changed) {
            return bytes;
        }
        final ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean mentionsOnlyIn(final byte[] bytes) {
        final byte[] needle = "api/distmarker/OnlyIn".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i + needle.length <= bytes.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static boolean forSide(final List<AnnotationNode> annotations, final String otherSide) {
        for (final AnnotationNode annotation : unpack(annotations)) {
            if (value(annotation, "_interface") == null && otherSide.equals(dist(annotation))) {
                return true;
            }
        }
        return false;
    }

    private static List<AnnotationNode> unpack(final List<AnnotationNode> annotations) {
        final List<AnnotationNode> out = new ArrayList<>();
        if (annotations == null) {
            return out;
        }
        for (final AnnotationNode annotation : annotations) {
            if (ONLY_IN.contains(annotation.desc)) {
                out.add(annotation);
            } else if (ONLY_INS.contains(annotation.desc) && value(annotation, "value") instanceof List<?> inner) {
                for (final Object each : inner) {
                    if (each instanceof AnnotationNode node && ONLY_IN.contains(node.desc)) {
                        out.add(node);
                    }
                }
            }
        }
        return out;
    }

    private static Object value(final AnnotationNode annotation, final String name) {
        if (annotation.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (name.equals(annotation.values.get(i))) {
                return annotation.values.get(i + 1);
            }
        }
        return null;
    }

    private static String dist(final AnnotationNode annotation) {
        return value(annotation, "value") instanceof String[] constant && constant.length == 2 ? constant[1] : null;
    }

    private static void lambdas(final MethodNode method, final String owner, final List<Handle> out) {
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof InvokeDynamicInsnNode indy) {
                for (final Object arg : indy.bsmArgs) {
                    if (arg instanceof Handle handle && handle.getOwner().equals(owner)) {
                        out.add(handle);
                    }
                }
            }
        }
    }

    private static boolean usedElsewhere(final ClassNode node, final MethodNode body) {
        for (final MethodNode method : node.methods) {
            if (method == body) {
                continue;
            }
            for (final AbstractInsnNode insn : method.instructions) {
                if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (final Object arg : indy.bsmArgs) {
                        if (arg instanceof Handle handle && handle.getOwner().equals(node.name)
                                && handle.getName().equals(body.name) && handle.getDesc().equals(body.desc)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }
}
