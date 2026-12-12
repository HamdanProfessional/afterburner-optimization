package com.afterburner.loader.forge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.spongepowered.asm.mixin.transformer.ClassInfo;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.transformers.MixinClassWriter;

final class MixinFlattener {
    static final String COMPANION_MARKER = "$$afterburner$";
    static final String STORE_FIELD = "afterburner$store";
    static final String INIT_FIELDS = "afterburner$initFields";
    static final Map<String, String> JOIN_METHODS = Map.of(
            "net/minecraft/client/multiplayer/ClientPacketListener", "handleLogin(Lnet/minecraft/network/protocol/game/ClientboundLoginPacket;)V",
            "net/minecraft/server/players/PlayerList",
            "sendLevelInfo(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/server/level/ServerLevel;)V");
    private static final String CALLBACK_INFO = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    final Class<?> type;
    final ClassNode original;
    final ClassNode mixed;
    private final Set<AbstractInsnNode> before;
    private final Set<AbstractInsnNode> boundary;
    final String companionName;
    final String key;
    final List<String> warnings = new ArrayList<>();

    final List<String> addedInterfaces = new ArrayList<>();
    final List<MethodNode> addedMethods = new ArrayList<>();
    final List<FieldNode> addedStatic = new ArrayList<>();
    final List<FieldNode> addedInstance = new ArrayList<>();
    final Map<String, String[]> movedMethods = new LinkedHashMap<>();
    final Map<String, Boolean> movedFields = new LinkedHashMap<>();
    final List<String[]> joinHandlers = new ArrayList<>();
    private final Set<String> privateMethods = new HashSet<>();
    private final Set<String> virtualMethods = new HashSet<>();
    private final List<MethodNode> overrideCandidates = new ArrayList<>();
    private BytecodeRewriter.@Nullable Moved moved;

    byte[] redefined;
    byte[] companion;
    boolean hasInstanceFields;
    boolean hasFieldInitializer;
    private final byte[] originalBytes;

    MixinFlattener(final Class<?> type, final byte[] originalBytes, final ClassNode original, final ClassNode mixed,
            final Set<AbstractInsnNode> before, final Set<AbstractInsnNode> boundary, final int index) {
        this.type = type;
        this.originalBytes = originalBytes;
        this.original = original;
        this.mixed = mixed;
        this.before = before;
        this.boundary = boundary;
        this.companionName = original.name + COMPANION_MARKER + index;
        this.key = companionName;
    }

