package com.afterburner.loader.forge;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandleInfo;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

final class HiddenLambdas {
    private static final Handle CLASS_DATA_AT = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/MethodHandles", "classDataAt",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;I)Ljava/lang/Object;", false);
    private static final ClassValue<MethodHandle> UNCHECKED = new ClassValue<>() {
        @Override
        protected MethodHandle computeValue(final Class<?> iface) {
            try {
                return uncheckedCast(iface);
            } catch (final ReflectiveOperationException e) {
                throw new IllegalStateException("can't make an unchecked cast to " + iface.getName(), e);
            }
        }
    };

    private HiddenLambdas() {}

    static CallSite callSite(final MethodHandles.Lookup caller, final String name, final MethodType type, final MethodType real,
            final Object[] args, final boolean alt, final @Nullable Predicate<Class<?>> unchecked) throws Throwable {
        final MethodType sam = (MethodType) args[0];
        final MethodHandle impl = (MethodHandle) args[1];
        final Class<?> iface = real.returnType();
        final Map<String, MethodType> methods = new LinkedHashMap<>();
        methods.put(sam.toMethodDescriptorString(), sam);
        final List<Class<?>> interfaces = new ArrayList<>(List.of(iface));
        if (alt && args.length > 3) {
            final int flags = (Integer) args[3];
            int i = 4;
            if ((flags & LambdaMetafactory.FLAG_MARKERS) != 0) {
                final int count = (Integer) args[i++];
                for (int j = 0; j < count; j++) {
                    interfaces.add((Class<?>) args[i++]);
                }
            }
            if ((flags & LambdaMetafactory.FLAG_BRIDGES) != 0) {
                final int count = (Integer) args[i++];
                for (int j = 0; j < count; j++) {
                    final MethodType bridge = (MethodType) args[i++];
                    methods.putIfAbsent(bridge.toMethodDescriptorString(), bridge);
                }
            }
        }
        MethodHandles.Lookup definer;
        try {
            caller.accessClass(iface);
            definer = caller;
        } catch (final IllegalAccessException e) {
            definer = LiveMixinBootstraps.trusted().in(iface);
        }
        final List<Class<?>> reachable = new ArrayList<>();
        for (final Class<?> candidate : interfaces) {
            try {
                definer.accessClass(candidate);
                if (!reachable.contains(candidate)) {
                    reachable.add(candidate);
                }
            } catch (final IllegalAccessException e) {
            }
        }
        final Class<?>[] captured = erase(real.parameterArray());
        final List<MethodType> implemented = List.copyOf(methods.values());
        final MethodHandle adapted = unchecked == null ? impl : unchecked(impl, unchecked);
        final List<MethodHandle> targets = new ArrayList<>();
        for (final MethodType method : implemented) {
            targets.add(adapted.asType(invokeType(captured, method)));
        }
        final byte[] bytes = generate(definer.lookupClass(), name, reachable, captured, implemented);
        final MethodHandles.Lookup made = definer.defineHiddenClassWithClassData(bytes, List.copyOf(targets), true);
        final MethodHandle constructor = made.findConstructor(made.lookupClass(), MethodType.methodType(void.class, captured));
        if (captured.length == 0) {
            final Object instance = constructor.invoke();
            return new ConstantCallSite(MethodHandles.constant(Object.class, instance).asType(type));
        }
        return new ConstantCallSite(constructor.asType(type));
    }

    private static MethodHandle unchecked(final MethodHandle impl, final Predicate<Class<?>> unchecked) {
        MethodHandle target = impl;
        MethodHandleInfo info = null;
        try {
            info = LiveMixinBootstraps.trusted().revealDirect(impl);
        } catch (final RuntimeException e) {
        }
        if (info != null && info.getReferenceKind() == MethodHandleInfo.REF_invokeInterface && unchecked.test(info.getDeclaringClass())) {
            target = LiveMixinBootstraps.interfaceCall(info.getDeclaringClass(), info.getName(),
                    info.getMethodType().insertParameterTypes(0, Object.class));
        }
        final MethodType type = target.type();
        for (int i = 0; i < type.parameterCount(); i++) {
            if (unchecked.test(type.parameterType(i))) {
                target = MethodHandles.filterArguments(target, i, UNCHECKED.get(type.parameterType(i)));
            }
        }
        return target;
    }

    private static MethodHandle uncheckedCast(final Class<?> iface) throws ReflectiveOperationException {
        final String pkg = iface.getPackageName().replace('.', '/');
        final String className = (pkg.isEmpty() ? "" : pkg + "/") + "AfterburnerUncheckedCast";
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, className, null, "java/lang/Object", null);
        final MethodVisitor method = writer.visitMethod(Opcodes.ACC_STATIC, "cast", "(Ljava/lang/Object;)" + Type.getDescriptor(iface), null,
                null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitInsn(Opcodes.ARETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        writer.visitEnd();
        final MethodHandles.Lookup made = LiveMixinBootstraps.trusted().in(iface).defineHiddenClass(writer.toByteArray(), true);
        return made.findStatic(made.lookupClass(), "cast", MethodType.methodType(iface, Object.class));
    }

    private static MethodType invokeType(final Class<?>[] captured, final MethodType method) {
        final List<Class<?>> parameters = new ArrayList<>(List.of(captured));
        parameters.addAll(List.of(erase(method.parameterArray())));
        return MethodType.methodType(method.returnType(), parameters);
    }

    private static Class<?>[] erase(final Class<?>[] types) {
        final Class<?>[] erased = new Class<?>[types.length];
        for (int i = 0; i < types.length; i++) {
            erased[i] = types[i].isPrimitive() ? types[i] : Object.class;
        }
        return erased;
    }

    private static byte[] generate(final Class<?> host, final String name, final List<Class<?>> interfaces, final Class<?>[] captured,
            final List<MethodType> methods) {
        final String pkg = host.getPackageName().replace('.', '/');
        final String className = (pkg.isEmpty() ? "" : pkg + "/") + "AfterburnerLambda";
        final ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V17, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, className, null, "java/lang/Object",
                interfaces.stream().map(Type::getInternalName).toArray(String[]::new));
        for (int i = 0; i < captured.length; i++) {
            writer.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "c" + i, Type.getDescriptor(captured[i]), null, null).visitEnd();
        }
        MethodVisitor method = writer.visitMethod(0, "<init>", MethodType.methodType(void.class, captured).toMethodDescriptorString(), null,
                null);
        method.visitCode();
        method.visitVarInsn(Opcodes.ALOAD, 0);
        method.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        int slot = 1;
        for (int i = 0; i < captured.length; i++) {
            final Type field = Type.getType(captured[i]);
            method.visitVarInsn(Opcodes.ALOAD, 0);
            method.visitVarInsn(field.getOpcode(Opcodes.ILOAD), slot);
            method.visitFieldInsn(Opcodes.PUTFIELD, className, "c" + i, field.getDescriptor());
            slot += field.getSize();
        }
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 0);
        method.visitEnd();
        for (int m = 0; m < methods.size(); m++) {
            final MethodType implementedType = methods.get(m);
            method = writer.visitMethod(Opcodes.ACC_PUBLIC, name, implementedType.toMethodDescriptorString(), null, null);
            method.visitCode();
            method.visitLdcInsn(new ConstantDynamic("_", "Ljava/lang/invoke/MethodHandle;", CLASS_DATA_AT, m));
            for (int i = 0; i < captured.length; i++) {
                method.visitVarInsn(Opcodes.ALOAD, 0);
                method.visitFieldInsn(Opcodes.GETFIELD, className, "c" + i, Type.getDescriptor(captured[i]));
            }
            slot = 1;
            for (final Class<?> parameter : implementedType.parameterArray()) {
                final Type type = Type.getType(parameter);
                method.visitVarInsn(type.getOpcode(Opcodes.ILOAD), slot);
                slot += type.getSize();
            }
            method.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "java/lang/invoke/MethodHandle", "invokeExact",
                    invokeType(captured, implementedType).toMethodDescriptorString(), false);
            method.visitInsn(Type.getType(implementedType.returnType()).getOpcode(Opcodes.IRETURN));
            method.visitMaxs(0, 0);
            method.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
