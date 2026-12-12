package com.afterburner.loader.legacy;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

final class ApiCheck {
    private final ClassModel model;
    private final Rules rules;
    private final LegacyReport.Mod mod;

    ApiCheck(final ClassModel model, final LegacyReport.Mod mod, final Rules rules) {
        this.rules = rules;
        this.model = model;
        this.mod = mod;
    }

    private record Shape(String name, int access, Map<String, Integer> methods, boolean mixin, Set<String> interfaces) {
    }

    void scan(final Map<String, byte[]> entries) {
        final Map<String, Shape> shapes = new HashMap<>();
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (LegacyJar.isClass(entry.getKey()) && !entry.getKey().endsWith("module-info.class")) {
                try {
                    scanClass(entry.getValue());
                    final Shape shape = shape(entry.getValue());
                    if (shape != null) {
                        shapes.put(shape.name(), shape);
                    }
                } catch (final RuntimeException e) {
                    mod.problems.add("could not check " + entry.getKey() + ": " + e);
                }
            }
        }
        for (final Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (LegacyJar.isNestedJar(entry.getKey())) {
                nestedShapes(entry.getValue(), shapes);
            }
        }
        for (final Shape shape : shapes.values()) {
            try {
                scanAbstract(shape, shapes);
            } catch (final RuntimeException e) {
                mod.problems.add("could not check the abstract methods of " + shape.name().replace('/', '.') + ": " + e);
            }
        }
    }

    private void nestedShapes(final byte[] jar, final Map<String, Shape> shapes) {
        try {
            for (final Map.Entry<String, byte[]> entry : LegacyJar.read(jar).entrySet()) {
                if (LegacyJar.isClass(entry.getKey()) && !entry.getKey().endsWith("module-info.class")) {
                    final Shape shape = shape(entry.getValue());
                    if (shape != null) {
                        shapes.put(shape.name(), shape);
                    }
                } else if (LegacyJar.isNestedJar(entry.getKey())) {
                    nestedShapes(entry.getValue(), shapes);
                }
            }
        } catch (final IOException e) {
            mod.problems.add("could not check a nested jar: " + e);
        }
    }

    private static Shape shape(final byte[] bytes) {
        final String[] name = new String[1];
        final int[] access = new int[1];
        final Map<String, Integer> methods = new HashMap<>();
        final boolean[] mixin = {false};
        final Set<String> interfaces = new HashSet<>();
        try {
            new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(final int version, final int acc, final String className, final String signature,
                        final String parent, final String[] itfs) {
                    name[0] = className;
                    access[0] = acc;
                    if (itfs != null) {
                        interfaces.addAll(java.util.Arrays.asList(itfs));
                    }
                }

                @Override
                public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                    if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(descriptor)) {
                        mixin[0] = true;
                    }
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(final int acc, final String methodName, final String descriptor, final String signature,
                        final String[] exceptions) {
                    methods.put(methodName + " " + descriptor, acc);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        } catch (final RuntimeException e) {
            return null;
        }
        return name[0] == null ? null : new Shape(name[0], access[0], Map.copyOf(methods), mixin[0], Set.copyOf(interfaces));
    }

    private static final boolean ABSTRACT_NAMES = Boolean.getBoolean("afterburner.legacy.abstractNames");

    private void scanAbstract(final Shape self, final Map<String, Shape> shapes) {
        if ((self.access() & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) != 0 || self.mixin()) {
            return;
        }
        final Set<String> reported = new HashSet<>();
        for (final String type : model.supertypes(self.name())) {
            if (type.equals(self.name())) {
                continue;
            }
            final ClassModel.Info info = model.info(type);
            if (info == null || !isGameName(type) || adapted(self, type, shapes)) {
                continue;
            }
            for (final Map.Entry<String, Integer> entry : info.methods().entrySet()) {
                final int access = entry.getValue();
                if ((access & Opcodes.ACC_ABSTRACT) == 0 || (access & Opcodes.ACC_STATIC) != 0) {
                    continue;
                }
                final String key = entry.getKey();
                if (!reported.add(key) || implemented(self, key, shapes)) {
                    continue;
                }
                final int space = key.indexOf(' ');
                mod.abstractCallbacks.merge("abstract " + type.replace('/', '.') + "." + key.substring(0, space)
                        + pretty(key.substring(space + 1)) + " not implemented by a 1.21 class"
                        + (ABSTRACT_NAMES ? " (" + self.name().replace('/', '.') + ")" : ""), 1, Integer::sum);
            }
        }
    }

    private boolean adapted(final Shape self, final String iface, final Map<String, Shape> shapes) {
        final java.util.Collection<String> adapters = rules.lambdaAdapters(iface).values();
        if (adapters.isEmpty()) {
            return false;
        }
        for (final String type : model.supertypes(self.name())) {
            final Shape translated = type.equals(self.name()) ? self : shapes.get(type);
            if (translated != null && translated.interfaces().stream().anyMatch(adapters::contains)) {
                return true;
            }
        }
        return false;
    }

    private boolean implemented(final Shape self, final String key, final Map<String, Shape> shapes) {
        if (hasImplementation(self.methods(), key)) {
            return true;
        }
        for (final String type : model.supertypes(self.name())) {
            if (type.equals(self.name())) {
                continue;
            }
            final Shape translated = shapes.get(type);
            final ClassModel.Info info = translated == null ? model.info(type) : null;
            final Map<String, Integer> methods = translated != null ? translated.methods() : info == null ? Map.of() : info.methods();
            if (hasImplementation(methods, key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasImplementation(final Map<String, Integer> methods, final String key) {
        final Integer access = methods.get(key);
        return access != null && (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0;
    }

    private void missing(final String what) {
        mod.missing.merge(what, 1, Integer::sum);
    }

    static boolean isGapOwner(final String internalName) {
        if (isGameName(internalName)) {
            return true;
        }
        return internalName.startsWith("com/afterburner/loader/legacy/runtime/")
                && !internalName.equals("com/afterburner/loader/legacy/runtime/LegacyRemovedEvent");
    }

    static boolean isGameName(final String internalName) {
        return internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/")
                || internalName.startsWith("net/minecraftforge/") && !internalName.startsWith("net/minecraftforge/eventbus/api/")
                        && !internalName.startsWith("net/minecraftforge/fml/common/Mod");
    }

    private void scanClass(final byte[] bytes) {
        final Set<String> seen = new HashSet<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            private String name;
            private boolean mixin;

            @Override
            public void visit(final int version, final int access, final String name, final String signature, final String superName,
                    final String[] interfaces) {
                this.name = name;
                if (superName != null && isGameName(superName)) {
                    final ClassModel.Info info = model.info(superName);
                    if (info == null) {
                        mod.brokenClasses.add(name.replace('/', '.') + " extends " + superName.replace('/', '.'));
                    } else if (info.isInterface()) {
                        mod.brokenClasses.add(name.replace('/', '.') + " extends " + superName.replace('/', '.') + ", an interface in 26.3");
                    }
                }
                if (interfaces != null) {
                    for (final String itf : interfaces) {
                        if (!isGameName(itf)) {
                            continue;
                        }
                        final ClassModel.Info info = model.info(itf);
                        if (info == null) {
                            mod.brokenClasses.add(name.replace('/', '.') + " implements " + itf.replace('/', '.'));
                        } else if (!info.isInterface()) {
                            mod.brokenClasses.add(name.replace('/', '.') + " implements " + itf.replace('/', '.') + ", a class in 26.3");
                        }
                    }
                }
            }

            @Override
            public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
                if ("Lorg/spongepowered/asm/mixin/Mixin;".equals(descriptor)) {
                    mixin = true;
                }
                return null;
            }

            @Override
            public FieldVisitor visitField(final int access, final String fieldName, final String descriptor, final String signature,
                    final Object value) {
                type(Type.getType(descriptor));
                return null;
            }

            @Override
            public MethodVisitor visitMethod(final int access, final String methodName, final String descriptor, final String signature,
                    final String[] exceptions) {
                if (mixin) {
                    return null;
                }
                for (final Type arg : Type.getArgumentTypes(descriptor)) {
                    type(arg);
                }
                type(Type.getReturnType(descriptor));
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(final int opcode, final String owner, final String member, final String desc, final boolean itf) {
                        method(owner, member, desc, opcode == Opcodes.INVOKESTATIC);
                    }

                    @Override
                    public void visitFieldInsn(final int opcode, final String owner, final String member, final String desc) {
                        field(owner, member, desc, opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC);
                    }

                    @Override
                    public void visitTypeInsn(final int opcode, final String type) {
                        type(Type.getObjectType(type));
                    }

                    @Override
                    public void visitLdcInsn(final Object value) {
                        if (value instanceof Type t && t.getSort() != Type.METHOD) {
                            type(t);
                        }
                    }

                    @Override
                    public void visitInvokeDynamicInsn(final String n, final String d, final Handle bsm, final Object... args) {
                        for (final Object arg : args) {
                            if (arg instanceof Handle handle && handle.getTag() >= Opcodes.H_INVOKEVIRTUAL) {
                                method(handle.getOwner(), handle.getName(), handle.getDesc(), handle.getTag() == Opcodes.H_INVOKESTATIC);
                            }
                        }
                    }
                };
            }

            private void method(final String owner, final String member, final String desc, final boolean staticCall) {
                if (owner.startsWith("[") || !isGapOwner(owner)) {
                    return;
                }
                if (model.info(owner) == null) {
                    missing("class " + owner.replace('/', '.'));
                    return;
                }
                final ClassModel.Lookup lookup = model.method(owner, member, desc);
                if (lookup.missing()) {
                    missing("method " + owner.replace('/', '.') + "." + member + pretty(desc));
                } else if (lookup.found()) {
                    final Integer access = LegacyOpened.method(lookup.owner().name(), member, desc, lookup.owner().methods().get(member + " " + desc));
                    if (access != null && lookup.owner().game()) {
                        final String problem = accessProblem(lookup.owner().name(), access, "method", member + pretty(desc));
                        if (problem != null) {
                            missing(problem);
                        } else if (!"<init>".equals(member) && staticCall != ((access & Opcodes.ACC_STATIC) != 0)) {
                            missing((staticCall ? "now an instance method " : "now a static method ") + lookup.owner().name().replace('/', '.')
                                    + "." + member + pretty(desc));
                        }
                    }
                }
            }

            private void field(final String owner, final String member, final String desc, final boolean staticAccess) {
                if (member.startsWith("legacy$")) {
                    return;
                }
                if (!isGapOwner(owner)) {
                    return;
                }
                if (model.info(owner) == null) {
                    missing("class " + owner.replace('/', '.'));
                    return;
                }
                final ClassModel.Lookup lookup = model.field(owner, member, desc);
                if (lookup.missing()) {
                    missing("field " + owner.replace('/', '.') + "." + member + " : " + Type.getType(desc).getClassName());
                } else if (lookup.found()) {
                    final Integer access = LegacyOpened.field(lookup.owner().name(), member, lookup.owner().fields().get(member + " " + desc));
                    if (access != null && lookup.owner().game()) {
                        final String problem = accessProblem(lookup.owner().name(), access, "field",
                                member + " : " + Type.getType(desc).getClassName());
                        if (problem != null) {
                            missing(problem);
                        } else if (staticAccess != ((access & Opcodes.ACC_STATIC) != 0)) {
                            missing((staticAccess ? "now an instance field " : "now a static field ") + lookup.owner().name().replace('/', '.')
                                    + "." + member + " : " + Type.getType(desc).getClassName());
                        }
                    }
                }
            }

            private String accessProblem(final String declaring, final int access, final String kind, final String member) {
                if (declaring.equals(name) || (access & Opcodes.ACC_PUBLIC) != 0) {
                    return null;
                }
                if ((access & Opcodes.ACC_PRIVATE) == 0) {
                    if (samePackage(declaring, name)) {
                        return null;
                    }
                    if ((access & Opcodes.ACC_PROTECTED) != 0 && model.isAssignable(declaring, name)) {
                        return null;
                    }
                }
                final String label = (access & Opcodes.ACC_PRIVATE) != 0 ? "private"
                        : (access & Opcodes.ACC_PROTECTED) != 0 ? "protected" : "package-private";
                return label + " " + kind + " " + declaring.replace('/', '.') + "." + member;
            }

            private void type(final Type type) {
                Type t = type;
                while (t.getSort() == Type.ARRAY) {
                    t = t.getElementType();
                }
                if (t.getSort() == Type.OBJECT && isGameName(t.getInternalName()) && model.info(t.getInternalName()) == null) {
                    missing("class " + t.getClassName());
                }
            }

            private void missing(final String what) {
                if (seen.add(what)) {
                    mod.missing.merge(what, 1, Integer::sum);
                }
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private static boolean samePackage(final String a, final String b) {
        return packageOf(a).equals(packageOf(b));
    }

    private static String packageOf(final String internalName) {
        final int slash = internalName.lastIndexOf('/');
        return slash < 0 ? "" : internalName.substring(0, slash);
    }

    private static String pretty(final String desc) {
        final StringBuilder out = new StringBuilder("(");
        final Type[] args = Type.getArgumentTypes(desc);
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                out.append(", ");
            }
            final String name = args[i].getClassName();
            out.append(name.substring(name.lastIndexOf('.') + 1));
        }
        return out.append(')').toString();
    }
}
