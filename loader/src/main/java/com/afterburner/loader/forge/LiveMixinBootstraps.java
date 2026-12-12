package com.afterburner.loader.forge;

import com.google.common.collect.MapMaker;
import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

public final class LiveMixinBootstraps {
    static final int GET_FIELD = 1;
    static final int PUT_FIELD = 2;
    static final int GET_STATIC = 3;
    static final int PUT_STATIC = 4;
    static final int INVOKE_VIRTUAL = 5;
    static final int INVOKE_STATIC = 6;
    static final int INVOKE_SPECIAL = 7;
    static final int INVOKE_INTERFACE = 8;
    static final int NEW = 9;

    static final String METHOD_MARKER = "afterburner:method:";
    static final String TYPE_MARKER = "afterburner:type:";
    static final String CLASS_MARKER = "afterburner:class:";
    static final String HANDLE_MARKER = "afterburner:handle:";

    private static final MethodHandles.Lookup TRUSTED = trustedLookup();
    private static final Map<String, Companion> COMPANIONS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, List<Companion>> BY_TARGET = new ConcurrentHashMap<>();
    private static final Map<String, Store> STORES = new ConcurrentHashMap<>();
    private static volatile int generation;

    private static final MethodHandle SELECT;
    private static final MethodHandle SELECT_VIRTUAL;
    private static final MethodHandle IS_INSTANCE;
    private static final MethodHandle CAST;

