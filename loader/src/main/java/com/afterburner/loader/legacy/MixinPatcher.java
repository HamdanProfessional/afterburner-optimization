package com.afterburner.loader.legacy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

final class MixinPatcher {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String ACCESSOR = "Lorg/spongepowered/asm/mixin/gen/Accessor;";
    private static final String INVOKER = "Lorg/spongepowered/asm/mixin/gen/Invoker;";
    private static final String INJECT = "Lorg/spongepowered/asm/mixin/injection/Inject;";
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MODIFY_ARG = "Lorg/spongepowered/asm/mixin/injection/ModifyArg;";
    private static final String MODIFY_ARGS = "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;";
    private static final String MODIFY_VARIABLE = "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;";
    private static final String MODIFY_EXPRESSION_VALUE = "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;";
    private static final String WRAP_WITH_CONDITION = "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;";
    private static final String WRAP_OPERATION = "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;";
    private static final Set<String> INJECTORS = Set.of(INJECT,
            REDIRECT,
            MODIFY_ARG,
            MODIFY_ARGS,
            MODIFY_VARIABLE,
            "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
            MODIFY_EXPRESSION_VALUE,
            "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
            "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
            WRAP_WITH_CONDITION,
            "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;",
            WRAP_OPERATION,
            "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;");
    private static final Pattern DESC_CLASS = Pattern.compile("L([A-Za-z0-9_$/]+);");
    private static final Pattern SELECTOR = Pattern.compile("^(?:L([^;]+);)?([^(:]+)(\\([^)]*\\)\\S*)?$");
    private static final String STUBS = "com/afterburner/loader/legacy/runtime/LegacyStubs";

    private record Removed(String owner, String name, String desc, boolean isStatic) {
    }

    private record Call(String owner, String name, String desc) {
    }

    private record MethodRef(String owner, String name, String desc) {
    }

    private record Edge(Call call, MethodRef target) {
    }

    private record Retarget(String owner, String name, String desc) {
    }

    private record Body(String direct, List<Edge> calls) {
    }

    private final Rules rules;
    private final ClassModel model;
    private final LegacyReport.Mod mod;
    private Map<String, byte[]> classes = Map.of();
    private final Map<String, ClassNode> modNodes = new HashMap<>();
    private final Map<String, String> modBroken = new HashMap<>();
    private final Set<String> modClean = new HashSet<>();

    MixinPatcher(final Rules rules, final ClassModel model, final LegacyReport.Mod mod) {
        this.rules = rules;
        this.model = model;
        this.mod = mod;
    }

    void patch(final List<String> configs, final Map<String, byte[]> out) {
        classes = out;
        modNodes.clear();
        modBroken.clear();
        modClean.clear();
        final List<Removed> removed = new ArrayList<>();
        for (final String configPath : configs) {
            final byte[] bytes = out.get(configPath);
            if (bytes == null) {
                continue;
            }
            try {
                out.put(configPath, patchConfig(configPath, bytes, out, removed));
            } catch (final RuntimeException e) {
                mod.problems.add("could not check mixin config " + configPath + ": " + e);
            }
        }
        if (!removed.isEmpty()) {
            rewriteCalls(out, removed);
        }
    }

    private byte[] patchConfig(final String configPath, final byte[] bytes, final Map<String, byte[]> out, final List<Removed> removed) {
        final JsonObject config = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        final String pkg = config.has("package") ? config.get("package").getAsString() : "";
        Map<String, Map<String, String>> refmap = Map.of();
        if (config.has("refmap")) {
            final String refmapPath = config.get("refmap").getAsString();
            final byte[] refmapBytes = out.get(refmapPath);
            if (refmapBytes != null) {
                final JsonObject remapped = remapRefmap(JsonParser.parseString(new String(refmapBytes, StandardCharsets.UTF_8)).getAsJsonObject());
                out.put(refmapPath, GSON.toJson(remapped).getBytes(StandardCharsets.UTF_8));
                refmap = readMappings(remapped);
            }
        }
        for (final String list : new String[] {"mixins", "client", "server"}) {
            if (!config.has(list) || !config.get(list).isJsonArray()) {
                continue;
            }
            final JsonArray kept = new JsonArray();
            for (final JsonElement element : config.getAsJsonArray(list)) {
                final String name = element.getAsString();
                final String path = (pkg.isEmpty() ? "" : pkg.replace('.', '/') + "/") + name.replace('.', '/') + ".class";
                final byte[] classBytes = out.get(path);
                if (classBytes == null) {
                    mod.mixinsDropped.add(name + ": class not in the jar");
                    continue;
                }
                final String why = check(path, classBytes, refmap, out, removed);
                if (why != null) {
                    mod.mixinsDropped.add(name + ": " + why);
                    continue;
                }
                mod.mixinsKept++;
                kept.add(new JsonPrimitive(name));
            }
            config.add(list, kept);
        }
        config.addProperty("required", false);
        final JsonObject injectors = config.has("injectors") && config.get("injectors").isJsonObject() ? config.getAsJsonObject("injectors")
                : new JsonObject();
        injectors.addProperty("defaultRequire", 0);
        config.add("injectors", injectors);
        return GSON.toJson(config).getBytes(StandardCharsets.UTF_8);
    }