    static Set<AbstractInsnNode> instructions(final ClassNode node) {
        final Set<AbstractInsnNode> all = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final MethodNode method : node.methods) {
            if (method.instructions != null) {
                for (final AbstractInsnNode insn : method.instructions) {
                    all.add(insn);
                }
            }
        }
        return all;
    }

    boolean changed() {
        if (!addedMethods.isEmpty() || !addedStatic.isEmpty() || !addedInstance.isEmpty() || !addedInterfaces.isEmpty()) {
            return true;
        }
        for (final MethodNode method : mixed.methods) {
            if (method.instructions != null) {
                for (final AbstractInsnNode insn : method.instructions) {
                    if (!before.contains(insn)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    BytecodeRewriter.Moved plan() {
        final Set<String> originalInterfaces = new HashSet<>(original.interfaces);
        for (final String iface : mixed.interfaces) {
            if (!originalInterfaces.contains(iface)) {
                addedInterfaces.add(iface);
            }
        }
        final Set<String> originalFields = new HashSet<>();
        for (final FieldNode field : original.fields) {
            originalFields.add(field.name + ":" + field.desc);
        }
        for (final FieldNode field : mixed.fields) {
            if (originalFields.contains(field.name + ":" + field.desc)) {
                continue;
            }
            final boolean isStatic = (field.access & Opcodes.ACC_STATIC) != 0;
            (isStatic ? addedStatic : addedInstance).add(field);
            movedFields.put(field.name + ":" + field.desc, isStatic);
        }
        hasInstanceFields = !addedInstance.isEmpty();

        final Set<String> originalMethods = new HashSet<>();
        for (final MethodNode method : original.methods) {
            originalMethods.add(method.name + method.desc);
            if ((method.access & Opcodes.ACC_PRIVATE) != 0) {
                privateMethods.add(method.name + method.desc);
            }
        }
        final Set<String> taken = new HashSet<>();
        taken.add("<init>()V");
        taken.add(INIT_FIELDS + "(L" + original.name + ";)V");
        for (final FieldNode field : addedInstance) {
            taken.add("get$" + field.name + "(L" + original.name + ";)" + field.desc);
            taken.add("set$" + field.name + "(L" + original.name + ";" + field.desc + ")V");
        }
        for (final FieldNode field : addedStatic) {
            taken.add("sget$" + field.name + "()" + field.desc);
            taken.add("sset$" + field.name + "(" + field.desc + ")V");
        }
        for (final MethodNode method : mixed.methods) {
            if (originalMethods.contains(method.name + method.desc) || method.name.equals("<clinit>")) {
                continue;
            }
            if (method.name.equals("<init>")) {
                warnings.add("adds a constructor to " + javaName() + ", which can't be added to a loaded class");
                continue;
            }
            if ((method.access & Opcodes.ACC_ABSTRACT) != 0) {
                continue;
            }
            final boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
            final String desc = isStatic ? method.desc : "(L" + original.name + ";" + method.desc.substring(1);
            String name = method.name;
            for (int i = 1; !taken.add(name + desc); i++) {
                name = method.name + "$" + i;
            }
            movedMethods.put(method.name + method.desc, new String[] {name, desc});
            addedMethods.add(method);
            if (!isStatic && (method.access & Opcodes.ACC_PRIVATE) == 0) {
                overrideCandidates.add(method);
                if ((method.access & Opcodes.ACC_FINAL) == 0 && (original.access & Opcodes.ACC_FINAL) == 0) {
                    virtualMethods.add(method.name + method.desc);
                }
            }
        }
        addDefaultMethods(taken);
        findJoinHandlers();
        moved = new BytecodeRewriter.Moved(original.name, companionName, key, Map.copyOf(movedMethods), Map.copyOf(movedFields),
                Set.copyOf(privateMethods), (original.access & Opcodes.ACC_INTERFACE) != 0, Set.copyOf(virtualMethods));
        return moved;
    }

    private void findJoinHandlers() {
        final String join = JOIN_METHODS.get(original.name);
        if (join == null) {
            return;
        }
        final String plain = join.substring(0, join.indexOf(')')).substring(join.indexOf('(')) + CALLBACK_INFO + ")V";
        final Set<String> seen = new HashSet<>();
        for (final MethodNode method : mixed.methods) {
            if (!(method.name + method.desc).equals(join) || method.instructions == null) {
                continue;
            }
            for (final AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && !before.contains(insn) && call.owner.equals(original.name)
                        && call.desc.equals(plain) && seen.add(call.name + call.desc)) {
                    final String[] moved = movedMethods.get(call.name + call.desc);
                    if (moved != null) {
                        joinHandlers.add(moved);
                    }
                }
            }
        }
    }

    private void addDefaultMethods(final Set<String> taken) {
        if (addedInterfaces.isEmpty() || (original.access & Opcodes.ACC_INTERFACE) != 0) {
            return;
        }
        final Set<String> declared = new HashSet<>();
        for (final MethodNode method : mixed.methods) {
            declared.add(method.name + method.desc);
        }
        final Set<String> inherited = nativeInterfaces();
        final ArrayDeque<String> queue = new ArrayDeque<>(addedInterfaces);
        final Set<String> seen = new HashSet<>();
        final Map<String, ClassNode> nodes = new HashMap<>();
        final Map<String, MethodNode> chosen = new LinkedHashMap<>();
        final Map<String, String> chosenFrom = new HashMap<>();
        while (!queue.isEmpty()) {
            final String iface = queue.poll();
            if (!seen.add(iface) || inherited.contains(iface)) {
                continue;
            }
            final ClassNode node = readClass(iface);
            if (node == null) {
                continue;
            }
            nodes.put(iface, node);
            for (final MethodNode method : node.methods) {
                final String id = method.name + method.desc;
                if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0 || method.name.startsWith("<")
                        || method.instructions == null || method.instructions.size() == 0 || declared.contains(id) || chosen.containsKey(id)
                        || superclassHas(method.name, method.desc)) {
                    continue;
                }
                chosen.put(id, method);
                chosenFrom.put(id, iface);
            }
            if (node.interfaces != null) {
                queue.addAll(node.interfaces);
            }
        }
        if (chosen.isEmpty()) {
            return;
        }
        final Map<String, String> helpers = new HashMap<>();
        final ArrayDeque<MethodNode> work = new ArrayDeque<>();
        final Map<MethodNode, ClassNode> ownerOf = new IdentityHashMap<>();
        for (final Map.Entry<String, MethodNode> entry : chosen.entrySet()) {
            final MethodNode copy = copyMethod(entry.getValue(), entry.getValue().name);
            ownerOf.put(copy, nodes.get(chosenFrom.get(entry.getKey())));
            work.add(copy);
        }
        while (!work.isEmpty()) {
            final MethodNode copy = work.poll();
            final ClassNode iface = ownerOf.get(copy);
            for (final AbstractInsnNode insn : copy.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(iface.name)) {
                    final MethodNode helper = privateMethod(iface, call.name, call.desc);
                    if (helper != null) {
                        call.name = helperName(iface, helper, helpers, work, ownerOf);
                        call.owner = original.name;
                        call.itf = false;
                        call.setOpcode((helper.access & Opcodes.ACC_STATIC) != 0 ? Opcodes.INVOKESTATIC : Opcodes.INVOKESPECIAL);
                    }
                } else if (insn instanceof InvokeDynamicInsnNode dynamic && dynamic.bsmArgs != null) {
                    boolean capturesReceiver = false;
                    for (int i = 0; i < dynamic.bsmArgs.length; i++) {
                        if (dynamic.bsmArgs[i] instanceof Handle handle && handle.getOwner().equals(iface.name)) {
                            final MethodNode helper = privateMethod(iface, handle.getName(), handle.getDesc());
                            if (helper != null) {
                                final boolean isStatic = (helper.access & Opcodes.ACC_STATIC) != 0;
                                capturesReceiver |= !isStatic;
                                dynamic.bsmArgs[i] = new Handle(isStatic ? Opcodes.H_INVOKESTATIC : Opcodes.H_INVOKESPECIAL,
                                        original.name, helperName(iface, helper, helpers, work, ownerOf), handle.getDesc(), false);
                            }
                        }
                    }
                    final Type[] captured = Type.getArgumentTypes(dynamic.desc);
                    if (capturesReceiver && captured.length > 0 && captured[0].getSort() == Type.OBJECT
                            && captured[0].getInternalName().equals(iface.name)) {
                        captured[0] = Type.getObjectType(original.name);
                        dynamic.desc = Type.getMethodDescriptor(Type.getReturnType(dynamic.desc), captured);
                    }
                }
            }
            final boolean isStatic = (copy.access & Opcodes.ACC_STATIC) != 0;
            final String desc = isStatic ? copy.desc : "(L" + original.name + ";" + copy.desc.substring(1);
            String name = copy.name;
            for (int i = 1; !taken.add(name + desc); i++) {
                name = copy.name + "$" + i;
            }
            movedMethods.put(copy.name + copy.desc, new String[] {name, desc});
            addedMethods.add(copy);
            if (!isStatic && (copy.access & Opcodes.ACC_PRIVATE) == 0 && (original.access & Opcodes.ACC_FINAL) == 0) {
                virtualMethods.add(copy.name + copy.desc);
            }
        }
    }

    private String helperName(final ClassNode iface, final MethodNode helper, final Map<String, String> helpers,
            final ArrayDeque<MethodNode> work, final Map<MethodNode, ClassNode> ownerOf) {
        final String id = iface.name + "." + helper.name + helper.desc;
        String name = helpers.get(id);
        if (name == null) {
            name = "afterburner$" + Integer.toHexString(iface.name.hashCode()) + "$" + helper.name;
            helpers.put(id, name);
            final MethodNode copy = copyMethod(helper, name);
            ownerOf.put(copy, iface);
            work.add(copy);
        }
        return name;
    }

    private static @Nullable MethodNode privateMethod(final ClassNode iface, final String name, final String desc) {
        for (final MethodNode method : iface.methods) {
            if (method.name.equals(name) && method.desc.equals(desc) && (method.access & Opcodes.ACC_PRIVATE) != 0
                    && method.instructions != null && method.instructions.size() > 0) {
                return method;
            }
        }
        return null;
    }

    private static MethodNode copyMethod(final MethodNode method, final String name) {
        final MethodNode copy = new MethodNode(Opcodes.ASM9, method.access & ~(Opcodes.ACC_ABSTRACT | Opcodes.ACC_BRIDGE), name,
                method.desc, null, method.exceptions == null ? null : method.exceptions.toArray(String[]::new));
        method.accept(copy);
        copy.name = name;
        copy.signature = null;
        copy.visibleAnnotations = null;
        copy.invisibleAnnotations = null;
        copy.visibleTypeAnnotations = null;
        copy.invisibleTypeAnnotations = null;
        copy.localVariables = null;
        return copy;
    }

    private Set<String> nativeInterfaces() {
        final Set<String> found = new HashSet<>();
        final ArrayDeque<String> queue = new ArrayDeque<>(original.interfaces);
        String superName = original.superName;
        for (int depth = 0; superName != null && depth < 64; depth++) {
            final ClassInfo info = ClassInfo.forName(superName);
            if (info == null) {
                break;
            }
            queue.addAll(info.getInterfaces());
            superName = info.getSuperName();
        }
        while (!queue.isEmpty()) {
            final String iface = queue.poll();
            if (!found.add(iface)) {
                continue;
            }
            final ClassInfo info = ClassInfo.forName(iface);
            if (info != null) {
                queue.addAll(info.getInterfaces());
            }
        }
        return found;
    }

    private boolean superclassHas(final String name, final String desc) {
        String superName = original.superName;
        for (int depth = 0; superName != null && depth < 64; depth++) {
            final ClassInfo info = ClassInfo.forName(superName);
            if (info == null) {
                return false;
            }
            final ClassInfo.Method method = info.findMethod(name, desc, ClassInfo.INCLUDE_ALL);
            if (method != null && (method.getAccess() & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0) {
                return true;
            }
            superName = info.getSuperName();
        }
        return false;
    }

    private static @Nullable ClassNode readClass(final String name) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(name);
        } catch (final Exception e) {
            return null;
        }
    }

    private void checkOverride(final MethodNode method, final Function<String, BytecodeRewriter.@Nullable Moved> movedByOwner,
            final Predicate<String> addedInterface) {
        if (method.name.startsWith("<") || (method.access & Opcodes.ACC_SYNTHETIC) != 0 || original.superName == null) {
            return;
        }
        final ClassInfo superInfo = ClassInfo.forName(original.superName);
        final ClassInfo.Method inherited = superInfo == null ? null
                : superInfo.findMethodInHierarchy(method.name, method.desc, ClassInfo.SearchType.ALL_CLASSES, ClassInfo.Traversal.NONE);
        if (inherited != null && (inherited.getAccess() & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0) {
            final String owner = inherited.getOwner().getName();
            final BytecodeRewriter.Moved movedOut = movedByOwner.apply(owner);
            if ((inherited.getOwner().isInterface() && addedInterface.test(owner))
                    || (movedOut != null && movedOut.methods().containsKey(method.name + method.desc))) {
                return;
            }
            warnings.add("overrides " + inherited.getOwner().getName().replace('/', '.') + "." + method.name + " in " + javaName()
                    + "; a loaded class can't get a new override, so calls still reach the inherited method");
        }
    }

    void build(final Function<String, BytecodeRewriter.@Nullable Moved> movedByOwner, final Predicate<String> addedInterface,
            final BytecodeRewriter.AccessPolicy targetAccess, final BytecodeRewriter.AccessPolicy companionAccess) {
        final BytecodeRewriter.Moved self = moved;
        for (final MethodNode candidate : overrideCandidates) {
            checkOverride(candidate, movedByOwner, addedInterface);
        }
        final Map<String, MethodNode> mixedMethods = new HashMap<>();
        for (final MethodNode method : mixed.methods) {
            mixedMethods.put(method.name + method.desc, method);
        }

        final MethodNode initFields = hasInstanceFields ? extractFieldInitializers(mixedMethods) : null;

        final ClassNode target = new ClassNode();
        target.version = Math.max(original.version, mixed.version);
        target.access = original.access;
        target.name = original.name;
        target.signature = original.signature;
        target.superName = original.superName;
        target.interfaces = new ArrayList<>(original.interfaces);
        target.sourceFile = original.sourceFile;
        target.sourceDebug = original.sourceDebug;
        target.module = original.module;
        target.outerClass = original.outerClass;
        target.outerMethod = original.outerMethod;
        target.outerMethodDesc = original.outerMethodDesc;
        target.visibleAnnotations = original.visibleAnnotations;
        target.invisibleAnnotations = original.invisibleAnnotations;
        target.visibleTypeAnnotations = original.visibleTypeAnnotations;
        target.invisibleTypeAnnotations = original.invisibleTypeAnnotations;
        target.attrs = original.attrs;
        target.innerClasses = original.innerClasses;
        target.nestHostClass = original.nestHostClass;
        target.nestMembers = original.nestMembers;
        target.permittedSubclasses = original.permittedSubclasses;
        target.recordComponents = original.recordComponents;
        target.fields = original.fields;
        final BytecodeRewriter targetRewriter = new BytecodeRewriter(BytecodeRewriter.Mode.TARGET, original.name, self, movedByOwner,
                addedInterface, targetAccess, before);
        for (final MethodNode originalMethod : original.methods) {
            if (originalMethod.name.equals("<clinit>")) {
                target.methods.add(originalMethod);
                continue;
            }
            final MethodNode method = mixedMethods.getOrDefault(originalMethod.name + originalMethod.desc, originalMethod);
            method.access = originalMethod.access;
            targetRewriter.rewrite(method);
            target.methods.add(method);
        }
        redefined = write(target, new ClassReader(originalBytes));

        final ClassNode companionNode = new ClassNode();
        companionNode.version = Math.max(Math.max(original.version, mixed.version), Opcodes.V11) & 0xFFFF;
        companionNode.access = Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC;
        companionNode.name = companionName;
        companionNode.superName = "java/lang/Object";
        companionNode.sourceFile = mixed.sourceFile;
        final BytecodeRewriter companionRewriter = new BytecodeRewriter(BytecodeRewriter.Mode.COMPANION, companionName, self,
                movedByOwner, addedInterface, companionAccess, null);

        for (final FieldNode field : addedStatic) {
            final int access = field.value != null ? field.access : field.access & ~Opcodes.ACC_FINAL;
            companionNode.fields.add(new FieldNode(access, field.name, field.desc, field.signature, field.value));
            if ((access & Opcodes.ACC_FINAL) == 0) {
                companionNode.methods.add(staticSetter(field));
            }
            companionNode.methods.add(staticGetter(field));
        }
        if (hasInstanceFields) {
            companionNode.fields.add(new FieldNode(Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, STORE_FIELD, "Ljava/lang/Object;", null, null));
            for (final FieldNode field : addedInstance) {
                companionNode.fields.add(new FieldNode(field.access & ~(Opcodes.ACC_FINAL | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED),
                        field.name, field.desc, field.signature, null));
                companionNode.methods.add(instanceGetter(field));
                companionNode.methods.add(instanceSetter(field));
            }
            companionNode.methods.add(constructor());
            if (initFields != null) {
                companionRewriter.rewrite(initFields);
                companionNode.methods.add(initFields);
                hasFieldInitializer = true;
            }
        }
        for (final MethodNode method : addedMethods) {
            final String[] target2 = movedMethods.get(method.name + method.desc);
            final MethodNode copy = moveMethod(method, target2[0], target2[1]);
            companionRewriter.rewrite(copy);
            companionNode.methods.add(copy);
        }
        final MethodNode clinit = companionStaticInit(mixedMethods.get("<clinit>()V"));
        if (clinit != null) {
            companionRewriter.rewrite(clinit);
            companionNode.methods.add(clinit);
        }
        companion = write(companionNode, null);
    }

    private @Nullable MethodNode extractFieldInitializers(final Map<String, MethodNode> mixedMethods) {
        final Set<String> instanceFields = new HashSet<>();
        for (final FieldNode field : addedInstance) {
            instanceFields.add(field.name + ":" + field.desc);
        }
        final Map<String, List<AbstractInsnNode>> chosen = new LinkedHashMap<>();
        for (final MethodNode method : mixed.methods) {
            if (!method.name.equals("<init>") || method.instructions == null) {
                continue;
            }
            final Frame<BasicValue>[] frames;
            try {
                method.maxStack += 32;
                frames = new Analyzer<>(new BasicInterpreter()).analyze(original.name, method);
            } catch (final AnalyzerException e) {
                warnings.add("could not read a constructor of " + javaName() + " (" + e.getMessage() + ")");
                continue;
            }
            final AbstractInsnNode[] insns = method.instructions.toArray();
            final List<List<AbstractInsnNode>> remove = new ArrayList<>();
            for (int i = 0; i < insns.length; i++) {
                if (insns[i].getOpcode() != Opcodes.PUTFIELD || before.contains(insns[i])) {
                    continue;
                }
                final FieldInsnNode put = (FieldInsnNode) insns[i];
                final String id = put.name + ":" + put.desc;
                if (!put.owner.equals(original.name) || !instanceFields.contains(id) || frames[i] == null) {
                    continue;
                }
                final List<AbstractInsnNode> slice = slice(insns, frames, i, method);
                if (slice == null) {
                    continue;
                }
                chosen.putIfAbsent(id, slice);
                remove.add(slice);
            }
            for (final List<AbstractInsnNode> slice : remove) {
                for (final AbstractInsnNode insn : slice) {
                    if (!(insn instanceof LabelNode) && !(insn instanceof LineNumberNode) && !(insn instanceof FrameNode)) {
                        method.instructions.remove(insn);
                    }
                }
            }
        }
        if (chosen.isEmpty()) {
            return null;
        }
        final MethodNode init = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, INIT_FIELDS, "(L" + original.name + ";)V", null, null);
        final Map<LabelNode, LabelNode> labels = new IdentityHashMap<>();
        for (final List<AbstractInsnNode> slice : chosen.values()) {
            for (final AbstractInsnNode insn : slice) {
                if (insn instanceof LabelNode label) {
                    labels.put(label, new LabelNode());
                }
            }
        }
        for (final List<AbstractInsnNode> slice : chosen.values()) {
            for (final AbstractInsnNode insn : slice) {
                if (!(insn instanceof LineNumberNode) && !(insn instanceof FrameNode)) {
                    init.instructions.add(insn.clone(labels));
                }
            }
        }
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        return init;
    }

    private static @Nullable List<AbstractInsnNode> slice(final AbstractInsnNode[] insns, final Frame<BasicValue>[] frames, final int end,
            final MethodNode method) {
        final int depth = frames[end].getStackSize() - 2;
        int start = -1;
        for (int i = end - 1; i >= 0; i--) {
            if (frames[i] == null) {
                return null;
            }
            if (frames[i].getStackSize() == depth && insns[i].getOpcode() >= 0) {
                start = i;
                break;
            }
        }
        if (start < 0 || !(insns[start] instanceof VarInsnNode load) || load.getOpcode() != Opcodes.ALOAD || load.var != 0) {
            return null;
        }
        final Set<LabelNode> inside = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<AbstractInsnNode> slice = new ArrayList<>();
        for (int i = start; i <= end; i++) {
            final AbstractInsnNode insn = insns[i];
            if (insn instanceof JumpInsnNode || insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode
                    || insn instanceof IincInsnNode || insn.getOpcode() == Opcodes.ATHROW
                    || (insn instanceof VarInsnNode var && (var.getOpcode() != Opcodes.ALOAD || var.var != 0))) {
                return null;
            }
            if (insn instanceof LabelNode label) {
                inside.add(label);
            }
            slice.add(insn);
        }
        for (final TryCatchBlockNode block : method.tryCatchBlocks) {
            if (inside.contains(block.start) || inside.contains(block.end) || inside.contains(block.handler)) {
                return null;
            }
        }
        return slice;
    }

    private @Nullable MethodNode companionStaticInit(final @Nullable MethodNode mixedInit) {
        final MethodNode init = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        if (hasInstanceFields) {
            init.instructions.add(new LdcInsnNode(key));
            init.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BytecodeRewriter.BOOTSTRAPS, "store",
                    "(Ljava/lang/String;)Ljava/lang/Object;", false));
            init.instructions.add(new FieldInsnNode(Opcodes.PUTSTATIC, companionName, STORE_FIELD, "Ljava/lang/Object;"));
        }
        boolean hasCode = hasInstanceFields;
        if (mixedInit != null && mixedInit.instructions != null) {
            final boolean targetHadInit = original.methods.stream().anyMatch(m -> m.name.equals("<clinit>"));
            if (!targetHadInit) {
                final Map<LabelNode, LabelNode> labels = cloneLabels(mixedInit.instructions);
                for (final AbstractInsnNode insn : mixedInit.instructions) {
                    if (!(insn instanceof FrameNode)) {
                        init.instructions.add(insn.clone(labels));
                    }
                }
                for (final TryCatchBlockNode block : mixedInit.tryCatchBlocks) {
                    init.tryCatchBlocks.add(new TryCatchBlockNode(labels.get(block.start), labels.get(block.end),
                            labels.get(block.handler), block.type));
                }
                return init;
            }
            final List<AbstractInsnNode> appended = appendedStaticInit(mixedInit);
            boolean injected = false;
            for (final AbstractInsnNode insn : mixedInit.instructions) {
                if (!before.contains(insn) && insn.getOpcode() >= 0 && !appended.contains(insn)) {
                    injected = true;
                    break;
                }
            }
            if (injected) {
                warnings.add("injects into the static initializer of " + javaName() + ", which already ran");
            }
            if (!appended.isEmpty()) {
                final Map<LabelNode, LabelNode> labels = cloneLabels(mixedInit.instructions);
                for (final AbstractInsnNode insn : appended) {
                    if (!(insn instanceof FrameNode)) {
                        init.instructions.add(insn.clone(labels));
                    }
                }
                for (final TryCatchBlockNode block : mixedInit.tryCatchBlocks) {
                    if (appended.contains(block.start) && appended.contains(block.handler)) {
                        init.tryCatchBlocks.add(new TryCatchBlockNode(labels.get(block.start), labels.get(block.end),
                                labels.get(block.handler), block.type));
                    }
                }
                hasCode = true;
            }
        }
        if (!hasCode) {
            return null;
        }
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        return init;
    }

    private List<AbstractInsnNode> appendedStaticInit(final MethodNode mixedInit) {
        AbstractInsnNode firstReturn = null;
        for (final AbstractInsnNode insn : mixedInit.instructions) {
            if (insn.getOpcode() == Opcodes.RETURN && before.contains(insn)) {
                firstReturn = insn;
                break;
            }
        }
        final List<AbstractInsnNode> block = new ArrayList<>();
        if (firstReturn == null) {
            return block;
        }
        for (AbstractInsnNode insn = firstReturn.getPrevious(); insn != null; insn = insn.getPrevious()) {
            if (boundary.contains(insn) && insn.getOpcode() >= 0) {
                break;
            }
            if (boundary.contains(insn)) {
                if (!block.isEmpty()) {
                    break;
                }
                continue;
            }
            if (before.contains(insn)) {
                continue;
            }
            block.add(0, insn);
        }
        return asIdentityList(block);
    }

    private static List<AbstractInsnNode> asIdentityList(final List<AbstractInsnNode> list) {
        final Set<AbstractInsnNode> set = Collections.newSetFromMap(new IdentityHashMap<>());
        set.addAll(list);
        return new ArrayList<>(list) {
            @Override
            public boolean contains(final Object o) {
                return set.contains(o);
            }
        };
    }

    private MethodNode moveMethod(final MethodNode method, final String name, final String desc) {
        final boolean wasStatic = (method.access & Opcodes.ACC_STATIC) != 0;
        int access = method.access | Opcodes.ACC_STATIC;
        access &= ~(Opcodes.ACC_ABSTRACT | Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_NATIVE);
        if ((method.access & Opcodes.ACC_SYNCHRONIZED) != 0 && !wasStatic) {
            warnings.add("adds the synchronized method " + method.name + " to " + javaName() + "; it is no longer synchronized on the object");
        }
        method.access = access;
        method.name = name;
        method.desc = desc;
        if (!wasStatic) {
            method.parameters = null;
            method.visibleParameterAnnotations = null;
            method.invisibleParameterAnnotations = null;
            method.visibleAnnotableParameterCount = 0;
            method.invisibleAnnotableParameterCount = 0;
        }
        return method;
    }

    private MethodNode staticGetter(final FieldNode field) {
        final MethodNode method = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "sget$" + field.name, "()" + field.desc, null, null);
        method.instructions.add(new FieldInsnNode(Opcodes.GETSTATIC, companionName, field.name, field.desc));
        method.instructions.add(new InsnNode(Type.getType(field.desc).getOpcode(Opcodes.IRETURN)));
        return method;
    }

    private MethodNode staticSetter(final FieldNode field) {
        final Type type = Type.getType(field.desc);
        final MethodNode method = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "sset$" + field.name, "(" + field.desc + ")V", null, null);
        method.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), 0));
        method.instructions.add(new FieldInsnNode(Opcodes.PUTSTATIC, companionName, field.name, field.desc));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private MethodNode instanceGetter(final FieldNode field) {
        final MethodNode method = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "get$" + field.name,
                "(L" + original.name + ";)" + field.desc, null, null);
        loadHolder(method.instructions);
        method.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, companionName, field.name, field.desc));
        method.instructions.add(new InsnNode(Type.getType(field.desc).getOpcode(Opcodes.IRETURN)));
        return method;
    }

    private MethodNode instanceSetter(final FieldNode field) {
        final Type type = Type.getType(field.desc);
        final MethodNode method = new MethodNode(Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "set$" + field.name,
                "(L" + original.name + ";" + field.desc + ")V", null, null);
        loadHolder(method.instructions);
        method.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), 1));
        method.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, companionName, field.name, field.desc));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private void loadHolder(final InsnList insns) {
        insns.add(new FieldInsnNode(Opcodes.GETSTATIC, companionName, STORE_FIELD, "Ljava/lang/Object;"));
        insns.add(new VarInsnNode(Opcodes.ALOAD, 0));
        insns.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BytecodeRewriter.BOOTSTRAPS, "holder",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
        insns.add(new TypeInsnNode(Opcodes.CHECKCAST, companionName));
    }

    private static MethodNode constructor() {
        final MethodNode method = new MethodNode(Opcodes.ACC_PRIVATE, "<init>", "()V", null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return method;
    }

    private static Map<LabelNode, LabelNode> cloneLabels(final InsnList insns) {
        final Map<LabelNode, LabelNode> labels = new IdentityHashMap<>();
        for (final AbstractInsnNode insn : insns) {
            if (insn instanceof LabelNode label) {
                labels.put(label, new LabelNode());
            }
        }
        return labels;
    }

    private static byte[] write(final ClassNode node, final @Nullable ClassReader seed) {
        for (final MethodNode method : node.methods) {
            if (method.instructions != null) {
                for (final AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn instanceof FrameNode) {
                        method.instructions.remove(insn);
                    }
                }
            }
        }
        final ClassWriter writer = frameWriter(seed);
        try {
            node.accept(writer);
        } catch (final RuntimeException e) {
            throw new IllegalStateException("Could not write " + node.name + culprit(node), e);
        }
        return writer.toByteArray();
    }

    private static String culprit(final ClassNode node) {
        for (final MethodNode method : node.methods) {
            final ClassNode alone = new ClassNode();
            alone.version = node.version;
            alone.access = node.access;
            alone.name = node.name;
            alone.superName = node.superName;
            alone.interfaces = node.interfaces;
            alone.methods.add(method);
            try {
                alone.accept(frameWriter(null));
            } catch (final RuntimeException e) {
                return "." + method.name + method.desc;
            }
        }
        return "";
    }

    static ClassWriter frameWriter() {
        return frameWriter(null);
    }

    static ClassWriter frameWriter(final @Nullable ClassReader seed) {
        return new MixinClassWriter(seed, ClassWriter.COMPUTE_FRAMES) {
            @Override
            protected String getCommonSuperClass(final String type1, final String type2) {
                if (type1.equals(type2)) {
                    return type1;
                }
                if (type1.contains(COMPANION_MARKER) || type2.contains(COMPANION_MARKER)) {
                    return "java/lang/Object";
                }
                return super.getCommonSuperClass(type1, type2);
            }
        };
    }

    String javaName() {
        return original.name.replace('/', '.');
    }
}
