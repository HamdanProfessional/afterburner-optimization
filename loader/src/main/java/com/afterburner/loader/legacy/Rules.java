package com.afterburner.loader.legacy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Type;
import org.objectweb.asm.commons.Remapper;

public final class Rules {
    public enum Kind { RENAME, CALL, STATIC, ADAPT, LISTENER, SUPER, SUPERCALL }

    public record MethodRule(Kind kind, String owner, String name, String desc, String newOwner, String newName, String newDesc,
            List<Conv> args, Conv ret) {
    }

    public record BridgeRule(String owner, String newName, String newDesc, String oldName, String oldDesc, String hookOwner,
            String hookName, String hookDesc) {
    }

    public record DefaultRule(String owner, String name, String desc, String hookOwner, String hookName, String hookDesc) {
    }

    public record RetargetRule(String owner, String name, String desc, String newName) {
        public boolean method() {
            return desc.startsWith("(");
        }
    }

    public record AnchorRule(String owner, String name, String oldDesc, String newName, String newDesc) {
    }

    public enum FieldKind { RENAME, GETFIELD, GETSTATIC, PUTFIELD }

    public record FieldRule(FieldKind kind, String owner, String name, String desc, String hookOwner, String hookName, String hookDesc) {
    }

    public record Conv(String name, List<Type> oldTypes, Type newType, String toNewOwner, String toNewName, List<String[]> toOld) {
    }

    private final Map<String, String> classes = new HashMap<>();
    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, String> reverse = new HashMap<>();
    private final Map<String, MethodRule> methods = new HashMap<>();
    private final Map<String, MethodRule> supers = new HashMap<>();
    private final Map<String, MethodRule> supercalls = new HashMap<>();
    private final Map<String, String> lambdas = new HashMap<>();
    private final Map<String, Map<String, String>> lambdasByInterface = new HashMap<>();
    private final Map<String, MethodRule> wildMethods = new HashMap<>();
    private final Map<String, FieldRule> fields = new HashMap<>();
    private final Map<String, FieldRule> wildFields = new HashMap<>();
    private final Map<String, FieldRule> fieldWrites = new HashMap<>();
    private final Map<String, String> retargets = new HashMap<>();
    private final Map<String, List<RetargetRule>> retargetsByName = new HashMap<>();
    private final Map<String, AnchorRule> anchors = new HashMap<>();
    private final Map<String, Conv> convs = new HashMap<>();
    private final Map<String, List<MethodRule>> overridable = new HashMap<>();
    private final Map<String, List<BridgeRule>> bridges = new HashMap<>();
    private final Map<String, List<DefaultRule>> defaults = new HashMap<>();
    private final Set<String> constructorHooks = new HashSet<>();
    private final List<String> problems = new ArrayList<>();
    private final StringBuilder text = new StringBuilder();
    private String hash;

    private final Remapper remapper = new Remapper() {
        @Override
        public String map(final String internalName) {
            return mapClass(internalName);
        }
    };

    public static Rules bundled(final String extra) {
        final Rules rules = new Rules();
        for (final String file : List.of("rules.map", "moved.map")) {
            try (InputStream in = Rules.class.getResourceAsStream("/afterburner_loader/legacy/" + file)) {
                if (in != null) {
                    rules.read(new InputStreamReader(in, StandardCharsets.UTF_8), file);
                }
            } catch (final IOException e) {
                rules.problems.add("could not read " + file + ": " + e.getMessage());
            }
        }
        if (extra != null) {
            rules.read(new StringReader(extra), "extra rules");
        }
        return rules;
    }

    public static Rules of(final String text) {
        final Rules rules = new Rules();
        rules.read(new StringReader(text), "rules");
        return rules;
    }

