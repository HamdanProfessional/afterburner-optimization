package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

final class Subscribers {
    static final String ANNOTATION = "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;";

    private Subscribers() {
    }

    static void find(final byte[] classBytes, final StringBuilder out) {
        final String[] name = new String[1];
        new ClassReader(classBytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(final int version, final int access, final String className, final String signature, final String superName,
                    final String[] interfaces) {
                name[0] = className;
            }

            @Override
            public AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                if (!ANNOTATION.equals(descriptor)) {
                    return null;
                }
                final String[] bus = {"FORGE"};
                final String[] modId = {""};
                final List<String> dists = new ArrayList<>();
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visit(final String key, final Object value) {
                        if ("modid".equals(key)) {
                            modId[0] = String.valueOf(value);
                        }
                    }

                    @Override
                    public void visitEnum(final String key, final String desc, final String value) {
                        if ("bus".equals(key)) {
                            bus[0] = value;
                        }
                    }

                    @Override
                    public AnnotationVisitor visitArray(final String key) {
                        if (!"value".equals(key)) {
                            return null;
                        }
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitEnum(final String k, final String desc, final String value) {
                                dists.add(value);
                            }
                        };
                    }

                    @Override
                    public void visitEnd() {
                        final String sides = dists.isEmpty() ? "CS"
                                : (dists.contains("CLIENT") ? "C" : "") + (dists.contains("DEDICATED_SERVER") ? "S" : "");
                        out.append(name[0].replace('/', '.')).append(',').append(bus[0]).append(',').append(modId[0]).append(',')
                                .append(sides).append(';');
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }
}