    static {
        try {
            final MethodHandles.Lookup lookup = MethodHandles.lookup();
            SELECT = lookup.findVirtual(InterfaceCall.class, "select", MethodType.methodType(MethodHandle.class, Object.class));
            SELECT_VIRTUAL = lookup.findVirtual(VirtualCall.class, "select", MethodType.methodType(MethodHandle.class, Object.class));
            IS_INSTANCE = lookup.findVirtual(InterfaceCheck.class, "test", MethodType.methodType(boolean.class, Object.class));
            CAST = lookup.findVirtual(InterfaceCheck.class, "cast", MethodType.methodType(Object.class, Object.class));
        } catch (final ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private LiveMixinBootstraps() {}

    static final class Companion {
        final String key;
        final Class<?> target;
        final MethodHandles.Lookup lookup;
        final List<String> interfaces;
        final Map<String, String[]> methods;
        private volatile @Nullable List<Class<?>> resolvedInterfaces;

        Companion(final String key, final Class<?> target, final MethodHandles.Lookup lookup, final List<String> interfaces,
                final Map<String, String[]> methods) {
            this.key = key;
            this.target = target;
            this.lookup = lookup;
            this.interfaces = List.copyOf(interfaces);
            this.methods = Map.copyOf(methods);
        }

        List<Class<?>> interfaces() {
            List<Class<?>> resolved = resolvedInterfaces;
            if (resolved == null) {
                resolved = new ArrayList<>();
                for (final String name : interfaces) {
                    try {
                        resolved.add(Class.forName(name.replace('/', '.'), false, target.getClassLoader()));
                    } catch (final ClassNotFoundException | LinkageError e) {
                        LiveForgeMods.LOGGER.warn("Interface {} that a mixin added to {} can't be loaded", name, target.getName(), e);
                    }
                }
                resolvedInterfaces = resolved = List.copyOf(resolved);
            }
            return resolved;
        }

        @Nullable MethodHandle method(final String name, final String desc) throws ReflectiveOperationException {
            final String[] moved = methods.get(name + desc);
            if (moved == null) {
                return null;
            }
            return lookup.findStatic(lookup.lookupClass(), moved[0],
                    MethodType.fromMethodDescriptorString(moved[1], target.getClassLoader()));
        }
    }

    static final class Store {
        private final ConcurrentMap<Object, Object> holders = new MapMaker().weakKeys().makeMap();
        volatile @Nullable MethodHandle factory;
        volatile @Nullable MethodHandle initializer;

        Object holder(final Object owner) throws Throwable {
            final Object known = holders.get(owner);
            if (known != null) {
                return known;
            }
            final MethodHandle create = factory;
            if (create == null) {
                throw new IllegalStateException("Mixin fields used before their class was set up");
            }
            final Object fresh = (Object) create.invokeExact();
            final Object raced = holders.putIfAbsent(owner, fresh);
            if (raced != null) {
                return raced;
            }
            final MethodHandle init = initializer;
            if (init != null) {
                init.invokeExact(owner);
            }
            return fresh;
        }
    }

    static Store newStore(final String key) {
        final Store store = new Store();
        STORES.put(key, store);
        return store;
    }

    static void register(final Companion companion) {
        COMPANIONS.put(companion.key, companion);
        BY_TARGET.computeIfAbsent(companion.target, ignored -> new CopyOnWriteArrayList<>()).add(0, companion);
        generation++;
    }

    static boolean hasCompanions() {
        return !COMPANIONS.isEmpty();
    }

    static MethodHandles.Lookup trusted() {
        return TRUSTED;
    }

    public static Object holder(final Object store, final Object owner) throws Throwable {
        return ((Store) store).holder(owner);
    }

    public static Object store(final String key) {
        final Store store = STORES.get(key);
        if (store == null) {
            throw new IllegalStateException("No mixin field store " + key);
        }
        return store;
    }

    private static final Map<Field, MovedField> MOVED_FIELDS = new ConcurrentHashMap<>();

    private record MovedField(boolean isStatic, MethodHandle getter, @Nullable MethodHandle setter, MethodHandle anyGetter,
            @Nullable MethodHandle anySetter) {}

    public static Field getDeclaredField(final Class<?> owner, final String name) throws NoSuchFieldException {
        try {
            return owner.getDeclaredField(name);
        } catch (final NoSuchFieldException e) {
            final Field moved = movedField(owner, name);
            if (moved == null) {
                throw e;
            }
            return moved;
        }
    }

    public static Field getField(final Class<?> owner, final String name) throws NoSuchFieldException {
        try {
            return owner.getField(name);
        } catch (final NoSuchFieldException e) {
            for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
                final Field moved = movedField(type, name);
                if (moved != null && Modifier.isPublic(moved.getModifiers())) {
                    return moved;
                }
            }
            throw e;
        }
    }

    public static MethodHandle unreflectGetter(final MethodHandles.Lookup lookup, final Field field) throws IllegalAccessException {
        final MovedField moved = moved(field);
        return moved != null ? moved.getter() : lookup.unreflectGetter(field);
    }

    public static MethodHandle unreflectSetter(final MethodHandles.Lookup lookup, final Field field) throws IllegalAccessException {
        final MovedField moved = moved(field);
        if (moved == null) {
            return lookup.unreflectSetter(field);
        }
        if (moved.setter() == null) {
            throw new IllegalAccessException("final field has no setter: " + field);
        }
        return moved.setter();
    }

    public static MethodHandle findGetter(final MethodHandles.Lookup lookup, final Class<?> owner, final String name, final Class<?> type)
            throws NoSuchFieldException, IllegalAccessException {
        try {
            return lookup.findGetter(owner, name, type);
        } catch (final NoSuchFieldException e) {
            return movedHandle(owner, name, type, false, true, e);
        }
    }

    public static MethodHandle findSetter(final MethodHandles.Lookup lookup, final Class<?> owner, final String name, final Class<?> type)
            throws NoSuchFieldException, IllegalAccessException {
        try {
            return lookup.findSetter(owner, name, type);
        } catch (final NoSuchFieldException e) {
            return movedHandle(owner, name, type, false, false, e);
        }
    }

    public static MethodHandle findStaticGetter(final MethodHandles.Lookup lookup, final Class<?> owner, final String name, final Class<?> type)
            throws NoSuchFieldException, IllegalAccessException {
        try {
            return lookup.findStaticGetter(owner, name, type);
        } catch (final NoSuchFieldException e) {
            return movedHandle(owner, name, type, true, true, e);
        }
    }

    public static MethodHandle findStaticSetter(final MethodHandles.Lookup lookup, final Class<?> owner, final String name, final Class<?> type)
            throws NoSuchFieldException, IllegalAccessException {
        try {
            return lookup.findStaticSetter(owner, name, type);
        } catch (final NoSuchFieldException e) {
            return movedHandle(owner, name, type, true, false, e);
        }
    }

    public static CallSite fieldAccess(final MethodHandles.Lookup caller, final String name, final MethodType type)
            throws ReflectiveOperationException {
        final Class<?> owner = type.parameterType(0);
        final MethodHandle original = caller.findVirtual(owner, name, type.dropParameterTypes(0, 1)).asType(type);
        final MethodHandles.Lookup self = MethodHandles.lookup();
        final MethodHandle moved;
        if (name.equals("setAccessible")) {
            moved = MethodHandles.empty(type);
        } else if (name.equals("trySetAccessible")) {
            moved = MethodHandles.dropArguments(MethodHandles.constant(boolean.class, true), 0, type.parameterList());
        } else if (name.startsWith("get") && type.parameterCount() == 2) {
            moved = self.findStatic(LiveMixinBootstraps.class, "movedGet", MethodType.methodType(Object.class, Field.class, Object.class)).asType(type);
        } else if (name.startsWith("set") && type.parameterCount() == 3) {
            moved = self.findStatic(LiveMixinBootstraps.class, "movedSet", MethodType.methodType(void.class, Field.class, Object.class, Object.class))
                    .asType(type);
        } else {
            return new ConstantCallSite(original);
        }
        final MethodHandle test = self.findStatic(LiveMixinBootstraps.class, "isMovedField", MethodType.methodType(boolean.class, Object.class))
                .asType(MethodType.methodType(boolean.class, owner));
        return new ConstantCallSite(MethodHandles.guardWithTest(test, moved, original));
    }

    private static boolean isMovedField(final Object field) {
        return !MOVED_FIELDS.isEmpty() && field instanceof Field f && MOVED_FIELDS.containsKey(f);
    }

    private static Object movedGet(final Field field, final Object owner) throws Throwable {
        return (Object) MOVED_FIELDS.get(field).anyGetter().invokeExact(owner);
    }

    private static void movedSet(final Field field, final Object owner, final Object value) throws Throwable {
        final MethodHandle setter = MOVED_FIELDS.get(field).anySetter();
        if (setter == null) {
            throw new IllegalAccessException("Can not set final field " + field);
        }
        setter.invokeExact(owner, value);
    }

    private static @Nullable MovedField moved(final Field field) {
        return MOVED_FIELDS.isEmpty() ? null : MOVED_FIELDS.get(field);
    }

    private static MethodHandle movedHandle(final Class<?> owner, final String name, final Class<?> type, final boolean isStatic,
            final boolean getter, final NoSuchFieldException missing) throws NoSuchFieldException, IllegalAccessException {
        final Field field = movedField(owner, name);
        final MovedField moved = field == null ? null : MOVED_FIELDS.get(field);
        if (moved == null || moved.isStatic() != isStatic || field.getType() != type) {
            throw missing;
        }
        if (getter) {
            return moved.getter();
        }
        if (moved.setter() == null) {
            throw new IllegalAccessException("final field has no setter: " + field);
        }
        return moved.setter();
    }

    private static @Nullable Field movedField(final Class<?> target, final String name) {
        final List<Companion> companions = BY_TARGET.get(target);
        if (companions == null || name.startsWith("afterburner$")) {
            return null;
        }
        for (final Companion companion : companions) {
            final Class<?> holder = companion.lookup.lookupClass();
            final Field field;
            try {
                field = holder.getDeclaredField(name);
            } catch (final NoSuchFieldException | LinkageError e) {
                continue;
            }
            if (MOVED_FIELDS.containsKey(field)) {
                return field;
            }
            final boolean isStatic = Modifier.isStatic(field.getModifiers());
            final Class<?> type = field.getType();
            try {
                final MethodHandle getter = isStatic
                        ? companion.lookup.findStatic(holder, "sget$" + name, MethodType.methodType(type))
                        : companion.lookup.findStatic(holder, "get$" + name, MethodType.methodType(type, companion.target));
                MethodHandle setter;
                try {
                    setter = isStatic
                            ? companion.lookup.findStatic(holder, "sset$" + name, MethodType.methodType(void.class, type))
                            : companion.lookup.findStatic(holder, "set$" + name, MethodType.methodType(void.class, companion.target, type));
                } catch (final NoSuchMethodException e) {
                    setter = null;
                }
                final MethodHandle anyGetter = isStatic
                        ? MethodHandles.dropArguments(getter.asType(MethodType.methodType(Object.class)), 0, Object.class)
                        : getter.asType(MethodType.methodType(Object.class, Object.class));
                final MethodHandle anySetter = setter == null ? null : isStatic
                        ? MethodHandles.dropArguments(setter.asType(MethodType.methodType(void.class, Object.class)), 0, Object.class)
                        : setter.asType(MethodType.methodType(void.class, Object.class, Object.class));
                MOVED_FIELDS.putIfAbsent(field, new MovedField(isStatic, getter, setter, anyGetter, anySetter));
                return field;
            } catch (final ReflectiveOperationException e) {
                LiveForgeMods.LOGGER.warn("Field {} that a mixin added to {} can't be reached by reflection", name, target.getName(), e);
            }
        }
        return null;
    }

    public static CallSite companion(final MethodHandles.Lookup caller, final String name, final MethodType type, final String key)
            throws ReflectiveOperationException {
        final Companion companion = companionOrThrow(key);
        return new ConstantCallSite(companion.lookup.findStatic(companion.lookup.lookupClass(), name, type).asType(type));
    }

    public static CallSite lambda(final MethodHandles.Lookup caller, final String name, final MethodType type, final Object... args)
            throws Throwable {
        final Companion companion = companionOrThrow((String) args[0]);
        final MethodHandle bootstrap = (MethodHandle) args[1];
        final List<Object> call = new ArrayList<>(args.length + 1);
        call.add(companion.lookup);
        call.add(name);
        call.add(type);
        for (int i = 2; i < args.length; i++) {
            Object arg = args[i];
            if (arg instanceof String text && text.startsWith(METHOD_MARKER)) {
                final String[] parts = text.substring(METHOD_MARKER.length()).split(":", 2);
                arg = companion.lookup.findStatic(companion.lookup.lookupClass(), parts[0],
                        MethodType.fromMethodDescriptorString(parts[1], companion.target.getClassLoader()));
            }
            call.add(arg);
        }
        return (CallSite) bootstrap.invokeWithArguments(call);
    }

    public static CallSite invokeInterface(final MethodHandles.Lookup caller, final String name, final MethodType type, final String iface)
            throws ClassNotFoundException {
        return new ConstantCallSite(interfaceCall(load(caller, iface), name, type));
    }

    static MethodHandle interfaceCall(final Class<?> iface, final String name, final MethodType type) {
        final InterfaceCall call = new InterfaceCall(iface, name, type);
        MethodHandle select = SELECT.bindTo(call);
        select = MethodHandles.dropArguments(select, 1, type.parameterList().subList(1, type.parameterCount()));
        return MethodHandles.foldArguments(MethodHandles.exactInvoker(type), select);
    }

    public static CallSite addedLambda(final MethodHandles.Lookup caller, final String name, final MethodType type, final Object... args)
            throws Throwable {
        final Set<String> added = Set.of(((String) args[0]).split(";"));
        final MethodHandle bootstrap = (MethodHandle) args[1];
        final Object[] constants = Arrays.copyOfRange(args, 2, args.length);
        final boolean alt = TRUSTED.revealDirect(bootstrap).getName().equals("altMetafactory");
        return HiddenLambdas.callSite(caller, name, type, type, constants, alt,
                c -> c.isInterface() && added.contains(c.getName().replace('.', '/')));
    }

    public static CallSite virtual(final MethodHandles.Lookup caller, final String name, final MethodType type, final String key,
            final String method, final String desc) throws ReflectiveOperationException {
        final Companion companion = companionOrThrow(key);
        final MethodHandle fallback = companion.lookup.findStatic(companion.lookup.lookupClass(), name, type).asType(type);
        final VirtualCall call = new VirtualCall(companion.target, method, desc, fallback, type);
        MethodHandle select = SELECT_VIRTUAL.bindTo(call);
        select = MethodHandles.dropArguments(select, 1, type.parameterList().subList(1, type.parameterCount()));
        select = select.asType(select.type().changeParameterType(0, type.parameterType(0)));
        return new ConstantCallSite(MethodHandles.foldArguments(MethodHandles.exactInvoker(type), select));
    }

    public static CallSite instanceOf(final MethodHandles.Lookup caller, final String name, final MethodType type, final String iface)
            throws ClassNotFoundException {
        return new ConstantCallSite(IS_INSTANCE.bindTo(new InterfaceCheck(load(caller, iface))).asType(type));
    }

    public static CallSite checkCast(final MethodHandles.Lookup caller, final String name, final MethodType type, final String iface)
            throws ClassNotFoundException {
        return new ConstantCallSite(CAST.bindTo(new InterfaceCheck(load(caller, iface))).asType(type));
    }

    public static CallSite access(final MethodHandles.Lookup caller, final String name, final MethodType type, final int kind,
            final String owner, final String special) throws ReflectiveOperationException {
        final Class<?> ownerClass = load(caller, owner);
        final MethodHandle handle = switch (kind) {
            case GET_FIELD -> TRUSTED.unreflectGetter(field(ownerClass, name, type.returnType()));
            case GET_STATIC -> TRUSTED.unreflectGetter(field(ownerClass, name, type.returnType()));
            case PUT_FIELD -> setter(field(ownerClass, name, type.parameterType(1)));
            case PUT_STATIC -> setter(field(ownerClass, name, type.parameterType(0)));
            case INVOKE_VIRTUAL, INVOKE_INTERFACE -> TRUSTED.findVirtual(ownerClass, name, type.dropParameterTypes(0, 1));
            case INVOKE_STATIC -> TRUSTED.findStatic(ownerClass, name, type);
            case INVOKE_SPECIAL -> TRUSTED.findSpecial(ownerClass, name, type.dropParameterTypes(0, 1), load(caller, special));
            case NEW -> TRUSTED.findConstructor(ownerClass, type.changeReturnType(void.class));
            default -> throw new IllegalArgumentException("Unknown access kind " + kind);
        };
        return new ConstantCallSite(handle.asType(type));
    }

    public static CallSite hidden(final MethodHandles.Lookup caller, final String name, final MethodType type, final Object... args)
            throws Throwable {
        final MethodType real = MethodType.fromMethodDescriptorString((String) args[0], caller.lookupClass().getClassLoader());
        final MethodHandle bootstrap = (MethodHandle) args[1];
        final Object[] constants = new Object[args.length - 2];
        for (int i = 2; i < args.length; i++) {
            constants[i - 2] = resolveHidden(caller, args[i]);
        }
        java.lang.invoke.MethodHandleInfo info = null;
        try {
            info = TRUSTED.revealDirect(bootstrap);
        } catch (final RuntimeException e) {
        }
        if (info != null && info.getDeclaringClass() == java.lang.invoke.LambdaMetafactory.class) {
            return HiddenLambdas.callSite(caller, name, type, real, constants, info.getName().equals("altMetafactory"), null);
        }
        final List<Object> call = new ArrayList<>(constants.length + 3);
        call.add(caller);
        call.add(name);
        call.add(real);
        call.addAll(java.util.Arrays.asList(constants));
        final CallSite site = (CallSite) bootstrap.invokeWithArguments(call);
        return new ConstantCallSite((site instanceof ConstantCallSite ? site.getTarget() : site.dynamicInvoker()).asType(type));
    }

    public static CallSite classOf(final MethodHandles.Lookup caller, final String name, final MethodType type, final String internalName)
            throws ClassNotFoundException {
        return new ConstantCallSite(MethodHandles.constant(Class.class, load(caller, internalName)).asType(type));
    }

    private static Object resolveHidden(final MethodHandles.Lookup caller, final Object arg) throws ReflectiveOperationException {
        if (!(arg instanceof String text)) {
            return arg;
        }
        final ClassLoader loader = caller.lookupClass().getClassLoader();
        if (text.startsWith(TYPE_MARKER)) {
            return MethodType.fromMethodDescriptorString(text.substring(TYPE_MARKER.length()), loader);
        }
        if (text.startsWith(CLASS_MARKER)) {
            return load(caller, text.substring(CLASS_MARKER.length()));
        }
        if (!text.startsWith(HANDLE_MARKER)) {
            return arg;
        }
        final String[] parts = text.substring(HANDLE_MARKER.length()).split(":", 4);
        final int tag = Integer.parseInt(parts[0]);
        final Class<?> owner = load(caller, parts[1]);
        final String member = parts[2];
        final String desc = parts[3];
        return switch (tag) {
            case 1 -> TRUSTED.findGetter(owner, member, fieldType(desc, loader));
            case 2 -> TRUSTED.findStaticGetter(owner, member, fieldType(desc, loader));
            case 3 -> TRUSTED.findSetter(owner, member, fieldType(desc, loader));
            case 4 -> TRUSTED.findStaticSetter(owner, member, fieldType(desc, loader));
            case 5, 9 -> TRUSTED.findVirtual(owner, member, MethodType.fromMethodDescriptorString(desc, loader));
            case 6 -> TRUSTED.findStatic(owner, member, MethodType.fromMethodDescriptorString(desc, loader));
            case 7 -> TRUSTED.findSpecial(owner, member, MethodType.fromMethodDescriptorString(desc, loader), owner);
            case 8 -> TRUSTED.findConstructor(owner, MethodType.fromMethodDescriptorString(desc, loader));
            default -> throw new IllegalArgumentException("Unknown method handle kind " + tag);
        };
    }

    private static Class<?> fieldType(final String desc, final ClassLoader loader) {
        return MethodType.fromMethodDescriptorString("()" + desc, loader).returnType();
    }

    private static Companion companionOrThrow(final String key) {
        final Companion companion = COMPANIONS.get(key);
        if (companion == null) {
            throw new IllegalStateException("No mixin companion " + key);
        }
        return companion;
    }

    private static Class<?> load(final MethodHandles.Lookup caller, final String internalName) throws ClassNotFoundException {
        final String name = internalName.replace('/', '.');
        return Class.forName(name, false, caller.lookupClass().getClassLoader());
    }

    private static Field field(final Class<?> owner, final String name, final Class<?> type) throws NoSuchFieldException {
        for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
            final Field found = declaredField(c, name, type);
            if (found != null) {
                return found;
            }
            for (final Class<?> iface : c.getInterfaces()) {
                final Field inInterface = declaredField(iface, name, type);
                if (inInterface != null) {
                    return inInterface;
                }
            }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name);
    }