    public void read(final Reader source, final String fileName) {
        final List<String[]> later = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(source)) {
            String line;
            int number = 0;
            while ((line = reader.readLine()) != null) {
                number++;
                text.append(line).append('\n');
                final int hashMark = line.indexOf('#');
                if (hashMark >= 0) {
                    line = line.substring(0, hashMark);
                }
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                final String[] p = line.split("\\s+");
                try {
                    switch (p[0]) {
                        case "CLASS" -> {
                            need(p, 3);
                            if (!fileName.endsWith("moved.map")) {
                                classes.put(p[1], p[2]);
                                reverse.putIfAbsent(p[2], p[1]);
                            } else if (classes.putIfAbsent(p[1], p[2]) == null) {
                                reverse.putIfAbsent(p[2], p[1]);
                            }
                        }
                        case "CONV" -> {
                            need(p, 6);
                            final List<String[]> back = new ArrayList<>();
                            final boolean none = "-".equals(p[2]);
                            if (!none) {
                                for (final String part : p[5].split(",")) {
                                    back.add(split(part));
                                }
                            }
                            final String[] toNew = split(p[4]);
                            convs.put(p[1], new Conv(p[1], none ? List.of() : List.of(Type.getArgumentTypes("(" + p[2] + ")V")), Type.getType(p[3]),
                                    toNew[0], toNew[1], back));
                        }
                        default -> later.add(prefix(p, fileName + ":" + number));
                    }
                } catch (final RuntimeException e) {
                    problems.add(fileName + ":" + number + ": " + e.getMessage());
                }
            }
        } catch (final IOException e) {
            problems.add("could not read " + fileName + ": " + e.getMessage());
        }
        for (final String[] q : later) {
            final String where = q[0];
            final String[] p = java.util.Arrays.copyOfRange(q, 1, q.length);
            try {
                switch (p[0]) {
                    case "RENAME" -> {
                        need(p, 5);
                        addMethod(new MethodRule(Kind.RENAME, p[1], p[2], p[3], p[1], p[4], p[3], null, null));
                    }
                    case "CALL" -> {
                        need(p, 5);
                        addMethod(new MethodRule(Kind.CALL, p[1], p[2], p[3], p[1], p[2], p[4], null, null));
                    }
                    case "STATIC", "LISTENER" -> {
                        need(p, 7);
                        addMethod(new MethodRule(p[0].equals("STATIC") ? Kind.STATIC : Kind.LISTENER, p[1], p[2], p[3], p[4], p[5], p[6],
                                null, null));
                        if ("<init>".equals(p[2])) {
                            constructorHooks.add(p[1]);
                        }
                    }
                    case "ADAPT" -> {
                        need(p, 8);
                        final List<Conv> args = new ArrayList<>();
                        for (final String name : p[6].split(",")) {
                            args.add(conv(name));
                        }
                        final MethodRule rule = new MethodRule(Kind.ADAPT, p[1], p[2], p[3], p[1], p[4], p[5], args, conv(p[7]));
                        checkAdapt(rule);
                        addMethod(rule);
                    }
                    case "BRIDGE" -> {
                        need(p, 9);
                        addBridge(new BridgeRule(p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8]));
                    }
                    case "DEFAULT" -> {
                        need(p, 7);
                        addDefault(new DefaultRule(p[1], p[2], p[3], p[4], p[5], p[6]));
                    }
                    case "SUPER" -> {
                        need(p, 5);
                        final List<Conv> args = new ArrayList<>();
                        for (final String name : p[4].split(",")) {
                            args.add(conv(name));
                        }
                        final MethodRule rule = new MethodRule(Kind.SUPER, p[1], "<init>", p[2], p[1], "<init>", p[3], args, null);
                        checkAdapt(rule);
                        addSuper(rule);
                    }
                    case "PARENT" -> {
                        need(p, 3);
                        parents.put(p[1], p[2]);
                    }
                    case "SUPERCALL" -> {
                        need(p, 7);
                        addSuperCall(new MethodRule(Kind.SUPERCALL, p[1], p[2], p[3], p[4], p[5], p[6], null, null));
                    }
                    case "FRENAME" -> {
                        if (p.length != 6) {
                            need(p, 5);
                        }
                        addField(new FieldRule(FieldKind.RENAME, p[1], p[2], p[3], p.length > 5 ? p[5] : p[1], p[4], p[3]));
                    }
                    case "RETARGET" -> {
                        need(p, 5);
                        addRetarget(new RetargetRule(p[1], p[2], p[3], p[4]));
                    }
                    case "ANCHOR" -> {
                        need(p, 6);
                        addAnchor(new AnchorRule(p[1], p[2], p[3], p[4], p[5]));
                    }
                    case "PUTFIELD" -> {
                        need(p, 7);
                        fieldWrites.put(p[1] + " " + p[2] + " " + p[3], new FieldRule(FieldKind.PUTFIELD, p[1], p[2], p[3], p[4], p[5], p[6]));
                    }
                    case "GETFIELD", "GETSTATIC" -> {
                        need(p, 7);
                        addField(new FieldRule(p[0].equals("GETFIELD") ? FieldKind.GETFIELD : FieldKind.GETSTATIC, p[1], p[2], p[3], p[4],
                                p[5], p[6]));
                    }
                    case "LAMBDA" -> {
                        need(p, 5);
                        lambdas.put(p[1] + " " + p[2] + p[3], p[4]);
                        lambdasByInterface.computeIfAbsent(p[1], k -> new HashMap<>()).put(p[2] + p[3], p[4]);
                    }
                    default -> problems.add(where + ": unknown rule " + p[0]);
                }
            } catch (final RuntimeException e) {
                problems.add(where + ": " + e.getMessage());
            }
        }
        hash = null;
    }

    private static String[] prefix(final String[] p, final String where) {
        final String[] out = new String[p.length + 1];
        out[0] = where;
        System.arraycopy(p, 0, out, 1, p.length);
        return out;
    }

    private Conv conv(final String name) {
        if ("-".equals(name)) {
            return null;
        }
        final Conv conv = convs.get(name);
        if (conv == null) {
            throw new IllegalArgumentException("no CONV named " + name);
        }
        return conv;
    }

    private static void checkAdapt(final MethodRule rule) {
        final Type[] oldArgs = Type.getArgumentTypes(rule.desc());
        final Type[] newArgs = Type.getArgumentTypes(rule.newDesc());
        final boolean dropsEverything = newArgs.length == 0 && rule.args().size() == 1 && rule.args().get(0) == null;
        if (rule.args().size() != newArgs.length && !dropsEverything) {
            throw new IllegalArgumentException("ADAPT " + rule.name() + ": " + newArgs.length + " new parameters, " + rule.args().size() + " conversions");
        }
        int at = 0;
        if (!dropsEverything) {
            for (int i = 0; i < newArgs.length; i++) {
                final Conv conv = rule.args().get(i);
                if (conv == null) {
                    if (at >= oldArgs.length || !oldArgs[at].equals(newArgs[i])) {
                        throw new IllegalArgumentException("ADAPT " + rule.name() + ": parameter " + i + " differs but has no conversion");
                    }
                    at++;
                } else {
                    if (!conv.newType().equals(newArgs[i])) {
                        throw new IllegalArgumentException("ADAPT " + rule.name() + ": " + conv.name() + " makes " + conv.newType() + ", not " + newArgs[i]);
                    }
                    for (final Type type : conv.oldTypes()) {
                        if (at >= oldArgs.length || !oldArgs[at].equals(type)) {
                            throw new IllegalArgumentException("ADAPT " + rule.name() + ": " + conv.name() + " doesn't match old parameter " + at);
                        }
                        at++;
                    }
                }
            }
        } else {
            at = oldArgs.length;
        }
        if (at != oldArgs.length) {
            throw new IllegalArgumentException("ADAPT " + rule.name() + ": " + (oldArgs.length - at) + " old parameters left over");
        }
        final Type oldRet = Type.getReturnType(rule.desc());
        final Type newRet = Type.getReturnType(rule.newDesc());
        if (rule.ret() == null ? !oldRet.equals(newRet)
                : !(rule.ret().oldTypes().size() == 1 && rule.ret().oldTypes().get(0).equals(oldRet) && rule.ret().newType().equals(newRet))) {
            throw new IllegalArgumentException("ADAPT " + rule.name() + ": return types " + oldRet + " / " + newRet + " don't fit the conversion");
        }
    }

    private void addSuper(final MethodRule rule) {
        supers.put(rule.owner() + " " + rule.desc(), rule);
    }

    private void addSuperCall(final MethodRule rule) {
        supercalls.put(rule.owner() + " " + rule.name() + " " + rule.desc(), rule);
    }

    private void addMethod(final MethodRule rule) {
        final String key = rule.name() + " " + rule.desc();
        if ("*".equals(rule.owner())) {
            wildMethods.put(key, rule);
        } else {
            methods.put(rule.owner() + " " + key, rule);
            if (rule.kind() == Kind.ADAPT || rule.kind() == Kind.RENAME) {
                overridable.computeIfAbsent(rule.owner(), k -> new ArrayList<>()).add(rule);
            }
        }
    }

    private void addField(final FieldRule rule) {
        final String key = rule.name() + " " + rule.desc();
        if ("*".equals(rule.owner())) {
            wildFields.put(key, rule);
        } else {
            fields.put(rule.owner() + " " + key, rule);
        }
    }

    private void addRetarget(final RetargetRule rule) {
        retargets.put(rule.owner() + " " + rule.name() + " " + rule.desc(), rule.newName());
        retargetsByName.computeIfAbsent(rule.owner() + " " + rule.name(), k -> new ArrayList<>()).add(rule);
    }

    private void addAnchor(final AnchorRule rule) {
        if (!rule.oldDesc().startsWith("(") || !rule.newDesc().startsWith("(")) {
            throw new IllegalArgumentException("ANCHOR " + rule.owner() + "." + rule.name() + ": both descriptors must be methods");
        }
        anchors.put(rule.owner() + " " + rule.name() + " " + rule.oldDesc(), rule);
    }

    private void addBridge(final BridgeRule rule) {
        if (!rule.hookDesc().startsWith("(L" + rule.owner() + ";") && !rule.hookDesc().startsWith("(Ljava/lang/Object;")) {
            throw new IllegalArgumentException("BRIDGE " + rule.owner() + "." + rule.newName() + ": hook descriptor " + rule.hookDesc()
                    + " does not take the owner first");
        }
        final Type[] hook = Type.getArgumentTypes(rule.hookDesc());
        final Type[] args = Type.getArgumentTypes(rule.newDesc());
        boolean shaped = hook.length == args.length + 2
                && "java/lang/invoke/MethodHandle".equals(hook[hook.length - 1].getInternalName())
                && Type.getReturnType(rule.hookDesc()).equals(Type.getReturnType(rule.newDesc()));
        for (int i = 0; shaped && i < args.length; i++) {
            shaped = hook[i + 1].equals(args[i]);
        }
        if (!shaped) {
            throw new IllegalArgumentException("BRIDGE " + rule.owner() + "." + rule.newName() + ": hook descriptor " + rule.hookDesc()
                    + " is not (owner, " + rule.newDesc() + " arguments, MethodHandle) returning the new method's type");
        }
        bridges.computeIfAbsent(rule.owner(), k -> new ArrayList<>()).add(rule);
    }

    private void addDefault(final DefaultRule rule) {
        if (!rule.hookDesc().startsWith("(L" + rule.owner() + ";")) {
            throw new IllegalArgumentException("DEFAULT " + rule.owner() + "." + rule.name() + ": hook descriptor " + rule.hookDesc()
                    + " does not take the owner first");
        }
        if (!Type.getReturnType(rule.hookDesc()).equals(Type.getReturnType(rule.desc()))) {
            throw new IllegalArgumentException("DEFAULT " + rule.owner() + "." + rule.name() + ": hook returns "
                    + Type.getReturnType(rule.hookDesc()) + ", not " + Type.getReturnType(rule.desc()));
        }
        defaults.computeIfAbsent(rule.owner(), k -> new ArrayList<>()).add(rule);
    }

    private static void need(final String[] p, final int count) {
        if (p.length != count) {
            throw new IllegalArgumentException(p[0] + " takes " + (count - 1) + " values, not " + (p.length - 1));
        }
    }

    private static String[] split(final String ref) {
        final int dot = ref.lastIndexOf('.');
        if (dot <= 0) {
            throw new IllegalArgumentException("not owner.name: " + ref);
        }
        return new String[] {ref.substring(0, dot), ref.substring(dot + 1)};
    }

    public String mapParent(final String superName) {
        if (superName == null) {
            return null;
        }
        return parents.getOrDefault(superName, superName);
    }

    public String mapClass(final String name) {
        if (name == null) {
            return null;
        }
        final String mapped = classes.get(name);
        if (mapped != null) {
            return mapped;
        }
        final int dollar = name.lastIndexOf('$');
        if (dollar > 0) {
            final String outer = mapClass(name.substring(0, dollar));
            if (!outer.equals(name.substring(0, dollar))) {
                return outer + name.substring(dollar);
            }
        }
        return name;
    }

    public String unmapClass(final String name) {
        final String old = reverse.get(name);
        return old == null ? name : old;
    }

    public String mapDesc(final String desc) {
        return remapper.mapDesc(desc);
    }

    public String mapMethodDesc(final String desc) {
        return remapper.mapMethodDesc(desc);
    }

    public Remapper remapper() {
        return remapper;
    }

    public MethodRule method(final String owner, final String name, final String desc) {
        return methods.get(owner + " " + name + " " + desc);
    }

    public String lambdaAdapter(final String iface, final String name, final String samDesc) {
        return lambdas.isEmpty() ? null : lambdas.get(iface + " " + name + samDesc);
    }

    public Map<String, String> lambdaAdapters(final String iface) {
        return lambdasByInterface.getOrDefault(iface, Map.of());
    }

    public MethodRule superConstructor(final String owner, final String desc) {
        return supers.get(owner + " " + desc);
    }

    public MethodRule superCall(final String owner, final String name, final String desc) {
        return supercalls.get(owner + " " + name + " " + desc);
    }

    public MethodRule wildMethod(final String name, final String desc) {
        return wildMethods.get(name + " " + desc);
    }

    public FieldRule field(final String owner, final String name, final String desc) {
        return fields.get(owner + " " + name + " " + desc);
    }

    public FieldRule fieldWrite(final String owner, final String name, final String desc) {
        return fieldWrites.isEmpty() ? null : fieldWrites.get(owner + " " + name + " " + desc);
    }

    public FieldRule wildField(final String name, final String desc) {
        return wildFields.get(name + " " + desc);
    }

    public String retarget(final String owner, final String name, final String desc) {
        return retargets.get(owner + " " + name + " " + desc);
    }

    public List<RetargetRule> retargets(final String owner, final String name) {
        return retargetsByName.getOrDefault(owner + " " + name, List.of());
    }

    public AnchorRule anchor(final String owner, final String name, final String oldDesc) {
        return anchors.get(owner + " " + name + " " + oldDesc);
    }

    public boolean hasConstructorHook(final String owner) {
        return constructorHooks.contains(owner);
    }

    public Map<String, List<MethodRule>> overridable() {
        return overridable;
    }

    public Map<String, List<BridgeRule>> bridgeRules() {
        return bridges;
    }

    public Map<String, List<DefaultRule>> defaultRules() {
        return defaults;
    }

    public boolean hasOwnerRules(final String owner) {
        return overridable.containsKey(owner);
    }

    public Map<String, String> classes() {
        return classes;
    }

    public List<String> problems() {
        return problems;
    }

    public int size() {
        return classes.size() + methods.size() + supers.size() + supercalls.size() + wildMethods.size() + fields.size() + wildFields.size()
                + lambdas.size() + retargets.size() + anchors.size() + bridges.values().stream().mapToInt(List::size).sum()
                + defaults.values().stream().mapToInt(List::size).sum();
    }

    public String hash() {
        if (hash == null) {
            try {
                hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(text.toString().getBytes(StandardCharsets.UTF_8)));
            } catch (final java.security.NoSuchAlgorithmException e) {
                hash = Integer.toHexString(text.toString().hashCode());
            }
        }
        return hash;
    }

    public List<String> validate(final ClassModel model) {
        final List<String> out = new ArrayList<>(problems);
        for (final MethodRule rule : all()) {
            switch (rule.kind()) {
                case STATIC, LISTENER, SUPERCALL -> {
                    if (!model.method(rule.newOwner(), rule.newName(), rule.newDesc()).found()) {
                        out.add(rule.kind() + " " + rule.owner() + "." + rule.name() + ": hook " + rule.newOwner() + "." + rule.newName()
                                + rule.newDesc() + " doesn't exist");
                    }
                }
                case RENAME, CALL, ADAPT -> {
                    if (!"*".equals(rule.owner()) && !model.method(rule.owner(), rule.newName(), rule.newDesc()).found()) {
                        out.add(rule.kind() + " " + rule.owner() + "." + rule.name() + ": target " + rule.newName() + rule.newDesc()
                                + " doesn't exist");
                    }
                }
                case SUPER -> {
                    if (!model.method(rule.owner(), "<init>", rule.newDesc()).found()) {
                        out.add("SUPER " + rule.owner() + rule.desc() + ": target " + rule.newDesc() + " doesn't exist");
                    }
                }
            }
        }
        for (final Map.Entry<String, List<BridgeRule>> entry : bridges.entrySet()) {
            for (final BridgeRule rule : entry.getValue()) {
                if (!model.method(rule.owner(), rule.newName(), rule.newDesc()).found()) {
                    out.add("BRIDGE " + rule.owner() + "." + rule.newName() + ": target " + rule.newName() + rule.newDesc()
                            + " doesn't exist");
                }
                if (!model.method(rule.hookOwner(), rule.hookName(), rule.hookDesc()).found()) {
                    out.add("BRIDGE " + rule.owner() + "." + rule.newName() + ": hook " + rule.hookOwner() + "." + rule.hookName()
                            + rule.hookDesc() + " doesn't exist");
                }
            }
        }
        for (final Map.Entry<String, List<DefaultRule>> entry : defaults.entrySet()) {
            for (final DefaultRule rule : entry.getValue()) {
                if (!model.method(rule.owner(), rule.name(), rule.desc()).found()) {
                    out.add("DEFAULT " + rule.owner() + "." + rule.name() + ": target " + rule.name() + rule.desc() + " doesn't exist");
                }
                if (!model.method(rule.hookOwner(), rule.hookName(), rule.hookDesc()).found()) {
                    out.add("DEFAULT " + rule.owner() + "." + rule.name() + ": hook " + rule.hookOwner() + "." + rule.hookName()
                            + rule.hookDesc() + " doesn't exist");
                }
            }
        }
        for (final FieldRule rule : allFields()) {
            if (rule.kind() == FieldKind.RENAME) {
                if (!model.field(rule.hookOwner(), rule.hookName(), rule.desc()).found()) {
                    out.add("FRENAME " + rule.owner() + "." + rule.name() + ": " + rule.hookOwner() + "." + rule.hookName() + " doesn't exist");
                }
            } else if (!model.method(rule.hookOwner(), rule.hookName(), rule.hookDesc()).found()) {
                out.add(rule.kind() + " " + rule.owner() + "." + rule.name() + ": hook " + rule.hookOwner() + "." + rule.hookName() + rule.hookDesc()
                        + " doesn't exist");
            }
        }
        for (final Map.Entry<String, List<RetargetRule>> entry : retargetsByName.entrySet()) {
            for (final RetargetRule rule : entry.getValue()) {
                if (model.info(rule.owner()) == null) {
                    out.add("RETARGET " + rule.owner() + "." + rule.name() + ": owner " + rule.owner() + " doesn't exist");
                } else if (rule.method() ? !model.method(rule.owner(), rule.newName(), rule.desc()).found()
                        : !model.field(rule.owner(), rule.newName(), rule.desc()).found()) {
                    out.add("RETARGET " + rule.owner() + "." + rule.name() + ": target " + rule.newName() + rule.desc() + " doesn't exist");
                }
            }
        }
        for (final AnchorRule rule : anchors.values()) {
            if (!model.method(rule.owner(), rule.newName(), rule.newDesc()).found()) {
                out.add("ANCHOR " + rule.owner() + "." + rule.name() + rule.oldDesc() + ": target " + rule.newName()
                        + rule.newDesc() + " doesn't exist");
            }
        }
        for (final Conv conv : convs.values()) {
            final StringBuilder desc = new StringBuilder("(");
            conv.oldTypes().forEach(t -> desc.append(t.getDescriptor()));
            desc.append(')').append(conv.newType().getDescriptor());
            if (!model.method(conv.toNewOwner(), conv.toNewName(), desc.toString()).found()) {
                out.add("CONV " + conv.name() + ": " + conv.toNewOwner() + "." + conv.toNewName() + desc + " doesn't exist");
            }
            for (int i = 0; i < conv.toOld().size(); i++) {
                final String[] back = conv.toOld().get(i);
                final String backDesc = "(" + conv.newType().getDescriptor() + ")" + conv.oldTypes().get(i).getDescriptor();
                if (!model.method(back[0], back[1], backDesc).found()) {
                    out.add("CONV " + conv.name() + ": " + back[0] + "." + back[1] + backDesc + " doesn't exist");
                }
            }
        }
        for (final Map.Entry<String, String> entry : classes.entrySet()) {
            if (!model.isGame(entry.getValue())) {
                out.add("CLASS " + entry.getKey() + " -> " + entry.getValue() + ": target doesn't exist");
            }
        }
        return out;
    }

    private List<MethodRule> all() {
        final List<MethodRule> out = new ArrayList<>(methods.values());
        out.addAll(wildMethods.values());
        out.addAll(supers.values());
        out.addAll(supercalls.values());
        return out;
    }

    private List<FieldRule> allFields() {
        final List<FieldRule> out = new ArrayList<>(fields.values());
        out.addAll(wildFields.values());
        out.addAll(fieldWrites.values());
        return out;
    }
}
