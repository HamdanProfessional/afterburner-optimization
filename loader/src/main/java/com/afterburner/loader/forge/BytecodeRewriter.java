package com.afterburner.loader.forge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

final class BytecodeRewriter {
    static final String BOOTSTRAPS = "com/afterburner/loader/forge/LiveMixinBootstraps";
    private static final String LOOKUP = "Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;";
    static final String SYNCHED_DATA = "net/minecraft/network/syncher/SynchedEntityData";
    private static final String LIVE_ENTITY_DATA = "com/afterburner/loader/forge/LiveEntityData";
    private static final Handle COMPANION = bootstrap("companion", "(" + LOOKUP + "Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Handle LAMBDA = bootstrap("lambda", "(" + LOOKUP + "[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;");
    private static final Handle INVOKE_INTERFACE = bootstrap("invokeInterface", "(" + LOOKUP + "Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Handle INSTANCE_OF = bootstrap("instanceOf", "(" + LOOKUP + "Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Handle CHECK_CAST = bootstrap("checkCast", "(" + LOOKUP + "Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Handle HIDDEN = bootstrap("hidden", "(" + LOOKUP + "[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;");
    private static final Handle ADDED_LAMBDA = bootstrap("addedLambda", "(" + LOOKUP + "[Ljava/lang/Object;)Ljava/lang/invoke/CallSite;");
    private static final String LAMBDA_FACTORY = "java/lang/invoke/LambdaMetafactory";
    private static final Handle CLASS_OF = bootstrap("classOf", "(" + LOOKUP + "Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Type OBJECT = Type.getObjectType("java/lang/Object");
    private static final Handle ACCESS = bootstrap("access", "(" + LOOKUP + "ILjava/lang/String;Ljava/lang/String;)Ljava/lang/invoke/CallSite;");
    private static final Handle FIELD_ACCESS = bootstrap("fieldAccess", "(" + LOOKUP + ")Ljava/lang/invoke/CallSite;");
    private static final Set<String> FIELD_CALLS = Set.of("get", "set", "getBoolean", "setBoolean", "getByte", "setByte", "getChar", "setChar",
            "getShort", "setShort", "getInt", "setInt", "getLong", "setLong", "getFloat", "setFloat", "getDouble", "setDouble", "setAccessible",
            "trySetAccessible");
    private static final Set<String> LOOKUP_CALLS = Set.of("unreflectGetter", "unreflectSetter", "findGetter", "findSetter", "findStaticGetter",
            "findStaticSetter");
    private static final Handle VIRTUAL = bootstrap("virtual",
            "(" + LOOKUP + "Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/invoke/CallSite;");

    enum Mode {
        COMPANION,
        TARGET,
        OTHER
    }

    record Moved(String target, String companion, String key, Map<String, String[]> methods, Map<String, Boolean> fields,
            Set<String> privateMethods, boolean targetIsInterface, Set<String> virtualMethods) {
        @Nullable String[] method(final String owner, final String name, final String desc) {
            return owner.equals(target) ? methods.get(name + desc) : null;
        }

        @Nullable Boolean field(final String owner, final String name, final String desc) {
            return owner.equals(target) ? fields.get(name + ":" + desc) : null;
        }
    }

    interface AccessPolicy {
        AccessPolicy NONE = (method, opcode, owner, name, desc) -> false;

        boolean indirect(MethodNode method, int opcode, String owner, String name, String desc);
    }

    private final Mode mode;
    private final String className;
    private final @Nullable Moved self;
    private final Function<String, @Nullable Moved> movedByOwner;
    private final Predicate<String> addedInterface;
    private final AccessPolicy access;
    private final @Nullable Set<AbstractInsnNode> unchanged;
    boolean changed;
    boolean needsFrames;
    private @Nullable Predicate<String> hiddenType;
    private boolean reflection;

    BytecodeRewriter(final Mode mode, final String className, final @Nullable Moved self,
            final Function<String, @Nullable Moved> movedByOwner, final Predicate<String> addedInterface, final AccessPolicy access,
            final @Nullable Set<AbstractInsnNode> unchanged) {
        this.mode = mode;
        this.className = className;
        this.self = self;
        this.movedByOwner = movedByOwner;
        this.addedInterface = addedInterface;
        this.access = access;
        this.unchanged = unchanged;
    }

    private @Nullable Moved movedFor(final String owner) {
        if (self != null && owner.equals(self.target())) {
            return self;
        }
        return movedByOwner.apply(owner);
    }

    private record MovedMethod(Moved moved, String[] target) {}

    private @Nullable MovedMethod movedMethod(final String owner, final String name, final String desc) {
        Moved moved = movedFor(owner);
        String[] target = moved != null ? moved.method(owner, name, desc) : null;
        if (target != null) {
            return new MovedMethod(moved, target);
        }
        if (!LiveMixins.isMovedMethod(name + desc)) {
            return null;
        }
        String current = owner;
        for (int depth = 0; depth < 64; depth++) {
            final ClassInfo info = info(current);
            if (info == null || info.findMethod(name, desc, ClassInfo.INCLUDE_ALL) != null) {
                return null;
            }
            current = info.getSuperName();
            if (current == null || current.startsWith("java/")) {
                return null;
            }
            moved = movedFor(current);
            target = moved != null ? moved.method(current, name, desc) : null;
            if (target != null) {
                return new MovedMethod(moved, target);
            }
        }
        return null;
    }

    private @Nullable Moved movedFieldOwner(final String owner, final String name, final String desc) {
        Moved moved = movedFor(owner);
        if (moved != null && moved.field(owner, name, desc) != null) {
            return moved;
        }
        if (!LiveMixins.isMovedField(name + ":" + desc)) {
            return null;
        }
        String current = owner;
        for (int depth = 0; depth < 64; depth++) {
            final ClassInfo info = info(current);
            if (info == null || info.findField(name, desc, ClassInfo.INCLUDE_ALL) != null) {
                return null;
            }
            current = info.getSuperName();
            if (current == null || current.startsWith("java/")) {
                return null;
            }
            moved = movedFor(current);
            if (moved != null && moved.field(current, name, desc) != null) {
                return moved;
            }
        }
        return null;
    }

    private static @Nullable ClassInfo info(final String name) {
        try {
            return ClassInfo.forName(name);
        } catch (final RuntimeException e) {
            return null;
        }
    }

    private boolean direct(final Moved moved) {
        return mode == Mode.COMPANION && moved == self;
    }

    BytecodeRewriter hiding(final Predicate<String> hidden) {
        this.hiddenType = hidden;
        return this;
    }

    BytecodeRewriter reflection() {
        this.reflection = true;
        return this;
    }

    void rewrite(final MethodNode method) {
        if (method.instructions == null || method.instructions.size() == 0) {
            return;
        }
        for (final AbstractInsnNode insn : method.instructions.toArray()) {
            if (unchanged != null && unchanged.contains(insn)) {
                continue;
            }
            if (insn instanceof MethodInsnNode call) {
                rewriteCall(method, call);
            } else if (insn instanceof FieldInsnNode field) {
                rewriteField(method, field);
            } else if (insn instanceof TypeInsnNode type) {
                rewriteType(method, type);
            } else if (insn instanceof InvokeDynamicInsnNode dynamic) {
                rewriteDynamic(method, dynamic);
            }
        }
        if (hiddenType != null) {
            for (final AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof InvokeDynamicInsnNode dynamic) {
                    hideTypes(method, dynamic);
                } else if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc && ldc.cst instanceof Type type
                        && (type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) && hidden(type)) {
                    replace(method, ldc, new InvokeDynamicInsnNode("classOf", "()Ljava/lang/Class;", CLASS_OF, type.getInternalName()));
                }
            }
        }
    }

    private void hideTypes(final MethodNode method, final InvokeDynamicInsnNode dynamic) {
        final Type[] arguments = Type.getArgumentTypes(dynamic.desc);
        final Type result = Type.getReturnType(dynamic.desc);
        boolean hides = false;
        for (int i = 0; i < arguments.length; i++) {
            if (hidden(arguments[i])) {
                arguments[i] = OBJECT;
                hides = true;
            }
        }
        Type erasedResult = result;
        if (hidden(result)) {
            if (result.getSort() != Type.OBJECT || !isInterface(result.getInternalName())) {
                return;
            }
            erasedResult = OBJECT;
            hides = true;
        }
        final Object[] constants = dynamic.bsmArgs == null ? new Object[0] : dynamic.bsmArgs.clone();
        for (int i = 0; i < constants.length; i++) {
            if (constants[i] instanceof Type type) {
                if (type.getSort() == Type.METHOD && mentionsHidden(type)) {
                    constants[i] = LiveMixinBootstraps.TYPE_MARKER + type.getDescriptor();
                    hides = true;
                } else if ((type.getSort() == Type.OBJECT || type.getSort() == Type.ARRAY) && hidden(type)) {
                    constants[i] = LiveMixinBootstraps.CLASS_MARKER + type.getInternalName();
                    hides = true;
                }
            } else if (constants[i] instanceof Handle handle
                    && (hiddenType.test(handle.getOwner()) || mentionsHidden(Type.getType(handle.getDesc())))) {
                constants[i] = LiveMixinBootstraps.HANDLE_MARKER + handle.getTag() + ":" + handle.getOwner() + ":" + handle.getName() + ":"
                        + handle.getDesc();
                hides = true;
            }
        }
        if (!hides) {
            return;
        }
        final Object[] args = new Object[constants.length + 2];
        args[0] = dynamic.desc;
        args[1] = dynamic.bsm;
        System.arraycopy(constants, 0, args, 2, constants.length);
        replace(method, dynamic, new InvokeDynamicInsnNode(dynamic.name, Type.getMethodDescriptor(erasedResult, arguments), HIDDEN, args));
    }

    private boolean hidden(final Type type) {
        if (hiddenType == null) {
            return false;
        }
        final Type element = type.getSort() == Type.ARRAY ? type.getElementType() : type;
        return element.getSort() == Type.OBJECT && hiddenType.test(element.getInternalName());
    }

    private boolean mentionsHidden(final Type type) {
        if (type.getSort() != Type.METHOD) {
            return hidden(type);
        }
        for (final Type argument : type.getArgumentTypes()) {
            if (hidden(argument)) {
                return true;
            }
        }
        return hidden(type.getReturnType());
    }

    private static boolean isInterface(final String name) {
        final ClassInfo info = info(name);
        return info != null && info.isInterface();
    }

    private void rewriteCall(final MethodNode method, final MethodInsnNode call) {
        if (call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(SYNCHED_DATA) && call.name.equals("defineId")) {
            call.owner = LIVE_ENTITY_DATA;
            changed = true;
            return;
        }
        if (reflection && call.getOpcode() == Opcodes.INVOKEVIRTUAL && rewriteReflection(method, call)) {
            return;
        }
        final MovedMethod found = call.name.startsWith("<") ? null : movedMethod(call.owner, call.name, call.desc);
        if (found != null) {
            final Moved moved = found.moved();
            final String[] target = found.target();
            if ((call.getOpcode() == Opcodes.INVOKEVIRTUAL || call.getOpcode() == Opcodes.INVOKEINTERFACE)
                    && moved.virtualMethods().contains(call.name + call.desc)) {
                replace(method, call, new InvokeDynamicInsnNode(target[0], target[1], VIRTUAL, moved.key(), call.name, call.desc));
            } else if (direct(moved)) {
                replace(method, call, new MethodInsnNode(Opcodes.INVOKESTATIC, moved.companion(), target[0], target[1], false));
            } else {
                replace(method, call, new InvokeDynamicInsnNode(target[0], target[1], COMPANION, moved.key()));
            }
            return;
        }
        if (call.getOpcode() == Opcodes.INVOKEINTERFACE && addedInterface.test(call.owner)) {
            replace(method, call, new InvokeDynamicInsnNode(call.name, "(Ljava/lang/Object;" + call.desc.substring(1), INVOKE_INTERFACE,
                    call.owner));
            return;
        }
        if (mode == Mode.COMPANION && self != null && call.getOpcode() == Opcodes.INVOKESPECIAL && !call.name.equals("<init>")) {
            if (call.owner.equals(self.target()) && self.privateMethods().contains(call.name + call.desc)) {
                call.setOpcode(self.targetIsInterface() ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL);
                call.itf = self.targetIsInterface();
                changed = true;
            } else {
                replace(method, call, accessCall(LiveMixinBootstraps.INVOKE_SPECIAL, call.name,
                        "(L" + self.target() + ";" + call.desc.substring(1), call.owner, self.target()));
            }
            return;
        }
        if (!access.indirect(method, call.getOpcode(), call.owner, call.name, call.desc)) {
            return;
        }
        switch (call.getOpcode()) {
            case Opcodes.INVOKESTATIC -> replace(method, call, accessCall(LiveMixinBootstraps.INVOKE_STATIC, call.name, call.desc, call.owner, ""));
            case Opcodes.INVOKEVIRTUAL -> replace(method, call, accessCall(LiveMixinBootstraps.INVOKE_VIRTUAL, call.name,
                    "(L" + call.owner + ";" + call.desc.substring(1), call.owner, ""));
            case Opcodes.INVOKEINTERFACE -> replace(method, call, accessCall(LiveMixinBootstraps.INVOKE_INTERFACE, call.name,
                    "(L" + call.owner + ";" + call.desc.substring(1), call.owner, ""));
            case Opcodes.INVOKESPECIAL -> {
                if (call.name.equals("<init>")) {
                    rewriteConstructor(method, call);
                } else {
                    replace(method, call, accessCall(LiveMixinBootstraps.INVOKE_SPECIAL, call.name,
                            "(L" + className + ";" + call.desc.substring(1), call.owner, className));
                }
            }
            default -> { }
        }
    }

    private boolean rewriteReflection(final MethodNode method, final MethodInsnNode call) {
        switch (call.owner) {
            case "java/lang/Class" -> {
                if ((call.name.equals("getDeclaredField") || call.name.equals("getField"))
                        && call.desc.equals("(Ljava/lang/String;)Ljava/lang/reflect/Field;")) {
                    replace(method, call, new MethodInsnNode(Opcodes.INVOKESTATIC, BOOTSTRAPS, call.name,
                            "(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/reflect/Field;", false));
                    return true;
                }
            }
            case "java/lang/reflect/Field", "java/lang/reflect/AccessibleObject" -> {
                if (FIELD_CALLS.contains(call.name) && (call.owner.equals("java/lang/reflect/Field") || call.name.endsWith("Accessible"))) {
                    replace(method, call, new InvokeDynamicInsnNode(call.name, "(L" + call.owner + ";" + call.desc.substring(1), FIELD_ACCESS));
                    return true;
                }
            }
            case "java/lang/invoke/MethodHandles$Lookup" -> {
                if (LOOKUP_CALLS.contains(call.name)) {
                    replace(method, call, new MethodInsnNode(Opcodes.INVOKESTATIC, BOOTSTRAPS, call.name,
                            "(Ljava/lang/invoke/MethodHandles$Lookup;" + call.desc.substring(1), false));
                    return true;
                }
            }
            default -> { }
        }
        return false;
    }

    private void rewriteConstructor(final MethodNode method, final MethodInsnNode call) {
        int depth = 0;
        AbstractInsnNode created = null;
        for (AbstractInsnNode insn = call.getPrevious(); insn != null; insn = insn.getPrevious()) {
            if (insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).name.equals("<init>")) {
                depth++;
            } else if (insn.getOpcode() == Opcodes.NEW) {
                if (depth == 0) {
                    created = ((TypeInsnNode) insn).desc.equals(call.owner) ? insn : null;
                    break;
                }
                depth--;
            }
        }
        if (created == null) {
            return;
        }
        AbstractInsnNode dup = created.getNext();
        while (dup != null && dup.getOpcode() < 0) {
            dup = dup.getNext();
        }
        if (dup == null || dup.getOpcode() != Opcodes.DUP) {
            return;
        }
        method.instructions.remove(created);
        method.instructions.remove(dup);
        replace(method, call, accessCall(LiveMixinBootstraps.NEW, "init", Type.getMethodDescriptor(Type.getObjectType(call.owner),
                Type.getArgumentTypes(call.desc)), call.owner, ""));
        needsFrames = true;
    }

    private void rewriteField(final MethodNode method, final FieldInsnNode field) {
        if (field.getOpcode() == Opcodes.GETSTATIC || field.getOpcode() == Opcodes.PUTSTATIC) {
            final String iface = LiveMixins.interfaceField(field.owner, field.name, field.desc);
            if (iface != null) {
                field.owner = iface;
                changed = true;
                return;
            }
        }
        final Moved moved = movedFieldOwner(field.owner, field.name, field.desc);
        final Boolean isStatic = moved != null ? moved.field(moved.target(), field.name, field.desc) : null;
        if (isStatic != null) {
            final boolean read = field.getOpcode() == Opcodes.GETFIELD || field.getOpcode() == Opcodes.GETSTATIC;
            if (isStatic) {
                if (direct(moved)) {
                    field.owner = moved.companion();
                    changed = true;
                } else {
                    replace(method, field, new InvokeDynamicInsnNode((read ? "sget$" : "sset$") + field.name,
                            read ? "()" + field.desc : "(" + field.desc + ")V", COMPANION, moved.key()));
                }
            } else {
                final String name = (read ? "get$" : "set$") + field.name;
                final String desc = read ? "(L" + moved.target() + ";)" + field.desc : "(L" + moved.target() + ";" + field.desc + ")V";
                if (direct(moved)) {
                    replace(method, field, new MethodInsnNode(Opcodes.INVOKESTATIC, moved.companion(), name, desc, false));
                } else {
                    replace(method, field, new InvokeDynamicInsnNode(name, desc, COMPANION, moved.key()));
                }
            }
            return;
        }
        if (!access.indirect(method, field.getOpcode(), field.owner, field.name, field.desc)) {
            return;
        }
        final String receiver = "L" + field.owner + ";";
        switch (field.getOpcode()) {
            case Opcodes.GETFIELD -> replace(method, field, accessCall(LiveMixinBootstraps.GET_FIELD, field.name,
                    "(" + receiver + ")" + field.desc, field.owner, ""));
            case Opcodes.PUTFIELD -> replace(method, field, accessCall(LiveMixinBootstraps.PUT_FIELD, field.name,
                    "(" + receiver + field.desc + ")V", field.owner, ""));
            case Opcodes.GETSTATIC -> replace(method, field, accessCall(LiveMixinBootstraps.GET_STATIC, field.name,
                    "()" + field.desc, field.owner, ""));
            case Opcodes.PUTSTATIC -> replace(method, field, accessCall(LiveMixinBootstraps.PUT_STATIC, field.name,
                    "(" + field.desc + ")V", field.owner, ""));
            default -> { }
        }
    }

    private void rewriteType(final MethodNode method, final TypeInsnNode type) {
        if (type.desc.startsWith("[")) {
            return;
        }
        final boolean hiddenInterface = hiddenType != null && hiddenType.test(type.desc) && isInterface(type.desc)
                && (type.getOpcode() == Opcodes.CHECKCAST || type.getOpcode() == Opcodes.INSTANCEOF);
        if (!hiddenInterface && !addedInterface.test(type.desc)) {
            return;
        }
        if (type.getOpcode() == Opcodes.CHECKCAST) {
            replace(method, type, new InvokeDynamicInsnNode("cast", "(Ljava/lang/Object;)Ljava/lang/Object;", CHECK_CAST, type.desc));
        } else if (type.getOpcode() == Opcodes.INSTANCEOF) {
            replace(method, type, new InvokeDynamicInsnNode("instanceOf", "(Ljava/lang/Object;)Z", INSTANCE_OF, type.desc));
        }
    }

    private void rewriteDynamic(final MethodNode method, final InvokeDynamicInsnNode dynamic) {
        if (dynamic.bsmArgs == null) {
            return;
        }
        Moved moved = null;
        for (final Object arg : dynamic.bsmArgs) {
            if (arg instanceof Handle handle && movedFor(handle.getOwner()) instanceof Moved found
                    && found.methods().containsKey(handle.getName() + handle.getDesc())) {
                moved = found;
                break;
            }
        }
        if (moved == null) {
            if (mode == Mode.COMPANION && self != null) {
                privateHandles(dynamic);
            }
            addedLambda(method, dynamic);
            return;
        }
        boolean refersToMoved = false;
        for (int i = 0; i < dynamic.bsmArgs.length; i++) {
            if (!(dynamic.bsmArgs[i] instanceof Handle handle) || !handle.getOwner().equals(moved.target())) {
                continue;
            }
            final String[] target = moved.methods().get(handle.getName() + handle.getDesc());
            if (target != null) {
                refersToMoved = true;
                if (direct(moved)) {
                    dynamic.bsmArgs[i] = new Handle(Opcodes.H_INVOKESTATIC, moved.companion(), target[0], target[1], false);
                    changed = true;
                }
            }
        }
        if (mode == Mode.COMPANION && self != null) {
            privateHandles(dynamic);
        }
        if (!refersToMoved || direct(moved)) {
            return;
        }
        final Object[] args = new Object[dynamic.bsmArgs.length + 2];
        args[0] = moved.key();
        args[1] = dynamic.bsm;
        for (int i = 0; i < dynamic.bsmArgs.length; i++) {
            Object arg = dynamic.bsmArgs[i];
            if (arg instanceof Handle handle && handle.getOwner().equals(moved.target())) {
                final String[] target = moved.methods().get(handle.getName() + handle.getDesc());
                if (target != null) {
                    arg = LiveMixinBootstraps.METHOD_MARKER + target[0] + ":" + target[1];
                }
            }
            args[i + 2] = arg;
        }
        replace(method, dynamic, new InvokeDynamicInsnNode(dynamic.name, dynamic.desc, LAMBDA, args));
    }

    private void addedLambda(final MethodNode method, final InvokeDynamicInsnNode dynamic) {
        if (!LAMBDA_FACTORY.equals(dynamic.bsm.getOwner()) || dynamic.bsmArgs.length < 3
                || !(dynamic.bsmArgs[1] instanceof Handle impl) || !(dynamic.bsmArgs[2] instanceof Type instantiated)) {
            return;
        }
        final Set<String> names = new LinkedHashSet<>();
        if (impl.getTag() == Opcodes.H_INVOKEINTERFACE && addedInterface.test(impl.getOwner())) {
            names.add(impl.getOwner());
        }
        final List<Type> types = new ArrayList<>(List.of(instantiated.getArgumentTypes()));
        types.addAll(List.of(Type.getArgumentTypes(impl.getDesc())));
        for (final Type type : types) {
            if (type.getSort() == Type.OBJECT && addedInterface.test(type.getInternalName())) {
                names.add(type.getInternalName());
            }
        }
        if (names.isEmpty()) {
            return;
        }
        final Object[] args = new Object[dynamic.bsmArgs.length + 2];
        args[0] = String.join(";", names);
        args[1] = dynamic.bsm;
        System.arraycopy(dynamic.bsmArgs, 0, args, 2, dynamic.bsmArgs.length);
        replace(method, dynamic, new InvokeDynamicInsnNode(dynamic.name, dynamic.desc, ADDED_LAMBDA, args));
    }

    private void privateHandles(final InvokeDynamicInsnNode dynamic) {
        for (int i = 0; i < dynamic.bsmArgs.length; i++) {
            if (dynamic.bsmArgs[i] instanceof Handle handle && handle.getTag() == Opcodes.H_INVOKESPECIAL
                    && handle.getOwner().equals(self.target()) && self.privateMethods().contains(handle.getName() + handle.getDesc())) {
                dynamic.bsmArgs[i] = new Handle(self.targetIsInterface() ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL,
                        handle.getOwner(), handle.getName(), handle.getDesc(), handle.isInterface());
                changed = true;
            }
        }
    }

    private static InvokeDynamicInsnNode accessCall(final int kind, final String name, final String desc, final String owner,
            final String special) {
        return new InvokeDynamicInsnNode(name, desc, ACCESS, kind, owner, special);
    }

    private void replace(final MethodNode method, final AbstractInsnNode old, final AbstractInsnNode replacement) {
        method.instructions.set(old, replacement);
        changed = true;
    }

    private static Handle bootstrap(final String name, final String desc) {
        return new Handle(Opcodes.H_INVOKESTATIC, BOOTSTRAPS, name, desc, false);
    }
}