    private static @Nullable Field declaredField(final Class<?> owner, final String name, final Class<?> type) {
        for (final Field field : owner.getDeclaredFields()) {
            if (field.getName().equals(name) && field.getType() == type) {
                Access.open(field);
                return field;
            }
        }
        return null;
    }

    private static MethodHandle setter(final Field field) throws IllegalAccessException {
        if (Modifier.isFinal(field.getModifiers()) && Modifier.isStatic(field.getModifiers())) {
            return Access.staticFinalSetter(field);
        }
        return TRUSTED.unreflectSetter(field);
    }

    private static MethodHandles.Lookup trustedLookup() {
        try {
            final Field field = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            Access.open(field);
            return (MethodHandles.Lookup) field.get(null);
        } catch (final ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static List<Companion> companionsOf(final Class<?> type) {
        final List<Companion> found = new ArrayList<>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            final List<Companion> own = BY_TARGET.get(c);
            if (own != null) {
                found.addAll(own);
            }
        }
        return found;
    }

    private static boolean addsInterface(final Class<?> type, final Class<?> iface) {
        if (BY_TARGET.isEmpty()) {
            return false;
        }
        for (final Companion companion : companionsOf(type)) {
            for (final Class<?> added : companion.interfaces()) {
                if (iface.isAssignableFrom(added)) {
                    return true;
                }
            }
        }
        return false;
    }

    static final class InterfaceCheck {
        private final Class<?> iface;
        private volatile int seen = -1;
        private volatile ClassValue<Boolean> cache;

        InterfaceCheck(final Class<?> iface) {
            this.iface = iface;
        }

        private ClassValue<Boolean> cache() {
            ClassValue<Boolean> current = cache;
            final int now = generation;
            if (current == null || seen != now) {
                current = new ClassValue<>() {
                    @Override
                    protected Boolean computeValue(final Class<?> type) {
                        return iface.isAssignableFrom(type) || addsInterface(type, iface);
                    }
                };
                cache = current;
                seen = now;
            }
            return current;
        }

        boolean test(final Object value) {
            return value != null && (iface.isInstance(value) || cache().get(value.getClass()));
        }

        Object cast(final Object value) {
            if (value == null || iface.isInstance(value) || cache().get(value.getClass())) {
                return value;
            }
            throw new ClassCastException("class " + value.getClass().getName() + " cannot be cast to " + iface.getName());
        }
    }

    static final class VirtualCall {
        private final Class<?> target;
        private final String name;
        private final String desc;
        private final MethodHandle fallback;
        private final MethodType type;
        private volatile int seen = -1;
        private volatile ClassValue<MethodHandle> cache;

        VirtualCall(final Class<?> target, final String name, final String desc, final MethodHandle fallback, final MethodType type) {
            this.target = target;
            this.name = name;
            this.desc = desc;
            this.fallback = fallback;
            this.type = type;
        }

        MethodHandle select(final Object receiver) {
            if (receiver == null) {
                final NullPointerException error = new NullPointerException("Cannot invoke \"" + target.getName() + "." + name
                        + "()\" because value is null");
                return MethodHandles.dropArguments(MethodHandles.insertArguments(
                        MethodHandles.throwException(type.returnType(), NullPointerException.class), 0, error), 0, type.parameterList());
            }
            ClassValue<MethodHandle> current = cache;
            final int now = generation;
            if (current == null || seen != now) {
                current = new ClassValue<>() {
                    @Override
                    protected MethodHandle computeValue(final Class<?> type) {
                        return resolve(type);
                    }
                };
                cache = current;
                seen = now;
            }
            return current.get(receiver.getClass());
        }

        private MethodHandle resolve(final Class<?> receiver) {
            final MethodType methodType = fallback.type().dropParameterTypes(0, 1);
            try {
                for (Class<?> c = receiver; c != null && c != target; c = c.getSuperclass()) {
                    final List<Companion> own = BY_TARGET.get(c);
                    if (own != null) {
                        for (final Companion companion : own) {
                            final MethodHandle moved = companion.method(name, desc);
                            if (moved != null) {
                                return moved.asType(type);
                            }
                        }
                    }
                    if (declares(c, methodType)) {
                        return TRUSTED.findVirtual(c, name, methodType).asType(type);
                    }
                }
            } catch (final ReflectiveOperationException | LinkageError e) {
                LiveForgeMods.LOGGER.warn("Could not look up {}.{} for {}; using {}'s", receiver.getName(), name, receiver.getName(),
                        target.getName(), e);
            }
            return fallback;
        }

        private boolean declares(final Class<?> type, final MethodType methodType) {
            for (final java.lang.reflect.Method method : type.getDeclaredMethods()) {
                if (method.getName().equals(name) && !java.lang.reflect.Modifier.isStatic(method.getModifiers())
                        && method.getReturnType() == methodType.returnType()
                        && java.util.Arrays.equals(method.getParameterTypes(), methodType.parameterArray())) {
                    return true;
                }
            }
            return false;
        }
    }

    static final class InterfaceCall {
        private final Class<?> iface;
        private final String name;
        private final MethodType type;
        private final String desc;
        private volatile int seen = -1;
        private volatile ClassValue<MethodHandle> cache;

        InterfaceCall(final Class<?> iface, final String name, final MethodType type) {
            this.iface = iface;
            this.name = name;
            this.type = type;
            this.desc = type.dropParameterTypes(0, 1).toMethodDescriptorString();
        }

        MethodHandle select(final Object receiver) {
            if (receiver == null) {
                throw new NullPointerException("Cannot invoke \"" + iface.getName() + "." + name + "()\" because value is null");
            }
            ClassValue<MethodHandle> current = cache;
            final int now = generation;
            if (current == null || seen != now) {
                current = new ClassValue<>() {
                    @Override
                    protected MethodHandle computeValue(final Class<?> type) {
                        return resolve(type);
                    }
                };
                cache = current;
                seen = now;
            }
            return current.get(receiver.getClass());
        }

        private MethodHandle resolve(final Class<?> receiver) {
            try {
                if (iface.isAssignableFrom(receiver)) {
                    return TRUSTED.findVirtual(iface, name, type.dropParameterTypes(0, 1)).asType(type);
                }
                for (final Companion companion : companionsOf(receiver)) {
                    final MethodHandle moved = companion.method(name, desc);
                    if (moved != null) {
                        return moved.asType(type);
                    }
                }
                if (addsInterface(receiver, iface)) {
                    return TRUSTED.findVirtual(receiver, name, type.dropParameterTypes(0, 1)).asType(type);
                }
            } catch (final ReflectiveOperationException e) {
                return thrower(new IncompatibleClassChangeError(receiver.getName() + " can't run " + iface.getName() + "." + name
                        + ": " + e.getMessage()));
            }
            return thrower(new IncompatibleClassChangeError("Class " + receiver.getName() + " does not implement the requested interface "
                    + iface.getName()));
        }

        private MethodHandle thrower(final Throwable error) {
            final MethodHandle raise = MethodHandles.insertArguments(
                    MethodHandles.throwException(type.returnType(), error.getClass()), 0, error);
            return MethodHandles.dropArguments(raise, 0, type.parameterList());
        }
    }
}