    private String check(final String path, final byte[] bytes, final Map<String, Map<String, String>> refmap, final Map<String, byte[]> out,
            final List<Removed> removed) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        remapAnnotations(node);
        final AnnotationNode mixin = find(node.invisibleAnnotations, MIXIN);
        if (mixin == null) {
            return null;
        }
        final List<String> targets = new ArrayList<>();
        final Object value = get(mixin, "value");
        if (value instanceof List<?> types) {
            for (final Object type : types) {
                if (type instanceof Type t) {
                    targets.add(t.getInternalName());
                }
            }
        }
        final Object named = get(mixin, "targets");
        if (named instanceof List<?> names) {
            for (final Object target : names) {
                targets.add(target.toString().replace('.', '/'));
            }
        }
        final List<String> present = targets.stream().filter(t -> model.info(t) != null).toList();
        if (present.isEmpty()) {
            return "its target " + String.join(", ", targets) + " doesn't exist in 26.3";
        }
        final Map<String, String> mappings = refmap.getOrDefault(node.name, Map.of());
        final List<String> retargeted = new ArrayList<>();
        boolean changed = false;
        for (final FieldNode field : node.fields) {
            final AnnotationNode shadow = find(field.visibleAnnotations, field.invisibleAnnotations, SHADOW);
            if (shadow != null) {
                final String name = stripPrefix(field.name, shadow);
                if (present.stream().noneMatch(t -> hasField(t, name, field.desc) || aliasMatches(shadow, t, field.desc))) {
                    final String renamed = renamedShadowField(present, name, field.desc);
                    if (renamed != null) {
                        final String prefix = shadowPrefix(shadow);
                        final String replacement = field.name.startsWith(prefix) ? prefix + renamed : renamed;
                        renameReferences(node, field.name, field.desc, replacement);
                        field.name = replacement;
                        retargeted.add(simple(node.name) + ".shadow " + name + " " + field.desc + " -> " + renamed);
                    } else {
                        final String narrowed = narrowedShadowField(present, name, field.desc);
                        if (narrowed == null) {
                            return "shadow field " + name + " " + field.desc + " doesn't exist";
                        }
                        final String oldDesc = field.desc;
                        rewriteShadowField(node, field, name, oldDesc, narrowed);
                        retargeted.add(simple(node.name) + ".shadow " + name + " " + oldDesc + " -> " + narrowed);
                        changed = true;
                    }
                }
            }
        }
        final List<MethodNode> gone = new ArrayList<>();
        final List<Removed> goneCalls = new ArrayList<>();
        final Map<String, String> broken = brokenMethods(node);
        for (final MethodNode method : node.methods) {
            final AnnotationNode shadow = find(method.visibleAnnotations, method.invisibleAnnotations, SHADOW);
            if (shadow != null) {
                final String name = stripPrefix(method.name, shadow);
                if (present.stream().noneMatch(t -> model.method(t, name, method.desc).found())) {
                    final String renamed = renamedShadowMethod(present, name, method.desc);
                    if (renamed == null) {
                        final String field = shadowGetterField(node, present, name, method);
                        if (field == null) {
                            return "shadow method " + name + method.desc + " doesn't exist";
                        }
                        implementGetter(node, present, method, shadow, field);
                        retargeted.add(simple(node.name) + ".shadow " + name + method.desc + " -> field " + field);
                        changed = true;
                        continue;
                    }
                    final String prefix = shadowPrefix(shadow);
                    final String replacement = method.name.startsWith(prefix) ? prefix + renamed : renamed;
                    renameReferences(node, method.name, method.desc, replacement);
                    method.name = replacement;
                    retargeted.add(simple(node.name) + ".shadow " + name + method.desc + " -> " + renamed);
                }
            }
            final AnnotationNode accessor = find(method.visibleAnnotations, method.invisibleAnnotations, ACCESSOR);
            if (accessor != null) {
                final String field = accessorField(method, accessor);
                final Type[] args = Type.getArgumentTypes(method.desc);
                final String desc = args.length == 0 ? Type.getReturnType(method.desc).getDescriptor() : args[args.length - 1].getDescriptor();
                if (field != null && present.stream().noneMatch(t -> hasField(t, field, desc))) {
                    final String renamed = renamedField(present, field, desc);
                    if (renamed == null) {
                        gone.add(method);
                        goneCalls.add(new Removed(node.name, method.name, method.desc, (method.access & Opcodes.ACC_STATIC) != 0));
                        mod.injectorsDropped.add(simple(node.name) + "." + method.name + ": accessor for field " + field
                                + ", which 26.3 doesn't have; calls get a stand-in value");
                        changed = true;
                    } else {
                        setValue(accessor, "value", renamed);
                        changed = true;
                    }
                }
            }
            final AnnotationNode invoker = find(method.visibleAnnotations, method.invisibleAnnotations, INVOKER);
            if (invoker != null) {
                final String target = invokerMethod(method, invoker);
                final String desc = "<init>".equals(target) ? method.desc.substring(0, method.desc.indexOf(')') + 1) + "V" : method.desc;
                if (target != null && present.stream().noneMatch(t -> model.method(t, target, desc).found())) {
                    final String renamed = renamedMethod(present, target, desc);
                    if (renamed == null) {
                        gone.add(method);
                        goneCalls.add(new Removed(node.name, method.name, method.desc, (method.access & Opcodes.ACC_STATIC) != 0));
                        mod.injectorsDropped.add(simple(node.name) + "." + method.name + ": invoker for " + target + desc
                                + ", which 26.3 doesn't have; calls get a stand-in value");
                        changed = true;
                    } else {
                        setValue(invoker, "value", renamed);
                        changed = true;
                    }
                }
            }
            final AnnotationNode overwrite = find(method.visibleAnnotations, method.invisibleAnnotations, OVERWRITE);
            if (overwrite != null) {
                if (present.stream().noneMatch(t -> declares(t, method.name, method.desc))) {
                    remove(method, overwrite);
                    mod.injectorsDropped.add(simple(node.name) + "." + method.name + ": overwrites a method 26.3 doesn't have");
                    changed = true;
                } else {
                    final String why = broken.get(methodKey(method));
                    if (why != null) {
                        return "its @Overwrite " + method.name + "() " + why;
                    }
                }
            }
            for (final AnnotationNode injector : injectors(method)) {
                final List<String> lines = new ArrayList<>();
                String why = checkInjector(node, injector, method, present, mappings, lines);
                final String handlerWhy = why == null ? broken.get(methodKey(method)) : null;
                if (handlerWhy != null) {
                    why = "its handler " + handlerWhy;
                }
                if (why != null) {
                    remove(method, injector);
                    mod.injectorsDropped.add(simple(node.name) + "." + method.name + ": " + why);
                    changed = true;
                } else {
                    retargeted.addAll(lines);
                    changed |= dropCounts(injector);
                }
            }
        }
        if (!gone.isEmpty()) {
            node.methods.removeAll(gone);
        }
        removed.addAll(goneCalls);
        mod.mixinsRetargeted.addAll(retargeted);
        MixinHandlerGuard.guard(node, mod);
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        out.put(path, writer.toByteArray());
        return null;
    }

    private void rewriteCalls(final Map<String, byte[]> out, final List<Removed> removed) {
        final Map<String, Removed> calls = new HashMap<>();
        for (final Removed method : removed) {
            calls.put(method.owner() + " " + method.name() + " " + method.desc(), method);
        }
        for (final Map.Entry<String, byte[]> entry : out.entrySet()) {
            final String path = entry.getKey();
            final byte[] bytes = entry.getValue();
            if (bytes == null || !LegacyJar.isClass(path)) {
                continue;
            }
            final String text = new String(bytes, StandardCharsets.ISO_8859_1);
            boolean mentions = false;
            for (final Removed method : removed) {
                if (text.contains(method.name()) || text.contains(method.owner())) {
                    mentions = true;
                    break;
                }
            }
            if (!mentions) {
                continue;
            }
            try {
                final byte[] rewritten = rewriteClass(bytes, calls);
                if (rewritten != null) {
                    out.put(path, rewritten);
                }
            } catch (final RuntimeException e) {
                mod.problems.add("could not rewrite calls in " + path + ": " + e);
            }
        }
    }

    private byte[] rewriteClass(final byte[] bytes, final Map<String, Removed> calls) {
        final ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        final Set<String> owners = new HashSet<>();
        for (final Removed target : calls.values()) {
            owners.add(target.owner());
        }
        for (final MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; ) {
                final AbstractInsnNode next = insn.getNext();
                if (insn instanceof TypeInsnNode cast && cast.getOpcode() == Opcodes.CHECKCAST && owners.contains(cast.desc)) {
                    method.instructions.remove(cast);
                    changed = true;
                } else if (insn instanceof MethodInsnNode call) {
                    final Removed target = calls.get(call.owner + " " + call.name + " " + call.desc);
                    if (target != null && matches(call.getOpcode(), target)) {
                        method.instructions.insertBefore(call, dropArguments(call, target.isStatic()));
                        method.instructions.insertBefore(call, standIn(Type.getReturnType(call.desc)));
                        method.instructions.remove(call);
                        changed = true;
                    }
                }
                insn = next;
            }
        }
        if (!changed) {
            return null;
        }
        final ClassWriter writer = new LegacyTranslator.ModelClassWriter(ClassWriter.COMPUTE_FRAMES, model);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean matches(final int opcode, final Removed target) {
        if (opcode == Opcodes.INVOKESTATIC) {
            return target.isStatic();
        }
        return !target.isStatic() && (opcode == Opcodes.INVOKEINTERFACE || opcode == Opcodes.INVOKEVIRTUAL);
    }

    private static InsnList dropArguments(final MethodInsnNode call, final boolean isStatic) {
        final InsnList out = new InsnList();
        final Type[] args = Type.getArgumentTypes(call.desc);
        for (int i = args.length - 1; i >= 0; i--) {
            out.add(new InsnNode(args[i].getSize() == 2 ? Opcodes.POP2 : Opcodes.POP));
        }
        if (!isStatic) {
            out.add(new InsnNode(Opcodes.POP));
        }
        return out;
    }

    private static InsnList standIn(final Type type) {
        final InsnList out = new InsnList();
        switch (type.getSort()) {
            case Type.VOID -> {
            }
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> out.add(new InsnNode(Opcodes.ICONST_0));
            case Type.LONG -> out.add(new InsnNode(Opcodes.LCONST_0));
            case Type.FLOAT -> out.add(new InsnNode(Opcodes.FCONST_0));
            case Type.DOUBLE -> out.add(new InsnNode(Opcodes.DCONST_0));
            case Type.ARRAY -> out.add(new InsnNode(Opcodes.ACONST_NULL));
            case Type.OBJECT -> {
                final String factory = stubFactory(type.getInternalName());
                if (factory != null) {
                    out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STUBS, factory, "()" + type.getDescriptor(), false));
                } else if ("java/lang/Object".equals(type.getInternalName())) {
                    out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STUBS, "nullValue", "()Ljava/lang/Object;", false));
                } else {
                    out.add(new MethodInsnNode(Opcodes.INVOKESTATIC, STUBS, "nullValue", "()Ljava/lang/Object;", false));
                    out.add(new TypeInsnNode(Opcodes.CHECKCAST, type.getInternalName()));
                }
            }
            default -> out.add(new InsnNode(Opcodes.ACONST_NULL));
        }
        return out;
    }

    private static String stubFactory(final String internalName) {
        return switch (internalName) {
            case "java/util/function/Predicate" -> "truePredicate";
            case "java/util/function/BiPredicate" -> "trueBiPredicate";
            case "java/util/function/Consumer" -> "doNothingConsumer";
            case "java/util/function/BiConsumer" -> "doNothingBiConsumer";
            case "java/lang/Runnable" -> "doNothingRunnable";
            case "java/util/function/Function" -> "identityFunction";
            case "java/util/function/UnaryOperator" -> "identityUnaryOperator";
            case "java/util/function/Supplier" -> "nullSupplier";
            case "java/util/function/BooleanSupplier" -> "falseBooleanSupplier";
            case "java/util/Optional" -> "emptyOptional";
            case "java/lang/String" -> "emptyString";
            case "java/util/List" -> "newList";
            case "java/util/Collection" -> "newCollection";
            case "java/lang/Iterable", "java/util/Iterable" -> "newIterable";
            case "java/util/Set" -> "newSet";
            case "java/util/Map" -> "newMap";
            default -> null;
        };
    }

    private String checkInjector(final ClassNode node, final AnnotationNode injector, final MethodNode handler, final List<String> targets,
            final Map<String, String> mappings, final List<String> retargeted) {
        final List<String> selectors = new ArrayList<>();
        final Object methods = get(injector, "method");
        if (methods instanceof List<?> list) {
            list.forEach(s -> selectors.add(s.toString()));
        } else if (methods instanceof String s) {
            selectors.add(s);
        }
        if (selectors.isEmpty()) {
            return null;
        }
        final boolean inject = INJECT.equals(injector.desc);
        final List<String> found = new ArrayList<>();
        final List<String> rewritten = new ArrayList<>(selectors);
        boolean changed = false;
        for (int i = 0; i < selectors.size(); i++) {
            final String raw = selectors.get(i);
            final String selector = mappings.getOrDefault(raw, raw);
            final List<String> matches = matchSelector(selector, targets);
            if (!matches.isEmpty()) {
                found.addAll(matches);
                continue;
            }
            final Retarget replacement = retargetSelector(selector, targets, handler, inject);
            if (replacement != null) {
                final String explicit = (selector.startsWith("L") ? "L" + replacement.owner() + ";" : "")
                        + replacement.name() + replacement.desc();
                found.addAll(matchSelector(explicit, targets));
                rewritten.set(i, explicit);
                changed = true;
                retargeted.add(simple(node.name) + "." + handler.name + ": " + raw + " -> " + replacement.name());
            }
        }
        if (found.isEmpty()) {
            return "its target " + String.join(", ", selectors) + " doesn't exist in 26.3";
        }
        if (changed) {
            setValue(injector, "method", methods instanceof List<?> ? rewritten : rewritten.get(0));
        }
        if (inject && !found.contains("?")) {
            final boolean fits = found.stream().anyMatch(desc -> injectFits(handler, desc));
            if (!fits) {
                return "its handler's parameters no longer match " + String.join(", ", selectors);
            }
        }
        final List<AnnotationNode> ats = new ArrayList<>();
        final Object at = get(injector, "at");
        if (at instanceof AnnotationNode a) {
            ats.add(a);
        } else if (at instanceof List<?> list) {
            list.stream().filter(AnnotationNode.class::isInstance).forEach(a -> ats.add((AnnotationNode) a));
        }
        final List<String[]> bodies = found.contains("?") ? null : matchedMethods(changed ? rewritten : selectors, mappings, targets);
        final boolean movable = ats.size() == 1 && get(injector, "slice") == null;
        String firstGone = null;
        int gone = 0;
        for (final AnnotationNode a : ats) {
            final Object kind = get(a, "value");
            final Object target = get(a, "target");
            if (!(kind instanceof String k) || !(target instanceof String t) || t.isEmpty()) {
                continue;
            }
            final String resolved = mappings.getOrDefault(t, t);
            final boolean invoke = k.equals("INVOKE") || k.equals("INVOKE_ASSIGN") || k.equals("INVOKE_STRING");
            String point = resolved;
            boolean anchored = false;
            if (invoke && !memberExists(resolved, true)) {
                String moved = retargetedReference(resolved, true);
                if (moved == null) {
                    moved = anchoredReference(resolved, k, injector, handler);
                    anchored = moved != null;
                }
                if (moved == null) {
                    return "the call it hooks, " + resolved + ", doesn't exist in 26.3";
                }
                setValue(a, "target", moved);
                changed = true;
                retargeted.add(simple(node.name) + "." + handler.name + ": @At " + resolved + " -> " + moved);
                point = moved;
            }
            if (k.equals("FIELD") && !memberExists(resolved, false)) {
                final String moved = retargetedReference(resolved, false);
                if (moved == null) {
                    return "the field it hooks, " + resolved + ", doesn't exist in 26.3";
                }
                setValue(a, "target", moved);
                changed = true;
                retargeted.add(simple(node.name) + "." + handler.name + ": @At " + resolved + " -> " + moved);
                point = moved;
            }
            if ((invoke || k.equals("FIELD")) && bodies != null) {
                final String why = checkBodies(node, injector, handler, inject, a, point, invoke, bodies, movable, anchored, retargeted);
                if (why != null) {
                    firstGone = firstGone == null ? why : firstGone;
                    gone++;
                }
            }
        }
        return gone > 0 && gone == ats.size() ? firstGone : null;
    }

    private List<String[]> matchedMethods(final List<String> selectors, final Map<String, String> mappings, final List<String> targets) {
        final List<String[]> out = new ArrayList<>();
        for (final String raw : selectors) {
            final String selector = mappings.getOrDefault(raw, raw);
            if (selector.contains("*") || selector.startsWith("/") || selector.contains("<clinit>")) {
                return null;
            }
            final Matcher matcher = SELECTOR.matcher(selector.replace(" ", ""));
            if (!matcher.matches()) {
                return null;
            }
            for (final String target : targets) {
                if (matcher.group(1) != null && !matcher.group(1).equals(target)) {
                    continue;
                }
                final ClassModel.Info info = model.info(target);
                if (info == null) {
                    continue;
                }
                for (final String key : info.methods().keySet()) {
                    final int space = key.indexOf(' ');
                    final String desc = key.substring(space + 1);
                    if (key.substring(0, space).equals(matcher.group(2)) && (matcher.group(3) == null || desc.equals(matcher.group(3)))) {
                        out.add(new String[] {target, matcher.group(2), desc});
                    }
                }
            }
        }
        return out;
    }

    static String[] atReference(final String point) {
        String rest = point.replace(" ", "");
        String desc = "";
        final int paren = rest.indexOf('(');
        final int colon = rest.indexOf(':');
        if (paren >= 0) {
            desc = rest.substring(paren);
            rest = rest.substring(0, paren);
        } else if (colon >= 0) {
            desc = rest.substring(colon + 1);
            rest = rest.substring(0, colon);
        }
        String owner = null;
        final int semicolon = rest.indexOf(';');
        if (semicolon >= 0) {
            owner = rest.substring(rest.startsWith("L") ? 1 : 0, semicolon);
            rest = rest.substring(semicolon + 1);
        } else if (rest.lastIndexOf('.') >= 0) {
            owner = rest.substring(0, rest.lastIndexOf('.'));
            rest = rest.substring(rest.lastIndexOf('.') + 1);
        }
        if (rest.isEmpty() || rest.matches(".*[*{}^/\\[\\]].*") || desc.contains("*")) {
            return null;
        }
        return new String[] {owner == null ? null : owner.replace('.', '/'), rest, desc};
    }

    private static boolean isPoint(final String[] reference, final String kind, final String[] point) {
        return reference[0].equals(kind) && reference[2].equals(point[1]) && (point[0] == null || reference[1].equals(point[0]))
                && (point[2].isEmpty() || reference[3].equals(point[2]));
    }

    private String checkBodies(final ClassNode node, final AnnotationNode injector, final MethodNode handler, final boolean inject,
            final AnnotationNode at, final String point, final boolean invoke, final List<String[]> bodies, final boolean movable,
            final boolean anchored, final List<String> retargeted) {
        final String[] ref = atReference(point);
        if (ref == null || bodies.isEmpty()) {
            return null;
        }
        final String kind = invoke ? "M" : "F";
        final Set<String> others = new java.util.TreeSet<>();
        final String where = bodies.get(0)[1];
        boolean unreadable = false;
        for (final String[] method : bodies) {
            Set<String> references = model.bodyReferences(method[0], method[1], method[2]);
            if (references == null && anchored) {
                references = modBodyReferences(method[0], method[1], method[2]);
            }
            if (references == null) {
                if (anchored) {
                    unreadable = true;
                    continue;
                }
                return null;
            }
            for (final String reference : references) {
                final String[] p = reference.split(" ", 4);
                if (isPoint(p, kind, ref)) {
                    return null;
                }
                if (p[0].equals(kind) && p[2].equals(ref[1]) && (ref[0] == null || p[1].equals(ref[0]))) {
                    others.add(p[1] + " " + p[3]);
                }
            }
        }
        if (unreadable) {
            return "26.3's " + where + " can't be read to check the new call " + ref[1];
        }
        if (invoke && inject && others.size() == 1) {
            final String[] only = others.iterator().next().split(" ", 2);
            final String moved = "L" + only[0] + ";" + ref[1] + only[1];
            setValue(at, "target", moved);
            retargeted.add(simple(node.name) + "." + handler.name + ": @At " + point + " -> " + moved);
            return null;
        }
        final boolean plain = get(at, "ordinal") == null && get(at, "args") == null && !"INVOKE_STRING".equals(get(at, "value"));
        final String[] sibling = movable && plain && bodies.size() == 1 ? callingSibling(bodies.get(0), kind, ref) : null;
        if (sibling != null && (!inject || injectFits(handler, sibling[1]))) {
            final String selector = sibling[0] + sibling[1];
            setValue(injector, "method", get(injector, "method") instanceof List<?> ? new ArrayList<>(List.of(selector)) : selector);
            retargeted.add(simple(node.name) + "." + handler.name + ": " + where + " -> " + sibling[0] + " (26.3 makes the call there)");
            return null;
        }
        return "26.3's " + where + " no longer " + (invoke ? "calls " : "uses ") + ref[1]
                + (ref[2].isEmpty() ? "" : invoke ? ref[2] : ":" + ref[2]) + (others.isEmpty() ? "" : " (only other forms of it)");
    }

    private String[] callingSibling(final String[] method, final String kind, final String[] ref) {
        final ClassModel.Info info = model.info(method[0]);
        if (info == null) {
            return null;
        }
        String[] found = null;
        for (final Map.Entry<String, Integer> entry : info.methods().entrySet()) {
            final int space = entry.getKey().indexOf(' ');
            final String name = entry.getKey().substring(0, space);
            final String desc = entry.getKey().substring(space + 1);
            final int skip = Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE;
            if ((entry.getValue() & skip) != 0 || name.startsWith("<") || (name.equals(method[1]) && desc.equals(method[2]))) {
                continue;
            }
            final Set<String> references = model.bodyReferences(method[0], name, desc);
            if (references == null) {
                continue;
            }
            final Set<String> own = model.bodyReferences(method[0], method[1], method[2]);
            if (!references.contains("M " + method[0] + " " + method[1] + " " + method[2])
                    && (own == null || !own.contains("M " + method[0] + " " + name + " " + desc))) {
                continue;
            }
            for (final String reference : references) {
                if (isPoint(reference.split(" ", 4), kind, ref)) {
                    if (found != null || references.contains("2 " + reference)) {
                        return null;
                    }
                    found = new String[] {name, desc};
                    break;
                }
            }
        }
        return found;
    }

    private static boolean injectFits(final MethodNode handler, final String desc) {
        final Type[] handlerArgs = Type.getArgumentTypes(handler.desc);
        final Type[] targetArgs = Type.getArgumentTypes(desc);
        if (handlerArgs.length == 0) {
            return false;
        }
        if (handlerArgs.length == 1 || isCallbackInfo(handlerArgs[0])) {
            return true;
        }
        if (handlerArgs.length <= targetArgs.length) {
            return false;
        }
        for (int i = 0; i < targetArgs.length; i++) {
            if (!handlerArgs[i].equals(targetArgs[i])) {
                return false;
            }
        }
        return isCallbackInfo(handlerArgs[targetArgs.length]);
    }

    private Retarget retargetSelector(final String selector, final List<String> targets, final MethodNode handler, final boolean inject) {
        if (selector.contains("*") || selector.startsWith("/") || selector.contains("<clinit>")) {
            return null;
        }
        final Matcher matcher = SELECTOR.matcher(selector.replace(" ", ""));
        if (!matcher.matches()) {
            return null;
        }
        final String owner = matcher.group(1);
        final String name = matcher.group(2);
        final String desc = matcher.group(3);
        List<Retarget> candidates = new ArrayList<>();
        for (final String target : targets) {
            if (owner != null && !owner.equals(target)) {
                continue;
            }
            if (desc != null) {
                addCandidate(candidates, target, rules.retarget(target, name, desc), desc);
                final Rules.MethodRule rename = rules.method(target, name, desc);
                if (rename != null && rename.kind() == Rules.Kind.RENAME && rename.newDesc().equals(desc)) {
                    addCandidate(candidates, target, rename.newName(), desc);
                }
            } else {
                for (final Rules.RetargetRule rule : rules.retargets(target, name)) {
                    addCandidate(candidates, target, rule.newName(), rule.desc());
                }
            }
        }
        final String callback = inject ? callbackKind(handler) : null;
        if (callback != null) {
            candidates.removeIf(candidate -> !callbackFits(callback, candidate.desc()));
        }
        if (callback != null && candidates.isEmpty()) {
            candidates = new ArrayList<>(callbackCandidates(owner, name, targets));
            candidates.removeIf(candidate -> !callbackFits(callback, candidate.desc()));
        }
        if (inject) {
            candidates.removeIf(candidate -> !injectFits(handler, candidate.desc()));
        }
        return candidates.size() == 1 ? candidates.get(0) : null;
    }

    private void addCandidate(final List<Retarget> out, final String owner, final String name, final String desc) {
        if (name != null && desc != null && declares(owner, name, desc)) {
            final Retarget candidate = new Retarget(owner, name, desc);
            if (!out.contains(candidate)) {
                out.add(candidate);
            }
        }
    }

    private static String callbackKind(final MethodNode handler) {
        final Type[] args = Type.getArgumentTypes(handler.desc);
        if (args.length != 1) {
            return null;
        }
        return switch (args[0].getInternalName()) {
            case "org/spongepowered/asm/mixin/injection/callback/CallbackInfo" -> "info";
            case "org/spongepowered/asm/mixin/injection/callback/CallbackInfoReturnable" -> "returnable";
            default -> null;
        };
    }

    private static boolean callbackFits(final String kind, final String desc) {
        final boolean returns = Type.getReturnType(desc).getSort() != Type.VOID;
        return kind.equals("returnable") == returns;
    }

    private List<Retarget> callbackCandidates(final String owner, final String name, final List<String> targets) {
        String renamed = null;
        for (final String target : targets) {
            if (owner != null && !owner.equals(target)) {
                continue;
            }
            for (final Rules.RetargetRule rule : rules.retargets(target, name)) {
                if (renamed != null && !renamed.equals(rule.newName())) {
                    return List.of();
                }
                renamed = rule.newName();
            }
        }
        final String lookup = renamed == null ? name : renamed;
        final List<Retarget> out = new ArrayList<>();
        for (final String target : targets) {
            if (owner != null && !owner.equals(target)) {
                continue;
            }
            final ClassModel.Info info = model.info(target);
            if (info == null) {
                continue;
            }
            for (final String key : info.methods().keySet()) {
                final int space = key.indexOf(' ');
                if (key.substring(0, space).equals(lookup)) {
                    final Retarget candidate = new Retarget(target, lookup, key.substring(space + 1));
                    if (!out.contains(candidate)) {
                        out.add(candidate);
                    }
                }
            }
        }
        return out.size() == 1 ? out : List.of();
    }

    private String retargetedReference(final String reference, final boolean method) {
        final Matcher m = Pattern.compile("^L([^;]+);([^(:]+)(?::)?(.*)$").matcher(reference.replace(" ", ""));
        if (!m.matches() || m.group(3).isEmpty()) {
            return null;
        }
        final String owner = m.group(1);
        final String name = m.group(2);
        final String desc = m.group(3);
        if (method) {
            String newName = rules.retarget(owner, name, desc);
            if (newName == null) {
                final Rules.MethodRule rename = rules.method(owner, name, desc);
                if (rename != null && rename.kind() == Rules.Kind.RENAME) {
                    newName = rename.newName();
                }
            }
            return newName != null && declares(owner, newName, desc) ? "L" + owner + ";" + newName + desc : null;
        }
        String newName = rules.retarget(owner, name, desc);
        if (newName == null) {
            final Rules.FieldRule rename = rules.field(owner, name, desc);
            if (rename != null && rename.kind() == Rules.FieldKind.RENAME && owner.equals(rename.hookOwner())) {
                newName = rename.hookName();
            }
        }
        return newName != null && declaresField(owner, newName, desc) ? "L" + owner + ";" + newName + ":" + desc : null;
    }

    private String anchoredReference(final String reference, final String atKind, final AnnotationNode injector,
            final MethodNode handler) {
        if (!"INVOKE".equals(atKind) && !"INVOKE_ASSIGN".equals(atKind)) {
            return null;
        }
        final Matcher m = Pattern.compile("^L([^;]+);([^(:]+)(?::)?(.*)$").matcher(reference.replace(" ", ""));
        if (!m.matches() || m.group(3).isEmpty()) {
            return null;
        }
        final String owner = m.group(1);
        final String name = m.group(2);
        final String desc = m.group(3);
        final Rules.AnchorRule anchor = rules.anchor(owner, name, desc);
        if (anchor == null || !model.method(owner, anchor.newName(), anchor.newDesc()).found()) {
            return null;
        }
        if (!anchorSafe(injector, atKind, anchor)) {
            return null;
        }
        return "L" + owner + ";" + anchor.newName() + anchor.newDesc();
    }

    private boolean anchorSafe(final AnnotationNode injector, final String atKind, final Rules.AnchorRule anchor) {
        if (INJECT.equals(injector.desc)) {
            return true;
        }
        if (MODIFY_EXPRESSION_VALUE.equals(injector.desc)
                || (MODIFY_VARIABLE.equals(injector.desc) && "INVOKE_ASSIGN".equals(atKind))) {
            return resultCompatible(anchor.oldDesc(), anchor.newDesc());
        }
        if (MODIFY_ARG.equals(injector.desc)) {
            return modifyArgSafe(injector, anchor);
        }
        if (MODIFY_ARGS.equals(injector.desc)) {
            return parametersEqual(anchor.oldDesc(), anchor.newDesc());
        }
        if (REDIRECT.equals(injector.desc) || WRAP_OPERATION.equals(injector.desc) || WRAP_WITH_CONDITION.equals(injector.desc)) {
            return parametersEqual(anchor.oldDesc(), anchor.newDesc())
                    && Type.getReturnType(anchor.oldDesc()).equals(Type.getReturnType(anchor.newDesc()));
        }
        return false;
    }

    private boolean resultCompatible(final String oldDesc, final String newDesc) {
        final Type old = Type.getReturnType(oldDesc);
        final Type now = Type.getReturnType(newDesc);
        if (old.equals(now)) {
            return true;
        }
        return old.getSort() == Type.OBJECT && now.getSort() == Type.OBJECT
                && model.isAssignable(old.getInternalName(), now.getInternalName());
    }

    private static boolean parametersEqual(final String oldDesc, final String newDesc) {
        return java.util.Arrays.equals(Type.getArgumentTypes(oldDesc), Type.getArgumentTypes(newDesc));
    }

    private static boolean modifyArgSafe(final AnnotationNode injector, final Rules.AnchorRule anchor) {
        final Object value = get(injector, "index");
        final int index = value instanceof Integer i ? i : 0;
        final Type[] old = Type.getArgumentTypes(anchor.oldDesc());
        final Type[] now = Type.getArgumentTypes(anchor.newDesc());
        if (index < 0 || index >= old.length || index >= now.length) {
            return false;
        }
        if (old.length == now.length) {
            return old[index].equals(now[index]);
        }
        for (int i = 0; i <= index; i++) {
            if (!old[i].equals(now[i])) {
                return false;
            }
        }
        return true;
    }

    private static boolean isCallbackInfo(final Type type) {
        return type.getInternalName().startsWith("org/spongepowered/asm/mixin/injection/callback/CallbackInfo");
    }

    private Map<String, String> brokenMethods(final ClassNode node) {
        modNodes.put(node.name, node);
        final Set<String> declared = new HashSet<>();
        for (final MethodNode method : node.methods) {
            declared.add(methodKey(method));
        }
        final Map<String, String> broken = new HashMap<>();
        final Map<String, Set<Call>> calls = new HashMap<>();
        for (final MethodNode method : node.methods) {
            final Set<Call> modCalls = new LinkedHashSet<>();
            final String why = bodyReason(node, method, modCalls);
            calls.put(methodKey(method), modCalls);
            if (why != null) {
                broken.put(methodKey(method), why);
            }
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (final MethodNode method : node.methods) {
                final String key = methodKey(method);
                if (broken.containsKey(key)) {
                    continue;
                }
                for (final Call call : calls.get(key)) {
                    final String why;
                    if (node.name.equals(call.owner()) && declared.contains(call.name() + call.desc())) {
                        why = broken.get(call.name() + call.desc());
                        if (why != null) {
                            broken.put(key, "calls its own method " + call.name() + "(), which is broken because it " + why);
                            changed = true;
                            break;
                        }
                    } else {
                        why = modMethodReason(call.owner(), call.name(), call.desc());
                        if (why != null) {
                            broken.put(key, "calls " + callText(call) + ", which " + why);
                            changed = true;
                            break;
                        }
                    }
                }
            }
        }
        return broken;
    }

    private String bodyReason(final ClassNode node, final MethodNode method, final Set<Call> modCalls) {
        for (final AbstractInsnNode insn : method.instructions) {
            final String why;
            if (insn instanceof MethodInsnNode call) {
                if (isModCall(call.owner, call.name, call.desc)) {
                    modCalls.add(new Call(call.owner, call.name, call.desc));
                    why = null;
                } else {
                    why = memberReason(node, call.owner, call.name, call.desc, true, "calls ");
                }
            } else if (insn instanceof FieldInsnNode field) {
                if (isOwnField(node, field.owner, field.name, field.desc)) {
                    why = null;
                } else {
                    final boolean read = field.getOpcode() == Opcodes.GETFIELD || field.getOpcode() == Opcodes.GETSTATIC;
                    why = memberReason(node, field.owner, field.name, field.desc, false, read ? "reads " : "writes ");
                }
            } else if (insn instanceof TypeInsnNode type) {
                why = switch (type.getOpcode()) {
                    case Opcodes.NEW -> missingClass(node, type.desc, "creates ");
                    case Opcodes.ANEWARRAY -> missingClass(node, type.desc, "makes an array of ");
                    case Opcodes.CHECKCAST -> missingClass(node, type.desc, "casts to ");
                    case Opcodes.INSTANCEOF -> missingClass(node, type.desc, "checks for ");
                    default -> null;
                };
            } else if (insn instanceof MultiANewArrayInsnNode array) {
                why = missingClass(node, array.desc, "makes an array of ");
            } else if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Type type) {
                why = type.getSort() == Type.METHOD ? null : missingClass(node, type, "uses ");
            } else if (insn instanceof InvokeDynamicInsnNode indy) {
                why = handleReason(node, indy, modCalls);
            } else {
                why = null;
            }
            if (why != null) {
                return why;
            }
        }
        return null;
    }

    private String handleReason(final ClassNode node, final InvokeDynamicInsnNode indy, final Set<Call> modCalls) {
        for (final Object arg : indy.bsmArgs) {
            if (!(arg instanceof Handle handle) || handle.getOwner().startsWith("[")) {
                continue;
            }
            final String why;
            switch (handle.getTag()) {
                case Opcodes.H_GETFIELD, Opcodes.H_GETSTATIC -> {
                    if (isOwnField(node, handle.getOwner(), handle.getName(), handle.getDesc())) {
                        why = null;
                    } else {
                        why = memberReason(node, handle.getOwner(), handle.getName(), handle.getDesc(), false, "reads ");
                    }
                }
                case Opcodes.H_PUTFIELD, Opcodes.H_PUTSTATIC -> {
                    if (isOwnField(node, handle.getOwner(), handle.getName(), handle.getDesc())) {
                        why = null;
                    } else {
                        why = memberReason(node, handle.getOwner(), handle.getName(), handle.getDesc(), false, "writes ");
                    }
                }
                case Opcodes.H_INVOKEVIRTUAL, Opcodes.H_INVOKESTATIC, Opcodes.H_INVOKESPECIAL, Opcodes.H_INVOKEINTERFACE,
                        Opcodes.H_NEWINVOKESPECIAL -> {
                    if (isModCall(handle.getOwner(), handle.getName(), handle.getDesc())) {
                        modCalls.add(new Call(handle.getOwner(), handle.getName(), handle.getDesc()));
                        why = null;
                    } else {
                        why = memberReason(node, handle.getOwner(), handle.getName(), handle.getDesc(), true, "calls ");
                    }
                }
                default -> why = null;
            }
            if (why != null) {
                return why;
            }
        }
        return null;
    }

    private String modMethodReason(final String owner, final String name, final String desc) {
        final MethodRef root = declaredMethod(owner, name, desc);
        if (root == null) {
            return null;
        }
        final String rootKey = refKey(root);
        final String cached = modBroken.get(rootKey);
        if (cached != null) {
            return cached;
        }
        if (modClean.contains(rootKey)) {
            return null;
        }
        final Map<MethodRef, Body> found = new LinkedHashMap<>();
        discover(root, found);
        final Map<MethodRef, String> reasons = new HashMap<>();
        final Deque<MethodRef> work = new ArrayDeque<>();
        for (final Map.Entry<MethodRef, Body> entry : found.entrySet()) {
            if (entry.getValue().direct() != null) {
                reasons.put(entry.getKey(), entry.getValue().direct());
                work.add(entry.getKey());
            }
        }
        while (!work.isEmpty()) {
            final MethodRef broken = work.poll();
            final String why = reasons.get(broken);
            for (final Map.Entry<MethodRef, Body> entry : found.entrySet()) {
                if (reasons.containsKey(entry.getKey())) {
                    continue;
                }
                for (final Edge edge : entry.getValue().calls()) {
                    if (edge.target().equals(broken)) {
                        reasons.put(entry.getKey(), "calls " + callText(edge.call()) + ", which " + why);
                        work.add(entry.getKey());
                        break;
                    }
                }
            }
        }
        for (final MethodRef ref : found.keySet()) {
            final String why = reasons.get(ref);
            if (why != null) {
                modBroken.put(refKey(ref), why);
            } else {
                modClean.add(refKey(ref));
            }
        }
        return reasons.get(root);
    }

    private void discover(final MethodRef ref, final Map<MethodRef, Body> found) {
        if (found.containsKey(ref) || modBroken.containsKey(refKey(ref)) || modClean.contains(refKey(ref))) {
            return;
        }
        final ClassNode node = modNode(ref.owner());
        if (node == null) {
            return;
        }
        final MethodNode method = ownMethod(node, ref.name(), ref.desc());
        if (method == null) {
            return;
        }
        final Set<Call> calls = new LinkedHashSet<>();
        String direct = bodyReason(node, method, calls);
        final List<Edge> edges = new ArrayList<>();
        for (final Call call : calls) {
            final MethodRef target = declaredMethod(call.owner(), call.name(), call.desc());
            if (target == null) {
                continue;
            }
            edges.add(new Edge(call, target));
            if (direct == null) {
                final String cached = modBroken.get(refKey(target));
                if (cached != null) {
                    direct = "calls " + callText(call) + ", which " + cached;
                }
            }
        }
        found.put(ref, new Body(direct, edges));
        for (final Edge edge : edges) {
            discover(edge.target(), found);
        }
    }

    private MethodRef declaredMethod(final String owner, final String name, final String desc) {
        if (owner == null || owner.isEmpty() || owner.charAt(0) == '[') {
            return null;
        }
        String current = owner;
        final Set<String> seen = new HashSet<>();
        while (current != null && seen.add(current)) {
            if (!classes.containsKey(current + ".class")) {
                return null;
            }
            final ClassNode node = modNode(current);
            if (node == null) {
                return null;
            }
            if (ownMethod(node, name, desc) != null) {
                return new MethodRef(current, name, desc);
            }
            if ("<init>".equals(name)) {
                return null;
            }
            current = node.superName;
        }
        return null;
    }

    private boolean isModCall(final String owner, final String name, final String desc) {
        return declaredMethod(owner, name, desc) != null;
    }

    private ClassNode modNode(final String name) {
        if (modNodes.containsKey(name)) {
            return modNodes.get(name);
        }
        final byte[] bytes = classes.get(name + ".class");
        if (bytes == null) {
            return null;
        }
        try {
            final ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            modNodes.put(name, node);
            return node;
        } catch (final RuntimeException e) {
            modNodes.put(name, null);
            return null;
        }
    }

    private static MethodNode ownMethod(final ClassNode node, final String name, final String desc) {
        for (final MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(desc)) {
                return method;
            }
        }
        return null;
    }

    private Set<String> modBodyReferences(final String owner, final String name, final String desc) {
        final ClassNode node = modNode(owner);
        if (node == null) {
            return null;
        }
        final MethodNode method = ownMethod(node, name, desc);
        if (method == null) {
            return null;
        }
        final Set<String> out = new LinkedHashSet<>();
        for (final AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                addReference(out, "M " + call.owner + " " + call.name + " " + call.desc);
            } else if (insn instanceof FieldInsnNode field) {
                addReference(out, "F " + field.owner + " " + field.name + " " + field.desc);
            }
        }
        return out;
    }

    private static void addReference(final Set<String> out, final String reference) {
        if (!out.add(reference)) {
            out.add("2 " + reference);
        }
    }

    private static String callText(final Call call) {
        return simple(call.owner()) + "." + call.name() + prettyDesc(call.desc());
    }

    private static String refKey(final MethodRef method) {
        return method.owner() + " " + method.name() + " " + method.desc();
    }

    private String memberReason(final ClassNode node, final String owner, final String name, final String desc,
            final boolean method, final String verb) {
        if (owner == null || owner.isEmpty() || owner.charAt(0) == '[') {
            return null;
        }
        final ClassModel.Info info = model.info(owner);
        if (info == null) {
            if (owner.equals(node.name) || !ApiCheck.isGameName(owner)) {
                return null;
            }
            return broken(owner, name, desc, method, verb);
        }
        if (!ApiCheck.isGameName(owner) && !model.isLegacy(owner)) {
            return null;
        }
        final ClassModel.Lookup lookup = method ? model.method(owner, name, desc) : model.field(owner, name, desc);
        return lookup.missing() ? broken(owner, name, desc, method, verb) : null;
    }

    private static String broken(final String owner, final String name, final String desc, final boolean method, final String verb) {
        return verb + simple(owner) + "." + name + (method ? prettyDesc(desc) : " : " + simpleType(Type.getType(desc)))
                + ", which 26.3 lacks";
    }

    private String missingClass(final ClassNode node, final String desc, final String verb) {
        return missingClass(node, desc.startsWith("[") ? Type.getType(desc) : Type.getObjectType(desc), verb);
    }

    private String missingClass(final ClassNode node, final Type type, final String verb) {
        Type element = type;
        while (element.getSort() == Type.ARRAY) {
            element = element.getElementType();
        }
        if (element.getSort() != Type.OBJECT) {
            return null;
        }
        final String owner = element.getInternalName();
        if (owner.equals(node.name) || !ApiCheck.isGameName(owner) || model.isLegacy(owner) || model.info(owner) != null) {
            return null;
        }
        return verb + simple(owner) + ", which 26.3 lacks";
    }

    private static boolean isOwnField(final ClassNode node, final String owner, final String name, final String desc) {
        if (!node.name.equals(owner)) {
            return false;
        }
        for (final FieldNode field : node.fields) {
            if (field.name.equals(name) && field.desc.equals(desc)) {
                return true;
            }
        }
        return false;
    }

    private static String methodKey(final MethodNode method) {
        return method.name + method.desc;
    }

    private static String prettyDesc(final String desc) {
        final StringBuilder out = new StringBuilder("(");
        final Type[] args = Type.getArgumentTypes(desc);
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(simpleType(args[i]));
        }
        return out.append(')').toString();
    }

    private static String simpleType(final Type type) {
        final String name = type.getClassName();
        final int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    private List<String> matchSelector(final String selector, final List<String> targets) {
        if (selector.contains("*") || selector.startsWith("/") || selector.contains("<clinit>")) {
            return List.of("?");
        }
        final Matcher matcher = SELECTOR.matcher(selector.replace(" ", ""));
        if (!matcher.matches()) {
            return List.of("?");
        }
        final String owner = matcher.group(1);
        final String name = matcher.group(2);
        final String desc = matcher.group(3);
        final List<String> found = new ArrayList<>();
        for (final String target : targets) {
            if (owner != null && !owner.equals(target)) {
                continue;
            }
            final ClassModel.Info info = model.info(target);
            if (info == null) {
                continue;
            }
            for (final String key : info.methods().keySet()) {
                final int space = key.indexOf(' ');
                if (key.substring(0, space).equals(name) && (desc == null || key.substring(space + 1).equals(desc))) {
                    found.add(key.substring(space + 1));
                }
            }
        }
        found.sort(null);
        return found;
    }

    private boolean memberExists(final String reference, final boolean method) {
        final Matcher m = Pattern.compile("^L([^;]+);([^(:]+)(?::)?(.*)$").matcher(reference.replace(" ", ""));
        if (!m.matches() || m.group(3).isEmpty()) {
            return true;
        }
        final String owner = m.group(1);
        if (model.info(owner) == null) {
            return !owner.startsWith("net/minecraft/") && !owner.startsWith("com/mojang/") && !owner.startsWith("net/minecraftforge/");
        }
        final ClassModel.Lookup lookup = method ? model.method(owner, m.group(2), m.group(3)) : model.field(owner, m.group(2), m.group(3));
        return !lookup.missing();
    }

    private boolean hasField(final String owner, final String name, final String desc) {
        return model.field(owner, name, desc).found();
    }

    private boolean declares(final String owner, final String name, final String desc) {
        final ClassModel.Info info = model.info(owner);
        return info != null && info.methods().containsKey(name + " " + desc);
    }

    private String shadowGetterField(final ClassNode node, final List<String> present, final String name, final MethodNode method) {
        final String prefix = name.startsWith("get") ? "get" : name.startsWith("is") ? "is" : null;
        if (prefix == null || name.length() == prefix.length() || !method.desc.startsWith("()") || method.desc.endsWith(")V")) {
            return null;
        }
        final String rest = name.substring(prefix.length());
        final String field = Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
        final String desc = Type.getReturnType(method.desc).getDescriptor();
        final boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
        for (final String target : present) {
            final ClassModel.Info info = model.info(target);
            final Integer access = info == null ? null : info.fields().get(field + " " + desc);
            if (access == null || ((access & Opcodes.ACC_STATIC) != 0) != isStatic) {
                return null;
            }
        }
        for (final FieldNode existing : node.fields) {
            if (existing.name.equals(field) && (!existing.desc.equals(desc)
                    || find(existing.visibleAnnotations, existing.invisibleAnnotations, SHADOW) == null)) {
                return null;
            }
        }
        return field;
    }

    private void implementGetter(final ClassNode node, final List<String> present, final MethodNode method, final AnnotationNode shadow,
            final String field) {
        final String desc = Type.getReturnType(method.desc).getDescriptor();
        final boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
        if (node.fields.stream().noneMatch(f -> f.name.equals(field) && f.desc.equals(desc))) {
            final FieldNode added = new FieldNode(Opcodes.ACC_PRIVATE | (isStatic ? Opcodes.ACC_STATIC : 0), field, desc, null, null);
            added.visibleAnnotations = new ArrayList<>(List.of(new AnnotationNode(SHADOW)));
            final boolean isFinal = present.stream().map(model::info).anyMatch(info -> info != null
                    && (info.fields().getOrDefault(field + " " + desc, 0) & Opcodes.ACC_FINAL) != 0);
            if (isFinal) {
                added.visibleAnnotations.add(new AnnotationNode("Lorg/spongepowered/asm/mixin/Final;"));
            }
            node.fields.add(added);
        }
        remove(method, shadow);
        method.access &= ~(Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE);
        final InsnList body = new InsnList();
        if (isStatic) {
            body.add(new FieldInsnNode(Opcodes.GETSTATIC, node.name, field, desc));
        } else {
            body.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            body.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, field, desc));
        }
        body.add(new InsnNode(Type.getReturnType(method.desc).getOpcode(Opcodes.IRETURN)));
        method.instructions = body;
        method.tryCatchBlocks = new ArrayList<>();
        method.localVariables = null;
        method.maxStack = Type.getReturnType(method.desc).getSize();
        method.maxLocals = isStatic ? 0 : 1;
        if (node.interfaces.isEmpty()) {
            final String unique = "legacy$" + simple(node.name).replace('.', '$') + "$" + method.name;
            renameReferences(node, method.name, method.desc, unique);
            method.name = unique;
        }
    }

    private boolean declaresField(final String owner, final String name, final String desc) {
        final ClassModel.Info info = model.info(owner);
        return info != null && info.fields().containsKey(name + " " + desc);
    }

    private boolean aliasMatches(final AnnotationNode shadow, final String target, final String desc) {
        final Object aliases = get(shadow, "aliases");
        if (aliases instanceof List<?> list) {
            for (final Object alias : list) {
                if (hasField(target, alias.toString(), desc)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String stripPrefix(final String name, final AnnotationNode shadow) {
        final String p = shadowPrefix(shadow);
        return name.startsWith(p) ? name.substring(p.length()) : name;
    }

    private static String shadowPrefix(final AnnotationNode shadow) {
        final Object prefix = get(shadow, "prefix");
        return prefix instanceof String s ? s : "shadow$";
    }

    private static void renameReferences(final ClassNode node, final String oldName, final String desc, final String newName) {
        for (final MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call) {
                    if (node.name.equals(call.owner) && oldName.equals(call.name) && desc.equals(call.desc)) {
                        call.name = newName;
                    }
                } else if (insn instanceof FieldInsnNode field) {
                    if (node.name.equals(field.owner) && oldName.equals(field.name) && desc.equals(field.desc)) {
                        field.name = newName;
                    }
                } else if (insn instanceof InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof Handle handle && node.name.equals(handle.getOwner())
                                && oldName.equals(handle.getName()) && desc.equals(handle.getDesc())) {
                            indy.bsmArgs[i] = new Handle(handle.getTag(), handle.getOwner(), newName, handle.getDesc(), handle.isInterface());
                        }
                    }
                }
            }
        }
    }

    private String renamedShadowField(final List<String> present, final String name, final String desc) {
        for (final String target : present) {
            final String retarget = rules.retarget(target, name, desc);
            if (retarget != null && hasField(target, retarget, desc)) {
                return retarget;
            }
            final Rules.FieldRule rule = rules.field(target, name, desc);
            if (rule != null && rule.kind() == Rules.FieldKind.RENAME && target.equals(rule.hookOwner())
                    && hasField(target, rule.hookName(), desc)) {
                return rule.hookName();
            }
        }
        return null;
    }

    private String narrowedShadowField(final List<String> present, final String name, final String oldDesc) {
        final Type old = Type.getType(oldDesc);
        if (old.getSort() != Type.OBJECT) {
            return null;
        }
        String found = null;
        for (final String target : present) {
            for (final String owner : model.supertypes(target)) {
                final ClassModel.Info info = model.info(owner);
                if (info == null) {
                    continue;
                }
                for (final String key : info.fields().keySet()) {
                    final int space = key.indexOf(' ');
                    if (!key.substring(0, space).equals(name)) {
                        continue;
                    }
                    final String desc = key.substring(space + 1);
                    final Type now = Type.getType(desc);
                    if (desc.equals(oldDesc) || now.getSort() != Type.OBJECT
                            || !model.isAssignable(old.getInternalName(), now.getInternalName())) {
                        continue;
                    }
                    if (found != null && !found.equals(desc)) {
                        return null;
                    }
                    found = desc;
                }
            }
        }
        return found;
    }

    private static void rewriteShadowField(final ClassNode node, final FieldNode field, final String name, final String oldDesc,
            final String newDesc) {
        field.desc = newDesc;
        final Type type = Type.getType(newDesc);
        final String internal = type.getSort() == Type.OBJECT ? type.getInternalName() : null;
        for (final MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof FieldInsnNode access && node.name.equals(access.owner) && field.name.equals(access.name)
                        && oldDesc.equals(access.desc)) {
                    access.desc = newDesc;
                    if (internal != null && (access.getOpcode() == Opcodes.PUTFIELD || access.getOpcode() == Opcodes.PUTSTATIC)) {
                        method.instructions.insertBefore(access, new TypeInsnNode(Opcodes.CHECKCAST, internal));
                    }
                }
            }
        }
        for (final MethodNode method : node.methods) {
            final AnnotationNode accessor = find(method.visibleAnnotations, method.invisibleAnnotations, ACCESSOR);
            if (accessor != null && name.equals(accessorField(method, accessor))) {
                rewriteAccessor(node, method, oldDesc, newDesc);
            }
        }
    }

    private static void rewriteAccessor(final ClassNode node, final MethodNode method, final String oldDesc, final String newDesc) {
        final Type old = Type.getType(oldDesc);
        final Type now = Type.getType(newDesc);
        final Type[] args = Type.getArgumentTypes(method.desc);
        final Type result = Type.getReturnType(method.desc);
        final boolean getter = result.equals(old);
        final boolean setter = args.length > 0 && args[args.length - 1].equals(old);
        if (!getter && !setter) {
            return;
        }
        final String oldMethodDesc = method.desc;
        final StringBuilder desc = new StringBuilder("(");
        for (int i = 0; i < args.length; i++) {
            desc.append(i == args.length - 1 && setter ? now.getDescriptor() : args[i].getDescriptor());
        }
        desc.append(')').append(getter ? now.getDescriptor() : result.getDescriptor());
        method.desc = desc.toString();
        final String internal = now.getSort() == Type.OBJECT ? now.getInternalName() : null;
        for (final MethodNode caller : node.methods) {
            for (AbstractInsnNode insn = caller.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn instanceof MethodInsnNode call && node.name.equals(call.owner) && method.name.equals(call.name)
                        && oldMethodDesc.equals(call.desc)) {
                    call.desc = method.desc;
                    if (setter && internal != null) {
                        caller.instructions.insertBefore(call, new TypeInsnNode(Opcodes.CHECKCAST, internal));
                    }
                }
            }
        }
    }

    private String renamedShadowMethod(final List<String> present, final String name, final String desc) {
        for (final String target : present) {
            final String retarget = rules.retarget(target, name, desc);
            if (retarget != null && declares(target, retarget, desc)) {
                return retarget;
            }
            final Rules.MethodRule rule = rules.method(target, name, desc);
            if (rule != null && rule.kind() == Rules.Kind.RENAME && rule.newDesc().equals(desc) && declares(target, rule.newName(), desc)) {
                return rule.newName();
            }
        }
        return null;
    }

    private String renamedField(final List<String> present, final String name, final String desc) {
        for (final String target : present) {
            final String retarget = rules.retarget(target, name, desc);
            if (retarget != null && hasField(target, retarget, desc)) {
                return retarget;
            }
            final Rules.FieldRule rule = rules.field(target, name, desc);
            if (rule != null && rule.kind() == Rules.FieldKind.RENAME && hasField(target, rule.hookName(), desc)) {
                return rule.hookName();
            }
        }
        return null;
    }

    private String renamedMethod(final List<String> present, final String name, final String desc) {
        for (final String target : present) {
            final String retarget = rules.retarget(target, name, desc);
            if (retarget != null && model.method(target, retarget, desc).found()) {
                return retarget;
            }
            final Rules.MethodRule rule = rules.method(target, name, desc);
            if (rule != null && rule.kind() == Rules.Kind.RENAME && rule.newDesc().equals(desc) && model.method(target, rule.newName(), desc).found()) {
                return rule.newName();
            }
        }
        return null;
    }

    private static void setValue(final AnnotationNode annotation, final String key, final Object value) {
        if (annotation.values == null) {
            annotation.values = new ArrayList<>();
        }
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) {
                annotation.values.set(i + 1, value);
                return;
            }
        }
        annotation.values.add(key);
        annotation.values.add(value);
    }

    private static String accessorField(final MethodNode method, final AnnotationNode accessor) {
        final Object value = get(accessor, "value");
        if (value instanceof String s && !s.isEmpty()) {
            return s;
        }
        for (final String prefix : new String[] {"get", "set", "is"}) {
            if (method.name.startsWith(prefix) && method.name.length() > prefix.length()) {
                final String rest = method.name.substring(prefix.length());
                return Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
            }
        }
        return null;
    }

    private static String invokerMethod(final MethodNode method, final AnnotationNode invoker) {
        final Object value = get(invoker, "value");
        if (value instanceof String s && !s.isEmpty()) {
            return s;
        }
        for (final String prefix : new String[] {"call", "invoke", "new", "create"}) {
            if (method.name.startsWith(prefix) && method.name.length() > prefix.length()) {
                if (prefix.equals("new") || prefix.equals("create")) {
                    return "<init>";
                }
                final String rest = method.name.substring(prefix.length());
                return Character.toLowerCase(rest.charAt(0)) + rest.substring(1);
            }
        }
        return null;
    }

    private static List<AnnotationNode> injectors(final MethodNode method) {
        final List<AnnotationNode> out = new ArrayList<>();
        for (final List<AnnotationNode> list : java.util.Arrays.asList(method.visibleAnnotations, method.invisibleAnnotations)) {
            if (list != null) {
                list.stream().filter(a -> INJECTORS.contains(a.desc)).forEach(out::add);
            }
        }
        return out;
    }

    private static boolean dropCounts(final AnnotationNode injector) {
        if (injector.values == null) {
            return false;
        }
        boolean dropped = false;
        for (int i = injector.values.size() - 2; i >= 0; i -= 2) {
            final Object key = injector.values.get(i);
            if ("require".equals(key) || "allow".equals(key)) {
                injector.values.remove(i + 1);
                injector.values.remove(i);
                dropped = true;
            }
        }
        return dropped;
    }

    private static void remove(final MethodNode method, final AnnotationNode annotation) {
        if (method.visibleAnnotations != null) {
            method.visibleAnnotations.remove(annotation);
        }
        if (method.invisibleAnnotations != null) {
            method.invisibleAnnotations.remove(annotation);
        }
    }

    private static AnnotationNode find(final List<AnnotationNode> list, final String desc) {
        if (list != null) {
            for (final AnnotationNode annotation : list) {
                if (desc.equals(annotation.desc)) {
                    return annotation;
                }
            }
        }
        return null;
    }

    private static AnnotationNode find(final List<AnnotationNode> a, final List<AnnotationNode> b, final String desc) {
        final AnnotationNode found = find(a, desc);
        return found != null ? found : find(b, desc);
    }

    private static Object get(final AnnotationNode annotation, final String key) {
        if (annotation.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) {
                return annotation.values.get(i + 1);
            }
        }
        return null;
    }

    private static String simple(final String internalName) {
        return internalName.substring(internalName.lastIndexOf('/') + 1);
    }

    private void remapAnnotations(final ClassNode node) {
        remapAll(node.visibleAnnotations);
        remapAll(node.invisibleAnnotations);
        for (final MethodNode method : node.methods) {
            remapAll(method.visibleAnnotations);
            remapAll(method.invisibleAnnotations);
        }
        for (final FieldNode field : node.fields) {
            remapAll(field.visibleAnnotations);
            remapAll(field.invisibleAnnotations);
        }
    }

    private void remapAll(final List<AnnotationNode> annotations) {
        if (annotations != null) {
            annotations.forEach(this::remap);
        }
    }

    private void remap(final AnnotationNode annotation) {
        if (annotation.values == null) {
            return;
        }
        for (int i = 1; i < annotation.values.size(); i += 2) {
            annotation.values.set(i, remapValue(annotation.values.get(i)));
        }
    }

    private Object remapValue(final Object value) {
        if (value instanceof String s) {
            return remapString(s);
        }
        if (value instanceof AnnotationNode nested) {
            remap(nested);
            return nested;
        }
        if (value instanceof List<?> list) {
            final List<Object> out = new ArrayList<>(list.size());
            for (final Object item : list) {
                out.add(remapValue(item));
            }
            return out;
        }
        return value;
    }

    String remapString(final String s) {
        if (s.indexOf(';') >= 0) {
            final Matcher matcher = DESC_CLASS.matcher(s);
            final StringBuilder out = new StringBuilder();
            while (matcher.find()) {
                matcher.appendReplacement(out, Matcher.quoteReplacement("L" + rules.mapClass(matcher.group(1)) + ";"));
            }
            matcher.appendTail(out);
            return out.toString();
        }
        if (s.matches("[A-Za-z0-9_$]+([./][A-Za-z0-9_$]+)+")) {
            final boolean dotted = s.indexOf('.') >= 0;
            final String internal = s.replace('.', '/');
            final String mapped = rules.mapClass(internal);
            if (!mapped.equals(internal)) {
                return dotted ? mapped.replace('/', '.') : mapped;
            }
        }
        return s;
    }

    private JsonObject remapRefmap(final JsonObject refmap) {
        final JsonObject out = new JsonObject();
        for (final String key : refmap.keySet()) {
            out.add(key, remapJson(refmap.get(key)));
        }
        return out;
    }

    private JsonElement remapJson(final JsonElement element) {
        if (element.isJsonObject()) {
            final JsonObject out = new JsonObject();
            for (final String key : element.getAsJsonObject().keySet()) {
                out.add(key, remapJson(element.getAsJsonObject().get(key)));
            }
            return out;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return new JsonPrimitive(remapString(element.getAsString()));
        }
        return element;
    }

    private static Map<String, Map<String, String>> readMappings(final JsonObject refmap) {
        final Map<String, Map<String, String>> out = new HashMap<>();
        if (refmap.has("mappings") && refmap.get("mappings").isJsonObject()) {
            final JsonObject mappings = refmap.getAsJsonObject("mappings");
            for (final String mixin : mappings.keySet()) {
                final Map<String, String> entries = new HashMap<>();
                if (mappings.get(mixin).isJsonObject()) {
                    final JsonObject map = mappings.getAsJsonObject(mixin);
                    for (final String key : map.keySet()) {
                        entries.put(key, map.get(key).getAsString());
                    }
                }
                out.put(mixin, entries);
            }
        }
        return out;
    }
}
