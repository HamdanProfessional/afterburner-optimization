package com.afterburner.loader.legacy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class LegacyTranslator {
    private final Rules rules;
    private final ClassModel model;
    private final Map<String, AtomicInteger> fired = new ConcurrentHashMap<>();
    private final Map<String, List<String>> supertypeCache = new ConcurrentHashMap<>();
    private final Set<String> defaulted = ConcurrentHashMap.newKeySet();

    public LegacyTranslator(final Rules rules, final ClassModel model) {
        this.rules = rules;
        this.model = model;
    }

    public Map<String, Integer> fired() {
        final Map<String, Integer> out = new LinkedHashMap<>();
        fired.entrySet().stream().sorted((a, b) -> b.getValue().get() - a.getValue().get())
                .forEach(e -> out.put(e.getKey(), e.getValue().get()));
        return out;
    }

    private void count(final String what) {
        fired.computeIfAbsent(what, k -> new AtomicInteger()).incrementAndGet();
    }

    private List<String> supertypes(final String owner) {
        return supertypeCache.computeIfAbsent(owner, model::supertypes);
    }

    public byte[] translate(final byte[] original) {
        return translate(original, "");
    }

    public byte[] translate(final byte[] original, final String subscribers) {
        final ClassReader reader = new ClassReader(original);
        final ClassNode node = new ClassNode();
        final boolean[] renamed = {false};
        final org.objectweb.asm.commons.Remapper remapper = new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(final String internalName) {
                final String mapped = rules.mapClass(internalName);
                if (!mapped.equals(internalName)) {
                    renamed[0] = true;
                }
                return mapped;
            }
        };
        final Rewriter rewriter = new Rewriter(new ClassRemapper(node, remapper));
        rewriter.subscribers = subscribers == null ? "" : subscribers;
        reader.accept(rewriter, 0);
        if (renamed[0] && node.innerClasses != null) {
            final java.util.Set<String> seen = new java.util.HashSet<>();
            node.innerClasses.removeIf(inner -> inner.name.equals(inner.outerName) || !seen.add(inner.name));
        }
        for (final MethodNode helper : rewriter.helpers.values()) {
            node.methods.add(helper);
        }
        final int bridges = addBridges(node) + adaptInterfaces(node) + addDefaults(node);
        if (!rewriter.changed && bridges == 0 && !renamed[0]) {
            return original;
        }
        final ClassWriter writer = new ModelClassWriter(rewriter.needsFrames ? ClassWriter.COMPUTE_FRAMES : ClassWriter.COMPUTE_MAXS, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private Rules.MethodRule resolveMethod(final String owner, final String name, final String desc) {
        if (owner.startsWith("[")) {
            return null;
        }
        if (owner.startsWith("java/")) {
            return rules.method(owner, name, desc);
        }
        for (final String type : supertypes(owner)) {
            final Rules.MethodRule rule = rules.method(type, name, desc);
            if (rule != null) {
                return rule;
            }
        }
        final Rules.MethodRule wild = rules.wildMethod(name, desc);
        if (wild != null && model.method(owner, name, desc).missing()) {
            return wild;
        }
        return null;
    }

    private Rules.FieldRule resolveFieldWrite(final String owner, final String name, final String desc) {
        if (owner.startsWith("java/") || owner.startsWith("[")) {
            return null;
        }
        for (final String type : supertypes(owner)) {
            final Rules.FieldRule rule = rules.fieldWrite(type, name, desc);
            if (rule != null) {
                return rule;
            }
        }
        return null;
    }

    private Rules.FieldRule resolveField(final String owner, final String name, final String desc) {
        if (owner.startsWith("java/") || owner.startsWith("[")) {
            return null;
        }
        for (final String type : supertypes(owner)) {
            final Rules.FieldRule rule = rules.field(type, name, desc);
            if (rule != null) {
                return rule;
            }
        }
        final Rules.FieldRule wild = rules.wildField(name, desc);
        if (wild != null && model.field(owner, name, desc).missing()) {
            return wild;
        }
        return null;
    }

    private Rules.MethodRule resolveSuperCall(final String owner, final String name, final String desc) {
        if (owner.startsWith("java/") || owner.startsWith("[")) {
            return null;
        }
        for (final String type : supertypes(owner)) {
            final Rules.MethodRule rule = rules.superCall(type, name, desc);
            if (rule != null) {
                return rule;
            }
        }
        return null;
    }

    private boolean legacyDeclares(final String owner, final String name, final String desc) {
        final ClassModel.Lookup lookup = model.method(owner, name, desc);
        return lookup.found() && !lookup.owner().game();
    }

    private static final String RECIPE_SERIALIZER = "net/minecraft/world/item/crafting/RecipeSerializer";
    private static final String LEGACY_SERIALIZER = "com/afterburner/loader/legacy/runtime/LegacyRecipeSerializer";
    private static final String RECIPES = "com/afterburner/loader/legacy/runtime/LegacyRecipes";
    private static final Handle ACCESS_BOOTSTRAP = new Handle(Opcodes.H_INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyAccess",
            "bootstrap", "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;ILjava/lang/String;)"
            + "Ljava/lang/invoke/CallSite;", false);
    private static final int ACCESS_GET = 0;
    private static final int ACCESS_PUT = 1;
    private static final int ACCESS_GET_STATIC = 2;
    private static final int ACCESS_PUT_STATIC = 3;
    private static final int ACCESS_VIRTUAL = 4;
    private static final int ACCESS_STATIC = 5;

    private static String parentSignature(final String signature, final String parent) {
        final org.objectweb.asm.signature.SignatureWriter writer = new org.objectweb.asm.signature.SignatureWriter() {
            private boolean superclass;

            @Override
            public org.objectweb.asm.signature.SignatureVisitor visitSuperclass() {
                superclass = true;
                return super.visitSuperclass();
            }

            @Override
            public void visitClassType(final String name) {
                super.visitClassType(superclass ? parent : name);
                superclass = false;
            }
        };
        new org.objectweb.asm.signature.SignatureReader(signature).accept(writer);
        return writer.toString();
    }

    private boolean publicInGameInterface(final String owner, final String name, final String desc) {
        final String key = name + " " + desc;
        for (final String type : supertypes(owner)) {
            if (type.equals(owner) || model.isLegacy(type)) {
                continue;
            }
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.isInterface()) {
                continue;
            }
            final Integer access = info.methods().get(key);
            if (access != null && (access & Opcodes.ACC_PUBLIC) != 0 && (access & Opcodes.ACC_STATIC) == 0) {
                return true;
            }
        }
        return false;
    }

    private boolean serializerIsRecord() {
        final ClassModel.Info info = model.info(RECIPE_SERIALIZER);
        return info != null && !info.isInterface();
    }

    private final class Rewriter extends ClassVisitor {
        private String className;
        int version;
        private boolean classIsInterface;
        boolean changed;
        boolean needsFrames;
        String subscribers = "";
        boolean modClass;
        final Map<String, MethodNode> helpers = new LinkedHashMap<>();
        String parentFrom;
        String parentTo;

        Rewriter(final ClassVisitor next) {
            super(Opcodes.ASM9, next);
        }

        @Override
        public void visit(final int version, final int access, final String name, final String signature, final String superName,
                final String[] interfaces) {
            className = name;
            this.version = version & 0xFFFF;
            classIsInterface = (access & Opcodes.ACC_INTERFACE) != 0;
            String[] itfs = interfaces;
            String sig = signature;
            if (interfaces != null && serializerIsRecord()) {
                for (int i = 0; i < interfaces.length; i++) {
                    if (RECIPE_SERIALIZER.equals(rules.mapClass(interfaces[i]))) {
                        if (itfs == interfaces) {
                            itfs = interfaces.clone();
                        }
                        itfs[i] = LEGACY_SERIALIZER;
                        if (sig != null) {
                            sig = sig.replace("L" + interfaces[i] + "<", "L" + LEGACY_SERIALIZER + "<")
                                    .replace("L" + interfaces[i] + ";", "L" + LEGACY_SERIALIZER + ";");
                        }
                        changed = true;
                        count("RECORD implements " + RECIPE_SERIALIZER);
                    }
                }
            }
            String parent = superName;
            final String mappedSuper = rules.mapClass(superName);
            final String standIn = rules.mapParent(mappedSuper);
            if (standIn != null && !standIn.equals(mappedSuper) && !standIn.equals(name)) {
                parent = standIn;
                parentFrom = superName;
                parentTo = standIn;
                if (sig != null) {
                    sig = parentSignature(sig, standIn);
                }
                changed = true;
                count("PARENT " + mappedSuper);
            }
            super.visit(version, access, name, sig, parent, itfs);
        }

        @Override
        public MethodVisitor visitMethod(final int access, final String name, final String descriptor, final String signature,
                final String[] exceptions) {
            String actual = name;
            if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0 && !name.startsWith("<")
                    && (overridesFinal(className, name, rules.mapMethodDesc(descriptor))
                    || overridesStatic(className, name, rules.mapMethodDesc(descriptor)))) {
                actual = "legacy$" + name;
                changed = true;
                count("FINAL " + name + descriptor);
            }
            int acc = access;
            if ((access & (Opcodes.ACC_PROTECTED | Opcodes.ACC_STATIC)) == Opcodes.ACC_PROTECTED && !name.startsWith("<")
                    && publicInGameInterface(className, name, rules.mapMethodDesc(descriptor))) {
                acc = (access & ~Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
                changed = true;
                count("PUBLIC " + name + descriptor);
            }
            final Calls calls = new Calls(super.visitMethod(acc, actual, descriptor, signature, exceptions), this);
            calls.announce = modClass && "<init>".equals(name);
            calls.returnsSerializer = serializerIsRecord()
                    && ("L" + RECIPE_SERIALIZER + ";").equals(Type.getReturnType(rules.mapMethodDesc(descriptor)).getDescriptor());
            return calls;
        }

        @Override
        public org.objectweb.asm.AnnotationVisitor visitAnnotation(final String descriptor, final boolean visible) {
            if ("Lnet/minecraftforge/fml/common/Mod;".equals(descriptor) && !subscribers.isEmpty()) {
                modClass = true;
            }
            return super.visitAnnotation(descriptor, visible);
        }

        String newHelper(final String type, final String desc, final String targetDesc) {
            final String key = "n " + type + desc;
            final MethodNode existing = helpers.get(key);
            if (existing != null) {
                return existing.name;
            }
            final String helper = "legacy$new$" + helpers.size();
            final MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, helper,
                    desc.substring(0, desc.length() - 1) + "L" + type + ";", null, null);
            m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, type));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            int slot = 0;
            for (final Type arg : Type.getArgumentTypes(desc)) {
                m.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
                slot += arg.getSize();
            }
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", targetDesc, false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            helpers.put(key, m);
            return helper;
        }

        String dropReceiver(final String callOwner, final String declaring, final String name, final String desc) {
            final String key = "r " + callOwner + " " + declaring + " " + name + desc;
            final MethodNode existing = helpers.get(key);
            if (existing != null) {
                return existing.name;
            }
            final String helper = "legacy$static$" + name + "$" + helpers.size();
            final MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, helper,
                    "(L" + callOwner + ";" + desc.substring(1), null, null);
            int slot = 1;
            for (final Type arg : Type.getArgumentTypes(desc)) {
                m.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
                slot += arg.getSize();
            }
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, declaring, name, desc, isInterface(declaring)));
            m.instructions.add(new InsnNode(Type.getReturnType(desc).getOpcode(Opcodes.IRETURN)));
            helpers.put(key, m);
            return helper;
        }

        String helper(final Rules.MethodRule rule, final String callOwner, final boolean special) {
            final String key = (special ? "s " : "v ") + callOwner + " " + rule.owner() + " " + rule.name() + rule.desc();
            final MethodNode existing = helpers.get(key);
            if (existing != null) {
                return existing.name;
            }
            final String name = "legacy$" + (special ? "super$" : "call$") + rule.name().replace('<', '_').replace('>', '_') + "$" + helpers.size();
            final Type[] oldArgs = Type.getArgumentTypes(rule.desc());
            final Type oldRet = Type.getReturnType(rule.desc());
            final boolean ownerItf = isInterface(callOwner);
            final MethodNode m;
            int slot;
            if (special) {
                m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, name, rule.desc(), null, null);
                slot = 1;
            } else {
                m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name,
                        "(L" + callOwner + ";" + rule.desc().substring(1), null, null);
                slot = 1;
            }
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            final int[] oldSlots = new int[oldArgs.length];
            for (int i = 0; i < oldArgs.length; i++) {
                oldSlots[i] = slot;
                slot += oldArgs[i].getSize();
            }
            int at = 0;
            for (final Rules.Conv conv : rule.args()) {
                if (conv == null) {
                    if (at < oldArgs.length) {
                        m.instructions.add(new VarInsnNode(oldArgs[at].getOpcode(Opcodes.ILOAD), oldSlots[at]));
                        at++;
                    }
                    continue;
                }
                final StringBuilder desc = new StringBuilder("(");
                for (final Type type : conv.oldTypes()) {
                    m.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), oldSlots[at]));
                    desc.append(type.getDescriptor());
                    at++;
                }
                desc.append(')').append(conv.newType().getDescriptor());
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, conv.toNewOwner(), conv.toNewName(), desc.toString(),
                        isInterface(conv.toNewOwner())));
            }
            final int op = special ? Opcodes.INVOKESPECIAL : ownerItf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
            m.instructions.add(new MethodInsnNode(op, callOwner, rule.newName(), rule.newDesc(), ownerItf));
            if (rule.ret() != null) {
                final String[] back = rule.ret().toOld().get(0);
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, back[0], back[1],
                        "(" + rule.ret().newType().getDescriptor() + ")" + oldRet.getDescriptor(), isInterface(back[0])));
            }
            m.instructions.add(new InsnNode(oldRet.getOpcode(Opcodes.IRETURN)));
            helpers.put(key, m);
            return name;
        }
    }

    private static final Map<String, String> SPLIT_PARENTS = Map.of(
            "net/minecraft/world/entity/vehicle/boat/Boat", "net/minecraft/world/entity/vehicle/boat/AbstractBoat");

    private String widerOwner(final String owner, final String name, final String desc) {
        final String wider = SPLIT_PARENTS.get(owner);
        if (wider == null) {
            return null;
        }
        final ClassModel.Info info = model.info(owner);
        return info == null || info.methods().containsKey(name + " " + desc) || !model.method(wider, name, desc).found() ? null : wider;
    }

    private boolean overridesStatic(final String cls, final String name, final String desc) {
        final String key = name + " " + desc;
        for (final String type : supertypes(rules.mapClass(cls))) {
            final ClassModel.Info info = model.info(type);
            if (type.equals(cls) || info == null || !info.game()) {
                continue;
            }
            final Integer access = info.methods().get(key);
            if (access != null && !info.isInterface() && (access & Opcodes.ACC_STATIC) != 0 && (access & Opcodes.ACC_PRIVATE) == 0) {
                return true;
            }
        }
        return false;
    }

    private boolean overridesFinal(final String cls, final String name, final String desc) {
        final String key = name + " " + desc;
        for (final String type : supertypes(rules.mapClass(cls))) {
            final ClassModel.Info info = model.info(type);
            if (type.equals(cls) || info == null || !info.game()) {
                continue;
            }
            final Integer access = info.methods().get(key);
            if (access != null && (access & Opcodes.ACC_FINAL) != 0 && (access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0
                    && rules.method(type, name, desc) == null) {
                return true;
            }
        }
        return false;
    }

    private static final Map<String, String> VANILLA_TAGS = Map.ofEntries(
            Map.entry("net/minecraft/tags/ItemTags", "item"),
            Map.entry("net/minecraft/tags/BlockTags", "block"),
            Map.entry("net/minecraft/tags/EntityTypeTags", "entity_type"),
            Map.entry("net/minecraft/tags/FluidTags", "fluid"),
            Map.entry("net/minecraft/tags/BiomeTags", "worldgen/biome"),
            Map.entry("net/minecraft/tags/DamageTypeTags", "damage_type"),
            Map.entry("net/minecraft/tags/EnchantmentTags", "enchantment"),
            Map.entry("net/minecraft/tags/GameEventTags", "game_event"),
            Map.entry("net/minecraft/tags/StructureTags", "worldgen/structure"),
            Map.entry("net/minecraft/tags/PoiTypeTags", "point_of_interest_type"));

    private String missingVanillaTag(final String owner, final String name, final String desc) {
        final String registry = VANILLA_TAGS.get(owner);
        return registry != null && "Lnet/minecraft/tags/TagKey;".equals(desc) && model.field(owner, name, desc).missing() ? registry : null;
    }

    private String missingRegistry(final String owner, final String name, final String desc) {
        if ("net/minecraft/core/registries/Registries".equals(owner) && "Lnet/minecraft/resources/ResourceKey;".equals(desc)) {
            return model.field(owner, name, desc).missing() ? "missingRegistryKey" : null;
        }
        if ("net/minecraft/core/registries/BuiltInRegistries".equals(owner) && "Lnet/minecraft/core/Registry;".equals(desc)) {
            return model.field(owner, name, desc).missing() ? "missingRegistry" : null;
        }
        return null;
    }

    private String missingGameConstant(final String owner, final String name, final String desc) {
        if ("net/minecraft/world/level/block/Blocks".equals(owner) && "Lnet/minecraft/world/level/block/Block;".equals(desc)) {
            return model.field(owner, name, desc).missing() ? "gameBlock" : null;
        }
        if ("net/minecraft/world/item/Items".equals(owner) && "Lnet/minecraft/world/item/Item;".equals(desc)) {
            return model.field(owner, name, desc).missing() ? "gameItem" : null;
        }
        if ("net/minecraftforge/common/ToolActions".equals(owner)) {
            if ("Lnet/minecraftforge/common/ToolAction;".equals(desc)) {
                return model.field(owner, name, desc).missing() ? "toolAction" : null;
            }
            if ("Ljava/util/Set;".equals(desc)) {
                return model.field(owner, name, desc).missing() ? "toolActions" : null;
            }
        }
        return null;
    }

    private String holderField(final String owner, final String name, final String desc) {
        if (!desc.startsWith("L") || desc.startsWith("Lnet/minecraft/core/Holder") || "Ljava/lang/Object;".equals(desc)
                || !model.field(owner, name, desc).missing()) {
            return null;
        }
        for (final String type : supertypes(owner)) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            for (final String candidate : List.of("Lnet/minecraft/core/Holder$Reference;", "Lnet/minecraft/core/Holder;")) {
                if (info.fields().containsKey(name + " " + candidate)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private String narrowedField(final String owner, final String name, final String desc) {
        if (!desc.startsWith("L") || "Ljava/lang/Object;".equals(desc) || !model.field(owner, name, desc).missing()) {
            return null;
        }
        final String oldType = desc.substring(1, desc.length() - 1);
        for (final String type : supertypes(owner)) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            String found = null;
            for (final String key : info.fields().keySet()) {
                if (key.startsWith(name + " L")) {
                    final String candidate = key.substring(name.length() + 1);
                    if (model.isAssignable(oldType, candidate.substring(1, candidate.length() - 1))) {
                        if (found != null && !found.equals(candidate)) {
                            return null;
                        }
                        found = candidate;
                    }
                }
            }
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private String fieldReader(final String owner, final String name, final String desc, final String current) {
        final ClassModel.Lookup lookup = model.field(owner, name, desc);
        if (owner.startsWith("java/") || !lookup.found() || !lookup.owner().game()) {
            return null;
        }
        final ClassModel.Info declaring = lookup.owner();
        final Integer access = declaring.fields().get(name + " " + desc);
        if (access == null || accessible(declaring.name(), access, current)) {
            return null;
        }
        for (final String type : supertypes(owner)) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            final Integer method = info.methods().get(name + " ()" + desc);
            if (method != null && (method & Opcodes.ACC_PUBLIC) != 0 && (method & Opcodes.ACC_STATIC) == 0) {
                return name;
            }
        }
        final String getter = "get" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
        final Set<String> getters = new HashSet<>();
        for (final String type : supertypes(owner)) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            for (final Map.Entry<String, Integer> entry : info.methods().entrySet()) {
                final String signature = entry.getKey();
                if (!signature.startsWith("get") || !signature.endsWith(" ()" + desc)
                        || (entry.getValue() & Opcodes.ACC_PUBLIC) == 0 || (entry.getValue() & Opcodes.ACC_STATIC) != 0) {
                    continue;
                }
                getters.add(signature.substring(0, signature.indexOf(' ')));
            }
        }
        if (getters.size() == 1 && getter.equals(getters.iterator().next())) {
            return getter;
        }
        return "Z".equals(desc) ? publicInstanceMethod(owner, "is" + Character.toUpperCase(name.charAt(0)) + name.substring(1), "()Z") : null;
    }

    private String fieldWriter(final String owner, final String name, final String desc, final String current) {
        final ClassModel.Lookup lookup = model.field(owner, name, desc);
        if (owner.startsWith("java/") || !lookup.found() || !lookup.owner().game()) {
            return null;
        }
        final ClassModel.Info declaring = lookup.owner();
        final Integer access = declaring.fields().get(name + " " + desc);
        if (access == null || accessible(declaring.name(), access, current)) {
            return null;
        }
        return publicInstanceMethod(owner, "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1), "(" + desc + ")V");
    }

    private String publicInstanceMethod(final String owner, final String name, final String desc) {
        for (final String type : supertypes(owner)) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            final Integer method = info.methods().get(name + " " + desc);
            if (method != null && (method & Opcodes.ACC_PUBLIC) != 0 && (method & Opcodes.ACC_STATIC) == 0) {
                return name;
            }
        }
        return null;
    }

    private String widenedField(final String owner, final String name, final String desc) {
        if (!"F".equals(desc) || owner.startsWith("java/") || !model.field(owner, name, desc).missing()) {
            return null;
        }
        final ClassModel.Lookup wide = model.field(owner, name, "D");
        return wide.found() && wide.owner().game() ? "D" : null;
    }

    private boolean accessible(final String declaring, final int access, final String current) {
        if (declaring.equals(current) || (access & Opcodes.ACC_PUBLIC) != 0) {
            return true;
        }
        if ((access & Opcodes.ACC_PRIVATE) != 0) {
            return false;
        }
        if (samePackage(declaring, current)) {
            return true;
        }
        return (access & Opcodes.ACC_PROTECTED) != 0 && model.isAssignable(declaring, current);
    }

    private static boolean samePackage(final String a, final String b) {
        return packageOf(a).equals(packageOf(b));
    }

    private String transformedAccess(final ClassModel.Lookup lookup, final String key, final boolean field, final boolean isStatic,
            final String site, final String current) {
        if (!lookup.found() || !lookup.owner().game()) {
            return null;
        }
        final String declaring = lookup.owner().name();
        if (declaring.startsWith("java/") || declaring.startsWith("javax/") || declaring.startsWith("jdk/") || declaring.startsWith("sun/")) {
            return null;
        }
        final Integer access = (field ? lookup.owner().fields() : lookup.owner().methods()).get(key);
        if (access == null || ((access & Opcodes.ACC_STATIC) != 0) != isStatic) {
            return null;
        }
        if (!accessible(declaring, access, current)) {
            return declaring;
        }
        final boolean protectedOnly = (access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) == Opcodes.ACC_PROTECTED;
        if (protectedOnly && !isStatic && !declaring.equals(current) && !samePackage(declaring, current)
                && !model.isAssignable(current, site)) {
            return declaring;
        }
        return null;
    }

    private static String packageOf(final String internalName) {
        final int slash = internalName.lastIndexOf('/');
        return slash < 0 ? "" : internalName.substring(0, slash);
    }

    private String loosenedMethod(final String owner, final String name, final String desc, final boolean isStatic) {
        if (owner.startsWith("java/") || !model.method(owner, name, desc).missing()) {
            return null;
        }
        final Type[] oldArgs = Type.getArgumentTypes(desc);
        final Type oldRet = Type.getReturnType(desc);
        final List<String> types = "<init>".equals(name) ? List.of(owner) : supertypes(owner);
        for (final String type : types) {
            final ClassModel.Info info = model.info(type);
            if (info == null || !info.game()) {
                continue;
            }
            String found = null;
            for (final Map.Entry<String, Integer> entry : info.methods().entrySet()) {
                final String key = entry.getKey();
                if (!key.startsWith(name + " (") || ((entry.getValue() & Opcodes.ACC_STATIC) != 0) != isStatic) {
                    continue;
                }
                final String candidate = key.substring(name.length() + 1);
                final Type[] args = Type.getArgumentTypes(candidate);
                if (args.length != oldArgs.length || !fits(Type.getReturnType(candidate), oldRet)) {
                    continue;
                }
                boolean ok = true;
                for (int i = 0; i < args.length && ok; i++) {
                    ok = fits(oldArgs[i], args[i]);
                }
                if (ok) {
                    if (found != null && !found.equals(candidate)) {
                        return null;
                    }
                    found = candidate;
                }
            }
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private boolean fits(final Type from, final Type to) {
        if (from.equals(to)) {
            return true;
        }
        if (from.getSort() != Type.OBJECT || to.getSort() != Type.OBJECT || "java/lang/Object".equals(from.getInternalName())) {
            return false;
        }
        return model.isAssignable(to.getInternalName(), from.getInternalName());
    }

    private String staticNow(final String owner, final String name, final String desc) {
        final ClassModel.Lookup lookup = model.method(owner, name, desc);
        if (!lookup.found() || !lookup.owner().game()) {
            return null;
        }
        final Integer access = lookup.owner().methods().get(name + " " + desc);
        return access != null && (access & Opcodes.ACC_STATIC) != 0 ? lookup.owner().name() : null;
    }

    private boolean isInterface(final String name) {
        final ClassModel.Info info = model.info(name);
        return info != null && info.isInterface();
    }

    private final class Calls extends MethodVisitor {
        private static final int TEMP_LOCAL_BASE = 512;
        private final Rewriter owner;
        private final java.util.ArrayDeque<NewSite> pendingNews = new java.util.ArrayDeque<>();
        private String lambdaEvent;
        boolean announce;
        boolean returnsSerializer;

        Calls(final MethodVisitor next, final Rewriter owner) {
            super(Opcodes.ASM9, next);
            this.owner = owner;
        }

        @Override
        public void visitMethodInsn(final int opcode, final String callOwner, final String name, final String desc, final boolean itf) {
            final String event = lambdaEvent;
            lambdaEvent = null;
            if (callOwner.startsWith("[")) {
                flush();
                super.visitMethodInsn(opcode, callOwner, name, desc, itf);
                return;
            }
            if (opcode == Opcodes.INVOKESPECIAL && owner.parentFrom != null && callOwner.equals(owner.parentFrom)) {
                owner.changed = true;
                lambdaEvent = event;
                visitMethodInsn(opcode, owner.parentTo, name, desc, false);
                return;
            }
            final String wider = opcode == Opcodes.INVOKEVIRTUAL ? widerOwner(rules.mapClass(callOwner), name, rules.mapMethodDesc(desc)) : null;
            if (wider != null) {
                owner.changed = true;
                owner.needsFrames = true;
                count("WIDER " + wider + "." + name);
                lambdaEvent = event;
                visitMethodInsn(opcode, wider, name, desc, itf);
                return;
            }
            final String newOwner = rules.mapClass(callOwner);
            final String newDesc = rules.mapMethodDesc(desc);
            flush();
            final NewSite site = pendingNews.peek();
            if (site != null && site.dup && opcode == Opcodes.INVOKESPECIAL && "<init>".equals(name) && callOwner.equals(site.type)) {
                pendingNews.pop();
                owner.changed = true;
                owner.needsFrames = true;
                final Rules.MethodRule ctor = rules.method(newOwner, name, newDesc);
                if (ctor != null && ctor.kind() == Rules.Kind.STATIC) {
                    count("STATIC " + newOwner + ".<init>" + newDesc);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, ctor.newOwner(), ctor.newName(), ctor.newDesc(), isInterface(ctor.newOwner()));
                } else {
                    final String loosened = loosenedMethod(newOwner, name, newDesc, false);
                    final String helper = owner.newHelper(newOwner, newDesc, loosened == null ? newDesc : loosened);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, owner.className, helper, newDesc.substring(0, newDesc.length() - 1) + "L" + newOwner + ";",
                            owner.classIsInterface);
                }
                return;
            }
            if (opcode == Opcodes.INVOKESPECIAL && "<init>".equals(name)) {
                final Rules.MethodRule ctor = rules.superConstructor(newOwner, newDesc);
                if (ctor != null) {
                    owner.changed = true;
                    owner.needsFrames = true;
                    count("SUPER " + ctor.owner() + ".<init>" + newDesc);
                    superArguments(ctor);
                    super.visitMethodInsn(Opcodes.INVOKESPECIAL, callOwner, name, ctor.newDesc(), itf);
                    return;
                }
            }
            final Rules.MethodRule superRule = opcode == Opcodes.INVOKESPECIAL && !"<init>".equals(name)
                    ? resolveSuperCall(newOwner, name, newDesc) : null;
            if (superRule != null) {
                if (legacyDeclares(newOwner, name, newDesc)) {
                    super.visitMethodInsn(opcode, callOwner, name, desc, itf);
                    return;
                }
                owner.changed = true;
                count("SUPERCALL " + superRule.owner() + "." + superRule.name() + superRule.desc());
                super.visitMethodInsn(Opcodes.INVOKESTATIC, superRule.newOwner(), superRule.newName(), superRule.newDesc(),
                        isInterface(superRule.newOwner()));
                return;
            }
            final Rules.MethodRule rule = "<init>".equals(name) ? null : resolveMethod(newOwner, name, newDesc);
            if (rule == null) {
                final String declaring = (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE) ? staticNow(newOwner, name, newDesc) : null;
                if (declaring != null) {
                    owner.changed = true;
                    count("RECEIVER " + newOwner + "." + name + newDesc);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, owner.className, owner.dropReceiver(newOwner, declaring, name, newDesc),
                            "(L" + newOwner + ";" + newDesc.substring(1), owner.classIsInterface);
                    return;
                }
                final String loosened = loosenedMethod(newOwner, name, newDesc, opcode == Opcodes.INVOKESTATIC);
                if (loosened != null) {
                    owner.changed = true;
                    count("LOOSEN " + newOwner + "." + name + newDesc);
                    super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, name, loosened, fixItf(opcode, newOwner, itf));
                    return;
                }
                if (opcode != Opcodes.INVOKESPECIAL && owner.version >= Opcodes.V1_7) {
                    final boolean isStatic = opcode == Opcodes.INVOKESTATIC;
                    final String opener = transformedAccess(model.method(newOwner, name, newDesc), name + " " + newDesc, false,
                            isStatic, newOwner, rules.mapClass(owner.className));
                    if (opener != null) {
                        opened(isStatic ? ACCESS_STATIC : ACCESS_VIRTUAL, opener, name,
                                isStatic ? desc : "(L" + callOwner + ";" + desc.substring(1));
                        return;
                    }
                }
                super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, name, desc, fixItf(opcode, newOwner, itf));
                return;
            }
            if (opcode == Opcodes.INVOKESPECIAL && rule.kind() == Rules.Kind.STATIC && !"<init>".equals(name)
                    && model.method(newOwner, name, newDesc).found()) {
                super.visitMethodInsn(opcode, callOwner, name, desc, itf);
                return;
            }
            if (rule.kind() == Rules.Kind.STATIC && (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE)
                    && legacyDeclares(newOwner, name, newDesc)) {
                count("KEEP " + rule.owner() + "." + rule.name() + rule.desc());
                final String kept = overridesStatic(model.method(newOwner, name, newDesc).owner().name(), name, newDesc) ? "legacy$" + name : name;
                super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, kept, desc, fixItf(opcode, newOwner, itf));
                return;
            }
            owner.changed = true;
            count(rule.kind() + " " + rule.owner() + "." + rule.name() + rule.desc());
            switch (rule.kind()) {
                case RENAME -> super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, rule.newName(), desc, fixItf(opcode, newOwner, itf));
                case CALL -> super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, rule.newName(), rule.newDesc(),
                        fixItf(opcode, newOwner, itf));
                case STATIC -> {
                    if (opcode != Opcodes.INVOKESTATIC && Type.getArgumentTypes(rule.newDesc()).length == Type.getArgumentTypes(newDesc).length) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, owner.className,
                                owner.dropReceiver(newOwner, rule.newOwner(), rule.newName(), rule.newDesc()),
                                "(L" + newOwner + ";" + rule.newDesc().substring(1), owner.classIsInterface);
                    } else {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, rule.newOwner(), rule.newName(), rule.newDesc(), isInterface(rule.newOwner()));
                    }
                }
                case LISTENER -> {
                    if (event != null) {
                        super.visitLdcInsn(Type.getObjectType(rules.mapClass(event)));
                    } else {
                        super.visitInsn(Opcodes.ACONST_NULL);
                    }
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, rule.newOwner(), rule.newName(), rule.newDesc(), isInterface(rule.newOwner()));
                }
                case ADAPT -> {
                    final boolean plain = rule.ret() == null && rule.args().stream().allMatch(java.util.Objects::isNull);
                    if (plain) {
                        super.visitMethodInsn(fixOpcode(opcode, newOwner), callOwner, rule.newName(), rule.newDesc(), fixItf(opcode, newOwner, itf));
                    } else if (opcode == Opcodes.INVOKESPECIAL) {
                        final String helper = owner.helper(rule, newOwner, true);
                        super.visitMethodInsn(Opcodes.INVOKESPECIAL, owner.className, helper, rule.desc(), owner.classIsInterface);
                    } else if (opcode == Opcodes.INVOKESTATIC) {
                        super.visitMethodInsn(opcode, callOwner, name, desc, itf);
                    } else {
                        final String helper = owner.helper(rule, newOwner, false);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, owner.className, helper, "(L" + newOwner + ";" + rule.desc().substring(1),
                                owner.classIsInterface);
                    }
                }
            }
        }

        private void superArguments(final Rules.MethodRule rule) {
            final Type[] oldArgs = Type.getArgumentTypes(rule.desc());
            final int[] slots = new int[oldArgs.length];
            int temp = TEMP_LOCAL_BASE;
            for (int i = oldArgs.length - 1; i >= 0; i--) {
                slots[i] = temp;
                super.visitVarInsn(oldArgs[i].getOpcode(Opcodes.ISTORE), temp);
                temp += oldArgs[i].getSize();
            }
            if (Type.getArgumentTypes(rule.newDesc()).length == 0) {
                return;
            }
            int at = 0;
            for (final Rules.Conv conv : rule.args()) {
                if (conv == null) {
                    super.visitVarInsn(oldArgs[at].getOpcode(Opcodes.ILOAD), slots[at]);
                    at++;
                    continue;
                }
                final StringBuilder desc = new StringBuilder("(");
                for (final Type type : conv.oldTypes()) {
                    super.visitVarInsn(oldArgs[at].getOpcode(Opcodes.ILOAD), slots[at]);
                    desc.append(oldArgs[at].getDescriptor());
                    at++;
                }
                desc.append(')').append(conv.newType().getDescriptor());
                super.visitMethodInsn(Opcodes.INVOKESTATIC, conv.toNewOwner(), conv.toNewName(), desc.toString(),
                        isInterface(conv.toNewOwner()));
            }
        }

        private int fixOpcode(final int opcode, final String newOwner) {
            if (opcode != Opcodes.INVOKEVIRTUAL && opcode != Opcodes.INVOKEINTERFACE) {
                return opcode;
            }
            final ClassModel.Info info = model.info(newOwner);
            if (info == null || !info.game()) {
                return opcode;
            }
            if (info.isInterface() && opcode == Opcodes.INVOKEVIRTUAL) {
                owner.changed = true;
                return Opcodes.INVOKEINTERFACE;
            }
            if (!info.isInterface() && opcode == Opcodes.INVOKEINTERFACE) {
                owner.changed = true;
                return Opcodes.INVOKEVIRTUAL;
            }
            return opcode;
        }

        private boolean fixItf(final int opcode, final String newOwner, final boolean itf) {
            final ClassModel.Info info = model.info(newOwner);
            if (info == null || !info.game()) {
                return itf;
            }
            return info.isInterface();
        }

        private void opened(final int kind, final String declaring, final String name, final String desc) {
            owner.changed = true;
            count("ACCESS " + declaring + "." + name);
            super.visitInvokeDynamicInsn(name, desc, ACCESS_BOOTSTRAP, kind, declaring);
        }

        @Override
        public void visitFieldInsn(final int opcode, final String fieldOwner, final String name, final String desc) {
            lambdaEvent = null;
            flush();
            final String newOwner = rules.mapClass(fieldOwner);
            final String newDesc = rules.mapDesc(desc);
            if ((opcode == Opcodes.PUTFIELD || opcode == Opcodes.PUTSTATIC) && ("L" + RECIPE_SERIALIZER + ";").equals(newDesc)
                    && serializerIsRecord()) {
                owner.changed = true;
                count("RECORD store " + RECIPE_SERIALIZER);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, RECIPES, "serializer", "(Ljava/lang/Object;)L" + RECIPE_SERIALIZER + ";", false);
            }
            if (opcode == Opcodes.PUTFIELD) {
                final Rules.FieldRule write = resolveFieldWrite(newOwner, name, newDesc);
                if (write != null) {
                    owner.changed = true;
                    count("PUTFIELD " + write.owner() + "." + name);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, write.hookOwner(), write.hookName(), write.hookDesc(), false);
                    return;
                }
            }
            final Rules.FieldRule rule = resolveField(newOwner, name, newDesc);
            if (rule == null) {
                final String narrowed = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC ? narrowedField(newOwner, name, newDesc) : null;
                if (narrowed != null) {
                    owner.changed = true;
                    count("NARROW " + newOwner + "." + name);
                    super.visitFieldInsn(opcode, fieldOwner, name, narrowed);
                    return;
                }
                final String registryHook = opcode == Opcodes.GETSTATIC ? missingRegistry(newOwner, name, newDesc) : null;
                if (registryHook != null) {
                    owner.changed = true;
                    count("REGISTRY " + newOwner + "." + name);
                    super.visitLdcInsn(name);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyHooks", registryHook,
                            "(Ljava/lang/String;)" + newDesc, false);
                    return;
                }
                final String constant = opcode == Opcodes.GETSTATIC ? missingGameConstant(newOwner, name, newDesc) : null;
                if (constant != null) {
                    owner.changed = true;
                    count("CONSTANT " + newOwner + "." + name);
                    super.visitLdcInsn(name);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyHooks", constant,
                            "(Ljava/lang/String;)" + newDesc, false);
                    return;
                }
                final String tagRegistry = opcode == Opcodes.GETSTATIC ? missingVanillaTag(newOwner, name, newDesc) : null;
                if (tagRegistry != null) {
                    owner.changed = true;
                    count("TAG " + newOwner + "." + name);
                    super.visitLdcInsn(tagRegistry);
                    super.visitLdcInsn(name);
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyHooks", "vanillaTag",
                            "(Ljava/lang/String;Ljava/lang/String;)Lnet/minecraft/tags/TagKey;", false);
                    return;
                }
                final String holder = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC ? holderField(newOwner, name, newDesc) : null;
                if (holder != null) {
                    owner.changed = true;
                    owner.needsFrames = true;
                    count("HOLDER " + newOwner + "." + name);
                    super.visitFieldInsn(opcode, fieldOwner, name, holder);
                    super.visitMethodInsn(Opcodes.INVOKEINTERFACE, "net/minecraft/core/Holder", "value", "()Ljava/lang/Object;", true);
                    super.visitTypeInsn(Opcodes.CHECKCAST, Type.getType(newDesc).getInternalName());
                    return;
                }
                if (opcode == Opcodes.GETFIELD) {
                    final String reader = fieldReader(newOwner, name, newDesc, rules.mapClass(owner.className));
                    if (reader != null) {
                        owner.changed = true;
                        count("ACCESSOR " + newOwner + "." + reader);
                        final boolean itf = isInterface(newOwner);
                        super.visitMethodInsn(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, fieldOwner, reader, "()" + newDesc, itf);
                        return;
                    }
                }
                if (opcode == Opcodes.PUTFIELD) {
                    final String writer = fieldWriter(newOwner, name, newDesc, rules.mapClass(owner.className));
                    if (writer != null) {
                        owner.changed = true;
                        count("MUTATOR " + newOwner + "." + writer);
                        final boolean itf = isInterface(newOwner);
                        super.visitMethodInsn(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, fieldOwner, writer, "(" + newDesc + ")V", itf);
                        return;
                    }
                }
                final String widened = widenedField(newOwner, name, newDesc);
                if (widened != null) {
                    owner.changed = true;
                    count("WIDEN " + newOwner + "." + name);
                    final boolean read = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC;
                    if (!read) {
                        super.visitInsn(Opcodes.F2D);
                    }
                    super.visitFieldInsn(opcode, fieldOwner, name, widened);
                    if (read) {
                        super.visitInsn(Opcodes.D2F);
                    }
                    return;
                }
                if (owner.version >= Opcodes.V1_7) {
                    final boolean isStatic = opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC;
                    final String declaring = transformedAccess(model.field(newOwner, name, newDesc), name + " " + newDesc, true,
                            isStatic, newOwner, rules.mapClass(owner.className));
                    if (declaring != null) {
                        switch (opcode) {
                            case Opcodes.GETFIELD -> opened(ACCESS_GET, declaring, name, "(L" + fieldOwner + ";)" + desc);
                            case Opcodes.PUTFIELD -> opened(ACCESS_PUT, declaring, name, "(L" + fieldOwner + ";" + desc + ")V");
                            case Opcodes.GETSTATIC -> opened(ACCESS_GET_STATIC, declaring, name, "()" + desc);
                            default -> opened(ACCESS_PUT_STATIC, declaring, name, "(" + desc + ")V");
                        }
                        return;
                    }
                }
                super.visitFieldInsn(opcode, fieldOwner, name, desc);
                return;
            }
            switch (rule.kind()) {
                case RENAME -> {
                    owner.changed = true;
                    count("FRENAME " + rule.owner() + "." + name);
                    super.visitFieldInsn(opcode, rule.hookOwner().equals(rule.owner()) ? fieldOwner : rule.hookOwner(), rule.hookName(), desc);
                }
                case GETFIELD -> {
                    if (opcode == Opcodes.GETFIELD) {
                        owner.changed = true;
                        count("GETFIELD " + rule.owner() + "." + name);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, rule.hookOwner(), rule.hookName(), rule.hookDesc(), false);
                    } else {
                        super.visitFieldInsn(opcode, fieldOwner, name, desc);
                    }
                }
                case GETSTATIC -> {
                    if (opcode == Opcodes.GETSTATIC) {
                        owner.changed = true;
                        count("GETSTATIC " + rule.owner() + "." + name);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, rule.hookOwner(), rule.hookName(), rule.hookDesc(), false);
                    } else {
                        super.visitFieldInsn(opcode, fieldOwner, name, desc);
                    }
                }
            }
        }

        @Override
        public void visitInvokeDynamicInsn(final String name, String descriptor, final Handle bsm, final Object... args) {
            flush();
            lambdaEvent = null;
            Object[] arguments = args;
            if ("java/lang/invoke/LambdaMetafactory".equals(bsm.getOwner())
                    && ("metafactory".equals(bsm.getName()) || "altMetafactory".equals(bsm.getName()))) {
                for (int i = 0; i < args.length; i++) {
                    if (!(args[i] instanceof Handle handle)) {
                        continue;
                    }
                    final Handle rewritten = methodHandle(handle);
                    if (rewritten == null) {
                        continue;
                    }
                    if (arguments == args) {
                        arguments = args.clone();
                    }
                    arguments[i] = rewritten;
                    descriptor = boundReceiver(descriptor, handle, rewritten);
                }
                final String adapted = lambdaAdapter(name, descriptor, arguments);
                if (adapted != null) {
                    descriptor = adapted;
                }
            }
            super.visitInvokeDynamicInsn(name, descriptor, bsm, arguments);
            if ("java/lang/invoke/LambdaMetafactory".equals(bsm.getOwner()) && arguments.length >= 3 && arguments[2] instanceof Type instantiated
                    && descriptor.endsWith(")Ljava/util/function/Consumer;")) {
                final Type[] params = instantiated.getArgumentTypes();
                if (params.length == 1 && params[0].getSort() == Type.OBJECT) {
                    lambdaEvent = params[0].getInternalName();
                }
            }
        }

        private String boundReceiver(final String descriptor, final Handle old, final Handle rewritten) {
            if (rewritten.getTag() != Opcodes.H_INVOKESTATIC || old.getTag() == Opcodes.H_INVOKESTATIC || "<init>".equals(old.getName())) {
                return descriptor;
            }
            final Type[] captured = Type.getArgumentTypes(descriptor);
            final Type[] hook = Type.getArgumentTypes(rewritten.getDesc());
            if (captured.length == 0 || hook.length == 0 || captured[0].getSort() != Type.OBJECT || captured[0].equals(hook[0])) {
                return descriptor;
            }
            count("HANDLE bound receiver " + rewritten.getOwner() + "." + rewritten.getName());
            captured[0] = hook[0];
            return Type.getMethodDescriptor(Type.getReturnType(descriptor), captured);
        }

        private String lambdaAdapter(final String name, final String descriptor, final Object[] arguments) {
            if (arguments.length < 1 || !(arguments[0] instanceof Type sam)) {
                return null;
            }
            final Type made = Type.getReturnType(descriptor);
            if (made.getSort() != Type.OBJECT) {
                return null;
            }
            final String iface = rules.mapClass(made.getInternalName());
            final String adapter = rules.lambdaAdapter(iface, name, rules.mapMethodDesc(sam.getDescriptor()));
            if (adapter == null) {
                return null;
            }
            owner.changed = true;
            count("LAMBDA " + iface + "." + name);
            return descriptor.substring(0, descriptor.lastIndexOf(')') + 1) + "L" + adapter + ";";
        }

        private Handle methodHandle(final Handle handle) {
            final int tag = handle.getTag();
            if (tag < Opcodes.H_INVOKEVIRTUAL || tag > Opcodes.H_INVOKEINTERFACE) {
                return null;
            }
            final String oldOwner = handle.getOwner();
            if (oldOwner.startsWith("[")) {
                return null;
            }
            final String newOwner = rules.mapClass(oldOwner);
            final String newDesc = rules.mapMethodDesc(handle.getDesc());
            final boolean constructor = "<init>".equals(handle.getName());
            final Rules.MethodRule rule = constructor ? rules.method(newOwner, handle.getName(), newDesc)
                    : resolveMethod(newOwner, handle.getName(), newDesc);
            if (rule == null) {
                return null;
            }
            if (rule.kind() == Rules.Kind.RENAME) {
                owner.changed = true;
                count("HANDLE RENAME " + rule.owner() + "." + rule.name());
                return new Handle(fixTag(tag, newOwner), newOwner, rule.newName(), newDesc, fixItf(tag, newOwner, handle.isInterface()));
            }
            if (rule.kind() == Rules.Kind.STATIC) {
                final String expected = constructor ? newDesc.substring(0, newDesc.length() - 1) + "L" + newOwner + ";"
                        : tag == Opcodes.H_INVOKESTATIC ? newDesc : "(L" + newOwner + ";" + newDesc.substring(1);
                final String widened = constructor || tag == Opcodes.H_INVOKESTATIC ? expected
                        : "(L" + rule.owner() + ";" + newDesc.substring(1);
                if (expected.equals(rule.newDesc()) || widened.equals(rule.newDesc()) || takesWider(expected, rule.newDesc())) {
                    owner.changed = true;
                    count("HANDLE STATIC " + rule.owner() + "." + rule.name());
                    return new Handle(Opcodes.H_INVOKESTATIC, rule.newOwner(), rule.newName(), rule.newDesc(),
                            isInterface(rule.newOwner()));
                }
            }
            count("HANDLE skipped " + rule.kind() + " " + rule.owner() + "." + rule.name());
            return null;
        }

        private boolean takesWider(final String expected, final String hook) {
            final Type[] want = Type.getArgumentTypes(expected);
            final Type[] have = Type.getArgumentTypes(hook);
            if (want.length != have.length || !fits(Type.getReturnType(hook), Type.getReturnType(expected))) {
                return false;
            }
            for (int i = 0; i < want.length; i++) {
                if (!fits(want[i], have[i])) {
                    return false;
                }
            }
            return true;
        }

        private int fixTag(final int tag, final String newOwner) {
            if (tag != Opcodes.H_INVOKEVIRTUAL && tag != Opcodes.H_INVOKEINTERFACE) {
                return tag;
            }
            final ClassModel.Info info = model.info(newOwner);
            if (info == null || !info.game()) {
                return tag;
            }
            if (info.isInterface() && tag == Opcodes.H_INVOKEVIRTUAL) {
                return Opcodes.H_INVOKEINTERFACE;
            }
            if (!info.isInterface() && tag == Opcodes.H_INVOKEINTERFACE) {
                return Opcodes.H_INVOKEVIRTUAL;
            }
            return tag;
        }

        @Override
        public void visitTypeInsn(final int opcode, final String type) {
            lambdaEvent = null;
            if (opcode == Opcodes.NEW && rules.hasConstructorHook(rules.mapClass(type))) {
                flush();
                pendingNews.push(new NewSite(type));
                return;
            }
            flush();
            if (opcode == Opcodes.INSTANCEOF && missingGameClass(rules.mapClass(type))) {
                owner.changed = true;
                owner.needsFrames = true;
                count("MISSING instanceof " + rules.mapClass(type));
                super.visitInsn(Opcodes.POP);
                super.visitInsn(Opcodes.ICONST_0);
                return;
            }
            if ((opcode == Opcodes.CHECKCAST || opcode == Opcodes.INSTANCEOF) && serializerIsRecord()) {
                final String mapped = rules.mapClass(type);
                if (RECIPE_SERIALIZER.equals(mapped)) {
                    owner.changed = true;
                    count("RECORD " + (opcode == Opcodes.CHECKCAST ? "cast to " : "instanceof ") + RECIPE_SERIALIZER);
                    if (opcode == Opcodes.CHECKCAST) {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, RECIPES, "serializer", "(Ljava/lang/Object;)L" + RECIPE_SERIALIZER + ";", false);
                    } else {
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, RECIPES, "isSerializer", "(Ljava/lang/Object;)Z", false);
                    }
                    return;
                }
                if (model.isLegacy(mapped) && model.isAssignable(RECIPE_SERIALIZER, mapped)
                        || mapped.equals("com/afterburner/loader/legacy/runtime/LegacySimpleCraftingRecipeSerializer")) {
                    owner.changed = true;
                    count("RECORD " + (opcode == Opcodes.CHECKCAST ? "cast to" : "instanceof") + " a 1.21 serializer class");
                    super.visitMethodInsn(Opcodes.INVOKESTATIC, RECIPES, "legacy", "(Ljava/lang/Object;)Ljava/lang/Object;", false);
                }
            }
            super.visitTypeInsn(opcode, type);
        }

        @Override
        public void visitInsn(final int opcode) {
            final NewSite site = pendingNews.peek();
            if (site != null && opcode == Opcodes.DUP && !site.dup) {
                site.dup = true;
                return;
            }
            lambdaEvent = null;
            flush();
            if (returnsSerializer && opcode == Opcodes.ARETURN) {
                owner.changed = true;
                count("RECORD return " + RECIPE_SERIALIZER);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, RECIPES, "serializer", "(Ljava/lang/Object;)L" + RECIPE_SERIALIZER + ";", false);
            }
            if (announce && opcode == Opcodes.RETURN) {
                owner.changed = true;
                count("SUBSCRIBERS " + owner.className);
                super.visitVarInsn(Opcodes.ALOAD, 0);
                super.visitLdcInsn(owner.subscribers);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyEvents", "constructed",
                        "(Ljava/lang/Object;Ljava/lang/String;)V", false);
            }
            super.visitInsn(opcode);
        }

        private void flush() {
            final NewSite site = pendingNews.peek();
            if (site == null || site.dup) {
                return;
            }
            pendingNews.pop();
            super.visitTypeInsn(Opcodes.NEW, site.type);
        }

        @Override
        public void visitIntInsn(final int opcode, final int operand) {
            lambdaEvent = null;
            flush();
            super.visitIntInsn(opcode, operand);
        }

        @Override
        public void visitVarInsn(final int opcode, final int varIndex) {
            lambdaEvent = null;
            flush();
            super.visitVarInsn(opcode, varIndex);
        }

        @Override
        public void visitJumpInsn(final int opcode, final Label label) {
            lambdaEvent = null;
            flush();
            super.visitJumpInsn(opcode, label);
        }

        @Override
        public void visitLabel(final Label label) {
            flush();
            super.visitLabel(label);
        }

        @Override
        public void visitLdcInsn(final Object value) {
            lambdaEvent = null;
            flush();
            if (value instanceof Type type && type.getSort() == Type.OBJECT && missingGameClass(rules.mapClass(type.getInternalName()))) {
                final String missing = rules.mapClass(type.getInternalName());
                owner.changed = true;
                count("MISSING " + missing + ".class");
                super.visitLdcInsn(missing);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, "com/afterburner/loader/legacy/runtime/LegacyMissing", "type",
                        "(Ljava/lang/String;)Ljava/lang/Class;", false);
                return;
            }
            super.visitLdcInsn(value);
        }

        private boolean missingGameClass(final String name) {
            return (name.startsWith("net/minecraft/") || name.startsWith("com/mojang/")) && !model.isLegacy(name) && model.info(name) == null;
        }

        @Override
        public void visitIincInsn(final int varIndex, final int increment) {
            lambdaEvent = null;
            flush();
            super.visitIincInsn(varIndex, increment);
        }

        @Override
        public void visitTableSwitchInsn(final int min, final int max, final Label dflt, final Label... labels) {
            lambdaEvent = null;
            flush();
            super.visitTableSwitchInsn(min, max, dflt, labels);
        }

        @Override
        public void visitLookupSwitchInsn(final Label dflt, final int[] keys, final Label[] labels) {
            lambdaEvent = null;
            flush();
            super.visitLookupSwitchInsn(dflt, keys, labels);
        }

        @Override
        public void visitMultiANewArrayInsn(final String descriptor, final int numDimensions) {
            lambdaEvent = null;
            flush();
            super.visitMultiANewArrayInsn(descriptor, numDimensions);
        }

        @Override
        public void visitMaxs(final int maxStack, final int maxLocals) {
            flush();
            super.visitMaxs(maxStack, maxLocals);
        }

        @Override
        public void visitEnd() {
            flush();
            super.visitEnd();
        }
    }

    private int addBridges(final ClassNode node) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 && node.methods.stream().noneMatch(m -> (m.access & Opcodes.ACC_ABSTRACT) == 0)) {
            return 0;
        }
        final List<Rules.MethodRule> candidates = new ArrayList<>();
        final List<Rules.BridgeRule> shaped = new ArrayList<>();
        for (final String type : supertypes(node.name)) {
            if (type.equals(node.name) || !model.isGame(type)) {
                continue;
            }
            final List<Rules.MethodRule> ownerRules = rules.overridable().get(type);
            if (ownerRules != null) {
                candidates.addAll(ownerRules);
            }
            final List<Rules.BridgeRule> ownerBridges = rules.bridgeRules().get(type);
            if (ownerBridges != null) {
                shaped.addAll(ownerBridges);
            }
        }
        if (candidates.isEmpty() && shaped.isEmpty()) {
            return 0;
        }
        final Map<String, MethodNode> declared = new HashMap<>();
        for (final MethodNode method : node.methods) {
            declared.put(method.name + " " + method.desc, method);
        }
        final java.util.Set<String> shapedNew = new java.util.HashSet<>();
        for (final Rules.BridgeRule rule : shaped) {
            shapedNew.add(rule.newName() + " " + rule.newDesc());
        }
        int added = 0;
        for (final Rules.MethodRule rule : candidates) {
            if (shapedNew.contains(rule.newName() + " " + rule.newDesc())) {
                continue;
            }
            MethodNode old = declared.get(rule.name() + " " + rule.desc());
            if (old == null) {
                final Integer inherited = inheritedUnbridged(node, rule.owner(), rule.name(), rule.desc());
                if (inherited == null) {
                    continue;
                }
                old = new MethodNode(inherited, rule.name(), rule.desc(), null, null);
            }
            if ((old.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0) {
                continue;
            }
            if (declared.containsKey(rule.newName() + " " + rule.newDesc()) || inheritedFromLegacy(node, rule)) {
                continue;
            }
            if (finalInGame(node.superName, rule.newName(), rule.newDesc())) {
                count("NOBRIDGE final " + rule.owner() + "." + rule.newName());
                continue;
            }
            final MethodNode bridge = bridge(node, rule, old);
            node.methods.add(bridge);
            declared.put(bridge.name + " " + bridge.desc, bridge);
            count("BRIDGE " + rule.owner() + "." + rule.newName());
            added++;
        }
        for (final Rules.BridgeRule rule : shaped) {
            final MethodNode old = declared.get(rule.oldName() + " " + rule.oldDesc());
            if (old == null ? inheritedUnbridged(node, rule.owner(), rule.oldName(), rule.oldDesc()) == null
                    : (old.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_PRIVATE)) != 0) {
                continue;
            }
            if (declared.containsKey(rule.newName() + " " + rule.newDesc())) {
                continue;
            }
            if (finalInGame(node.superName, rule.newName(), rule.newDesc())) {
                count("NOBRIDGE final " + rule.owner() + "." + rule.newName());
                continue;
            }
            final MethodNode bridge = shapedBridge(node, rule);
            node.methods.add(bridge);
            declared.put(bridge.name + " " + bridge.desc, bridge);
            count("BRIDGE " + rule.owner() + "." + rule.newName());
            added++;
        }
        return added;
    }

    private int addDefaults(final ClassNode node) {
        if ((node.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)) != 0) {
            return 0;
        }
        final List<Rules.DefaultRule> candidates = new ArrayList<>();
        for (final String type : supertypes(node.name)) {
            if (!model.isGame(type)) {
                continue;
            }
            final List<Rules.DefaultRule> ownerRules = rules.defaultRules().get(type);
            if (ownerRules != null) {
                candidates.addAll(ownerRules);
            }
        }
        if (candidates.isEmpty()) {
            return 0;
        }
        final Set<String> declared = new HashSet<>();
        for (final MethodNode method : node.methods) {
            declared.add(method.name + " " + method.desc);
        }
        int added = 0;
        for (final Rules.DefaultRule rule : candidates) {
            final String key = rule.name() + " " + rule.desc();
            if (!declared.add(key)) {
                continue;
            }
            if (implementedInChain(node.name, rule.name(), rule.desc()) || inheritedDefault(node, rule)
                    || inheritedBridge(node, rule)) {
                continue;
            }
            node.methods.add(defaultMethod(rule));
            defaulted.add(node.name + " " + key);
            count("DEFAULT " + rule.owner() + "." + rule.name());
            added++;
        }
        return added;
    }

    private boolean implementedInChain(final String owner, final String name, final String desc) {
        final ClassModel.Lookup lookup = model.method(owner, name, desc);
        if (!lookup.found()) {
            return false;
        }
        final Integer access = lookup.owner().methods().get(name + " " + desc);
        return access != null && (access & Opcodes.ACC_ABSTRACT) == 0;
    }

    private boolean inheritedDefault(final ClassNode node, final Rules.DefaultRule rule) {
        final String key = rule.name() + " " + rule.desc();
        String current = node.superName;
        while (current != null && model.isLegacy(current)) {
            if (defaulted.contains(current + " " + key)) {
                return true;
            }
            final ClassModel.Info info = model.info(current);
            if (info == null) {
                return false;
            }
            current = info.superName();
        }
        return false;
    }

    private boolean inheritedBridge(final ClassNode node, final Rules.DefaultRule rule) {
        for (final String type : supertypes(node.name)) {
            if (!model.isGame(type)) {
                continue;
            }
            for (final Rules.MethodRule old : rules.overridable().getOrDefault(type, List.of())) {
                if (old.newName().equals(rule.name()) && old.newDesc().equals(rule.desc())
                        && legacySuperclassDeclares(node, old.name(), old.desc())) {
                    return true;
                }
            }
            for (final Rules.BridgeRule old : rules.bridgeRules().getOrDefault(type, List.of())) {
                if (old.newName().equals(rule.name()) && old.newDesc().equals(rule.desc())
                        && legacySuperclassDeclares(node, old.oldName(), old.oldDesc())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean legacySuperclassDeclares(final ClassNode node, final String name, final String desc) {
        final String key = name + " " + desc;
        String current = node.superName;
        while (current != null && model.isLegacy(current)) {
            final ClassModel.Info info = model.info(current);
            if (info == null) {
                return false;
            }
            final Integer access = info.methods().get(key);
            if (access != null) {
                return (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0;
            }
            current = info.superName();
        }
        return false;
    }

    private MethodNode defaultMethod(final Rules.DefaultRule rule) {
        final MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, rule.name(), rule.desc(), null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (final Type arg : Type.getArgumentTypes(rule.desc())) {
            m.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
            slot += arg.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rule.hookOwner(), rule.hookName(), rule.hookDesc(),
                isInterface(rule.hookOwner())));
        m.instructions.add(new InsnNode(Type.getReturnType(rule.desc()).getOpcode(Opcodes.IRETURN)));
        return m;
    }

    private int adaptInterfaces(final ClassNode node) {
        final boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        int changed = 0;
        final java.util.Set<String> supertypes = new java.util.HashSet<>(supertypes(node.name));
        for (final String type : List.copyOf(supertypes)) {
            final Map<String, String> adapters = rules.lambdaAdapters(type);
            if (adapters.isEmpty()) {
                continue;
            }
            for (final Map.Entry<String, String> entry : adapters.entrySet()) {
                final String adapter = entry.getValue();
                if (supertypes.contains(adapter) || node.interfaces.contains(adapter)) {
                    continue;
                }
                final boolean declares = node.methods.stream().anyMatch(m -> (m.name + m.desc).equals(entry.getKey())
                        && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0);
                final int paren = entry.getKey().indexOf('(');
                if (!declares && !itf && (paren < 0 || inheritedUnbridged(node, type, entry.getKey().substring(0, paren),
                        entry.getKey().substring(paren)) == null)) {
                    continue;
                }
                final int at = node.interfaces.indexOf(type);
                if (at >= 0) {
                    node.interfaces.set(at, adapter);
                    if (node.signature != null) {
                        node.signature = node.signature.replace("L" + type + ";", "L" + adapter + ";");
                    }
                } else {
                    node.interfaces.add(adapter);
                    if (node.signature != null) {
                        node.signature = node.signature + "L" + adapter + ";";
                    }
                }
                supertypes.add(adapter);
                count("ADAPTER " + type + " -> " + adapter);
                changed++;
            }
        }
        return changed;
    }

    private boolean finalInGame(final String superName, final String name, final String desc) {
        if (superName == null) {
            return false;
        }
        final ClassModel.Lookup lookup = model.method(superName, name, desc);
        if (!lookup.found()) {
            return false;
        }
        final Integer access = lookup.owner().methods().get(name + " " + desc);
        return access != null && (access & Opcodes.ACC_FINAL) != 0;
    }

    private boolean inheritedFromLegacy(final ClassNode node, final Rules.MethodRule rule) {
        String current = node.superName;
        while (current != null && model.isLegacy(current)) {
            final ClassModel.Info info = model.info(current);
            if (info == null) {
                return false;
            }
            if (info.methods().containsKey(rule.name() + " " + rule.desc())) {
                return supertypes(current).contains(rule.owner());
            }
            current = info.superName();
        }
        return false;
    }

    private Integer inheritedUnbridged(final ClassNode node, final String owner, final String name, final String desc) {
        String current = node.superName;
        for (int depth = 0; current != null && depth < 64 && model.isLegacy(current); depth++) {
            final ClassModel.Info info = model.info(current);
            if (info == null) {
                return null;
            }
            final Integer access = info.methods().get(name + " " + desc);
            if (access != null) {
                if ((access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_PRIVATE)) != 0
                        || supertypes(current).contains(owner)) {
                    return null;
                }
                return access;
            }
            current = info.superName();
        }
        return null;
    }

    private MethodNode bridge(final ClassNode node, final Rules.MethodRule rule, final MethodNode old) {
        int access = Opcodes.ACC_PUBLIC;
        final ClassModel.Lookup target = model.method(rule.owner(), rule.newName(), rule.newDesc());
        if (target.found()) {
            final Integer gameAccess = target.owner().methods().get(rule.newName() + " " + rule.newDesc());
            if (gameAccess != null && (gameAccess & Opcodes.ACC_PROTECTED) != 0 && (old.access & Opcodes.ACC_PUBLIC) == 0) {
                access = Opcodes.ACC_PROTECTED;
            }
        }
        final MethodNode m = new MethodNode(access | Opcodes.ACC_SYNTHETIC, rule.newName(), rule.newDesc(), null, null);
        final Type[] newArgs = Type.getArgumentTypes(rule.newDesc());
        final Type[] oldArgs = Type.getArgumentTypes(rule.desc());
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        int at = 0;
        for (int i = 0; i < newArgs.length; i++) {
            final Rules.Conv conv = rule.args() == null ? null : rule.args().get(i);
            if (conv == null) {
                m.instructions.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slot));
                at++;
            } else {
                for (int j = 0; j < conv.oldTypes().size(); j++) {
                    final String[] back = conv.toOld().get(j);
                    m.instructions.add(new VarInsnNode(newArgs[i].getOpcode(Opcodes.ILOAD), slot));
                    m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, back[0], back[1],
                            "(" + conv.newType().getDescriptor() + ")" + oldArgs[at].getDescriptor(), isInterface(back[0])));
                    at++;
                }
            }
            slot += newArgs[i].getSize();
        }
        final boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        m.instructions.add(new MethodInsnNode(itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL, node.name, rule.name(), rule.desc(), itf));
        if (rule.ret() != null) {
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rule.ret().toNewOwner(), rule.ret().toNewName(),
                    "(" + rule.ret().oldTypes().get(0).getDescriptor() + ")" + rule.ret().newType().getDescriptor(),
                    isInterface(rule.ret().toNewOwner())));
        }
        m.instructions.add(new InsnNode(Type.getReturnType(rule.newDesc()).getOpcode(Opcodes.IRETURN)));
        return m;
    }

    private MethodNode shapedBridge(final ClassNode node, final Rules.BridgeRule rule) {
        final MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC, rule.newName(), rule.newDesc(), null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        int slot = 1;
        for (final Type arg : Type.getArgumentTypes(rule.newDesc())) {
            m.instructions.add(new VarInsnNode(arg.getOpcode(Opcodes.ILOAD), slot));
            slot += arg.getSize();
        }
        final boolean itf = (node.access & Opcodes.ACC_INTERFACE) != 0;
        m.instructions.add(new LdcInsnNode(new Handle(itf ? Opcodes.H_INVOKEINTERFACE : Opcodes.H_INVOKEVIRTUAL, node.name,
                rule.oldName(), rule.oldDesc(), itf)));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, rule.hookOwner(), rule.hookName(), rule.hookDesc(),
                isInterface(rule.hookOwner())));
        m.instructions.add(new InsnNode(Type.getReturnType(rule.newDesc()).getOpcode(Opcodes.IRETURN)));
        return m;
    }

    private static final class NewSite {
        final String type;
        boolean dup;

        NewSite(final String type) {
            this.type = type;
        }
    }

    static final class ModelClassWriter extends ClassWriter {
        private final ClassModel model;

        ModelClassWriter(final int flags, final ClassModel model) {
            super(flags);
            this.model = model;
        }

        @Override
        protected String getCommonSuperClass(final String type1, final String type2) {
            return model.commonSuperClass(type1, type2);
        }
    }
}
