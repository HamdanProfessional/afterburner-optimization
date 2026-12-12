package com.afterburner.loader.legacy.runtime;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.eventbus.api.bus.CancellableEventBus;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.api.listener.ObjBooleanBiConsumer;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.javafmlmod.FMLModContainer;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;

public final class LegacyEvents {
    interface Wrapped {
    }

    public static boolean isLegacyListener(final Object listener) {
        return listener instanceof LegacyListenerGuard || listener instanceof Wrapped;
    }
    static final Logger LOGGER = LoggerFactory.getLogger("Afterburner/Legacy");
    private static final String GAME_EVENT = "net.minecraftforge.eventbus.internal.Event";
    private static final String CANCELLABLE = "net.minecraftforge.eventbus.api.event.characteristic.Cancellable";
    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();
    private static final MethodType LISTENER_TYPE = MethodType.methodType(void.class, Object.class);
    private static final MethodHandle POST;

    static {
        try {
            Method post = null;
            for (final Method method : EventBus.class.getMethods()) {
                if (method.getName().equals("post") && method.getParameterCount() == 1) {
                    post = method;
                }
            }
            POST = LOOKUP.unreflect(post).asType(MethodType.methodType(boolean.class, EventBus.class, Object.class));
        } catch (final IllegalAccessException | NullPointerException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static boolean postGame(final EventBus<?> bus, final Object event) {
        try {
            return (boolean) POST.invokeExact(bus, event);
        } catch (final Throwable t) {
            throw LegacyEvents.<RuntimeException>sneaky(t);
        }
    }

    private static final Bus FORGE = new Bus(BusGroup.DEFAULT, "forge");
    private static final Map<BusGroup, Bus> MOD_BUSES = Collections.synchronizedMap(new IdentityHashMap<>());
    private static final Set<String> SUBSCRIBED = ConcurrentHashMap.newKeySet();

    private static final ClassValue<Boolean> IS_GAME_EVENT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(final Class<?> type) {
            return implementsNamed(type, GAME_EVENT);
        }
    };
    private static final ClassValue<List<Class<?>>> TARGETS = new ClassValue<>() {
        @Override
        protected List<Class<?>> computeValue(final Class<?> type) {
            final List<Class<?>> out = new ArrayList<>();
            collectTargets(type, out, new HashSet<>());
            return List.copyOf(out);
        }
    };

    private LegacyEvents() {
    }

    public static LegacyEventBus forgeBus() {
        return FORGE;
    }

    public static LegacyEventBus modBus(final FMLJavaModLoadingContext context) {
        return modBus(context.getModBusGroup(), context.getContainer().getModId());
    }

    public static LegacyEventBus modBus(final FMLModContainer container) {
        return modBus(container.getModBusGroup(), container.getModId());
    }

    static Bus modBus(final BusGroup group, final String name) {
        return MOD_BUSES.computeIfAbsent(group, g -> new Bus(g, name));
    }

    public static LegacyEventBus newBus() {
        return new Bus(null, "own");
    }

    public static void registerDeferred(final DeferredRegister<?> register, final LegacyEventBus bus) {
        register.register(groupOf(bus));
    }

    static BusGroup groupOf(final LegacyEventBus bus) {
        final BusGroup group = bus.group();
        if (group != null && group != BusGroup.DEFAULT) {
            return group;
        }
        final BusGroup active = activeModGroup();
        if (active == null) {
            throw new IllegalStateException("no mod bus to register on outside mod construction");
        }
        return active;
    }

    static BusGroup activeModGroup() {
        final ModContainer container = ModLoadingContext.get().getContainer();
        return container instanceof FMLModContainer fml ? fml.getModBusGroup() : null;
    }

    public static <T> void addListener(final LegacyEventBus bus, final Consumer<T> listener) {
        final Class<T> event = typeOf(bus, null, listener);
        if (event != null) {
            bus.addListener(LegacyEventPriority.NORMAL, false, event, listener);
        }
    }

    public static <T> void addListener(final LegacyEventBus bus, final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addListener(LegacyEventPriority.NORMAL, false, event, listener);
        }
    }

    public static <T> void addListener(final LegacyEventBus bus, final LegacyEventPriority priority, final Consumer<T> listener) {
        final Class<T> event = typeOf(bus, null, listener);
        if (event != null) {
            bus.addListener(priority, false, event, listener);
        }
    }

    public static <T> void addListener(final LegacyEventBus bus, final LegacyEventPriority priority, final boolean receiveCanceled,
            final Consumer<T> listener) {
        final Class<T> event = typeOf(bus, null, listener);
        if (event != null) {
            bus.addListener(priority, receiveCanceled, event, listener);
        }
    }

    public static <T> void addListener(final LegacyEventBus bus, final LegacyEventPriority priority, final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addListener(priority, false, event, listener);
        }
    }

    public static <T> void addListener(final LegacyEventBus bus, final LegacyEventPriority priority, final boolean receiveCanceled,
            final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addListener(priority, receiveCanceled, event, listener);
        }
    }

    public static <T> void addGenericListener(final LegacyEventBus bus, final Class<?> generic, final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addGenericListener(generic, LegacyEventPriority.NORMAL, false, event, listener);
        }
    }

    public static <T> void addGenericListener(final LegacyEventBus bus, final Class<?> generic, final LegacyEventPriority priority,
            final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addGenericListener(generic, priority, false, event, listener);
        }
    }

    public static <T> void addGenericListener(final LegacyEventBus bus, final Class<?> generic, final LegacyEventPriority priority,
            final boolean receiveCanceled, final Consumer<T> listener, final Class<T> type) {
        final Class<T> event = typeOf(bus, type, listener);
        if (event != null) {
            bus.addGenericListener(generic, priority, receiveCanceled, event, listener);
        }
    }

    private static <T> Class<T> typeOf(final LegacyEventBus bus, final Class<T> type, final Consumer<T> listener) {
        if (type != null) {
            return type;
        }
        try {
            return listenerType(listener);
        } catch (final TypeNotPresentException e) {
            LegacyNotices.leftOut(modIdOf(bus), LegacyNotices.simpleName(e.typeName()), listener.getClass().getName(), e.toString());
            return null;
        } catch (final LinkageError e) {
            LegacyNotices.leftOut(modIdOf(bus), "an event", listener.getClass().getName(), LegacyNotices.reason(e));
            return null;
        }
    }

    private static String modIdOf(final LegacyEventBus bus) {
        return bus instanceof Bus b ? b.modId() : null;
    }

    @SuppressWarnings("unchecked")
    static <T> Class<T> listenerType(final Consumer<T> listener) {
        final Class<?> resolved = LegacyTypeResolver.resolveRawArgument(Consumer.class, listener.getClass());
        if (resolved == LegacyTypeResolver.Unknown.class) {
            throw unknownType(listener);
        }
        return (Class<T>) resolved;
    }

    static IllegalArgumentException unknownType(final Object listener) {
        return new IllegalArgumentException("Afterburner can't tell which event " + listener
                + " listens to: make it a class implementing Consumer<TheEvent>, or use addListener(priority, receiveCanceled, EventClass.class, listener)");
    }

    public static void constructed(final Object mod, final String subscribers) {
        final Class<?> modClass = mod.getClass();
        final Mod annotation = modClass.getAnnotation(Mod.class);
        final String modId = annotation != null ? annotation.value() : "";
        if (!SUBSCRIBED.add(modId + '@' + modClass.getName())) {
            return;
        }
        final BusGroup modGroup = activeModGroup();
        final char dist = FMLEnvironment.dist == Dist.CLIENT ? 'C' : 'S';
        for (final String entry : subscribers.split(";")) {
            if (entry.isEmpty()) {
                continue;
            }
            final String[] parts = entry.split(",", -1);
            if (parts.length != 4 || !parts[2].isEmpty() && !parts[2].equals(modId) || parts[3].indexOf(dist) < 0) {
                continue;
            }
            try {
                final Class<?> subscriber = Class.forName(parts[0], true, modClass.getClassLoader());
                if (!parts[1].equals("FORGE")) {
                    if (modGroup == null) {
                        LOGGER.warn("{}: no mod bus for {} while constructing {}", modId, parts[0], modClass.getName());
                    } else {
                        modBus(modGroup, modId).register(subscriber, modId);
                    }
                }
                if (!parts[1].equals("MOD")) {
                    FORGE.register(subscriber, modId);
                }
            } catch (final ReflectiveOperationException | LinkageError | RuntimeException e) {
                LegacyNotices.leftOutClass(modId, parts[0], LegacyNotices.reason(e));
            }
        }
    }

    private static final class Frame {
        final Object event;
        final Frame outer;
        boolean canceled;
        LegacyEventResult result = LegacyEventResult.DEFAULT;

        Frame(final Object event, final Frame outer) {
            this.event = event;
            this.outer = outer;
        }
    }

    private static final ThreadLocal<Frame> FRAMES = new ThreadLocal<>();
    private static final Map<Object, Frame> LOOSE = Collections.synchronizedMap(new WeakHashMap<>());

    static Frame push(final Object event) {
        final Frame frame = new Frame(event, FRAMES.get());
        final Frame loose = LOOSE.isEmpty() ? null : LOOSE.remove(event);
        if (loose != null) {
            frame.canceled = loose.canceled;
            frame.result = loose.result;
        }
        FRAMES.set(frame);
        return frame;
    }

    static void pop(final Frame frame) {
        FRAMES.set(frame.outer);
    }

    private static Frame frame(final Object event, final boolean create) {
        for (Frame frame = FRAMES.get(); frame != null; frame = frame.outer) {
            if (frame.event == event) {
                return frame;
            }
        }
        return create ? LOOSE.computeIfAbsent(event, e -> new Frame(e, null)) : LOOSE.get(event);
    }

    public static void setCanceled(final Object event, final boolean canceled) {
        frame(event, true).canceled = canceled;
    }

    public static void cancel(final Object event) {
        setCanceled(event, true);
    }

    public static boolean isCanceled(final Object event) {
        final Frame frame = frame(event, false);
        return frame != null && frame.canceled;
    }

    public static boolean isCancelable(final Object event) {
        return implementsNamed(event.getClass(), CANCELLABLE) || event.getClass().isAnnotationPresent(LegacyCancelable.class);
    }

    public static boolean hasResult(final Object event) {
        return event.getClass().isAnnotationPresent(LegacyHasResult.class);
    }

    public static LegacyEventResult getResult(final Object event) {
        final Frame frame = frame(event, false);
        return frame == null ? LegacyEventResult.DEFAULT : frame.result;
    }

    public static void setResult(final Object event, final LegacyEventResult result) {
        frame(event, true).result = result == null ? LegacyEventResult.DEFAULT : result;
    }

    public static LegacyEventPriority getPhase(final Object event) {
        return null;
    }

    public static void setPhase(final Object event, final LegacyEventPriority phase) {
    }

    static boolean isGameEvent(final Class<?> type) {
        return IS_GAME_EVENT.get(type);
    }

    private static boolean implementsNamed(final Class<?> type, final String name) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (c.getName().equals(name)) {
                return true;
            }
            for (final Class<?> itf : c.getInterfaces()) {
                if (implementsNamed(itf, name)) {
                    return true;
                }
            }
        }
        return false;
    }

    static List<Class<?>> targets(final Class<?> type) {
        return TARGETS.get(type);
    }

    private static void collectTargets(final Class<?> type, final List<Class<?>> out, final Set<Class<?>> seen) {
        if (!seen.add(type)) {
            return;
        }
        if (isGameEvent(type) && (!type.isSealed() || implementsNamed(type, "net.minecraftforge.eventbus.api.event.InheritableEvent"))) {
            out.add(type);
            return;
        }
        if (type.isSealed()) {
            for (final Class<?> permitted : type.getPermittedSubclasses()) {
                collectTargets(permitted, out, seen);
            }
        }
    }

    @SuppressWarnings("unchecked")
    static <T extends Throwable> RuntimeException sneaky(final Throwable t) throws T {
        throw (T) t;
    }

    record Local(Class<?> type, LegacyEventPriority priority, boolean receiveCanceled, Consumer<Object> call, Object owner) {
    }

    record Added(EventBus<?> bus, EventListener listener, Object owner) {
    }

    static final class Bus implements LegacyEventBus {
        private final BusGroup group;
        private final String name;
        private final List<Local> locals = new ArrayList<>();
        private final List<Added> added = new ArrayList<>();
        private final Map<Class<?>, List<Local>> dispatch = new ConcurrentHashMap<>();

        Bus(final BusGroup group, final String name) {
            this.group = group;
            this.name = name;
        }

        @Override
        public BusGroup group() {
            return group;
        }

        @Override
        public String toString() {
            return "LegacyEventBus[" + name + "]";
        }

        String modId() {
            if (group != null && group != BusGroup.DEFAULT && !"forge".equals(name) && !"own".equals(name)) {
                return name;
            }
            try {
                final BusGroup active = activeModGroup();
                if (active != null) {
                    final Bus mod = MOD_BUSES.get(active);
                    if (mod != null) {
                        return mod.name;
                    }
                }
                final ModContainer container = ModLoadingContext.get().getContainer();
                if (container != null) {
                    final String id = container.getModId();
                    if (id != null && !id.isEmpty() && !"minecraft".equals(id) && !"forge".equals(id)) {
                        return id;
                    }
                }
            } catch (final RuntimeException | LinkageError ignored) {
            }
            return null;
        }

        @Override
        public void register(final Object target) {
            register(target, null);
        }

        void register(final Object target, final String modId) {
            final boolean statics = target instanceof Class<?>;
            final Class<?> type = statics ? (Class<?>) target : target.getClass();
            final String id = modId != null ? modId : modId();
            final Set<String> done = new HashSet<>();
            for (Class<?> c = type; c != null && c != Object.class; ) {
                final List<Found> methods;
                try {
                    methods = listenerMethods(c, id);
                } catch (final LinkageError e) {
                    LegacyNotices.leftOutClass(id, c.getName(), LegacyNotices.reason(e));
                    break;
                }
                for (final Found method : methods) {
                    try {
                        if (method.statics() != statics || !done.add(method.key())) {
                            continue;
                        }
                        MethodHandle handle = method.call();
                        if (!statics) {
                            handle = handle.bindTo(target);
                        }
                        final MethodHandle call = handle.asType(LISTENER_TYPE);
                        final Consumer<Object> consumer = event -> {
                            try {
                                call.invokeExact(event);
                            } catch (final Throwable t) {
                                throw LegacyEvents.<RuntimeException>sneaky(t);
                            }
                        };
                        listen(method.event(), method.priority(), method.receiveCanceled(), consumer, target, method.what(), id);
                    } catch (final RuntimeException e) {
                        LOGGER.warn("{} can't listen: {}", method.what(), e.toString());
                    } catch (final LinkageError e) {
                        LegacyNotices.leftOut(id, eventName(method.event()), method.what(), LegacyNotices.reason(e));
                    }
                }
                try {
                    c = c.getSuperclass();
                } catch (final LinkageError e) {
                    LegacyNotices.leftOutClass(id, type.getName(), LegacyNotices.reason(e));
                    break;
                }
            }
        }

        @Override
        public void unregister(final Object target) {
            synchronized (this) {
                locals.removeIf(local -> local.owner == target);
                dispatch.clear();
                final List<Added> remove = added.stream().filter(a -> a.owner == target).toList();
                added.removeAll(remove);
                for (final Added a : remove) {
                    a.bus.removeListener(a.listener);
                }
            }
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> void addListener(final LegacyEventPriority priority, final boolean receiveCanceled, final Class<T> type, final Consumer<T> listener) {
            listen(type, priority, receiveCanceled, (Consumer<Object>) listener, listener, listener.getClass().getName());
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> void addGenericListener(final Class<?> generic, final LegacyEventPriority priority, final boolean receiveCanceled, final Class<T> type,
                final Consumer<T> listener) {
            final Method genericType = genericTypeMethod(type);
            if (genericType == null && type == net.minecraftforge.event.AttachCapabilitiesEvent.class) {
                final Class<?> kind = genericEvent(type, generic);
                if (kind != null) {
                    listen(kind, priority, receiveCanceled, (Consumer<Object>) listener, listener, listener.getClass().getName());
                }
                return;
            }
            final Consumer<Object> call = genericType == null ? (Consumer<Object>) listener : event -> {
                try {
                    if (generic.equals(genericType.invoke(event))) {
                        ((Consumer<Object>) listener).accept(event);
                    }
                } catch (final ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            };
            listen(type, priority, receiveCanceled, call, listener, listener.getClass().getName());
        }

        private static Method genericTypeMethod(final Class<?> type) {
            try {
                return type.getMethod("getGenericType");
            } catch (final NoSuchMethodException e) {
                return null;
            }
        }

        private void listen(final Class<?> type, final LegacyEventPriority priority, final boolean receiveCanceled, final Consumer<Object> call,
                final Object owner, final String what) {
            listen(type, priority, receiveCanceled, call, owner, what, modId());
        }

        private void listen(final Class<?> type, final LegacyEventPriority priority, final boolean receiveCanceled, final Consumer<Object> call,
                final Object owner, final String what, final String modId) {
            if (type == null) {
                LegacyNotices.leftOut(modId, "an event", what, "the event class could not be loaded");
                return;
            }
            if (type == LegacyRemovedEvent.class) {
                LegacyNotices.leftOut(modId, "a removed Forge event", what, "mapped to LegacyRemovedEvent by the rules");
                return;
            }
            final String event = eventName(type);
            final Consumer<Object> guarded = new LegacyListenerGuard(call, modId, event, what);
            final List<Added> fresh = new ArrayList<>();
            try {
                final List<Class<?>> targets = group == null ? List.of() : targets(type);
                if (targets.isEmpty()) {
                    if (isGameEvent(type)) {
                        LOGGER.warn("{} listens to {}, which no 26.3 event bus carries", what, type.getName());
                    }
                    synchronized (this) {
                        locals.add(new Local(type, priority, receiveCanceled, guarded, owner));
                        dispatch.clear();
                    }
                    return;
                }
                for (final Class<?> target : targets) {
                    final BusGroup busGroup = IModBusEvent.class.isAssignableFrom(target) ? modGroupFor(target) : BusGroup.DEFAULT;
                    if (busGroup == null) {
                        LOGGER.warn("{} listens to the mod bus event {} on the Forge bus outside mod construction", what, target.getName());
                        continue;
                    }
                    final EventListener listener = addTo(busGroup, target, priority, receiveCanceled, guarded);
                    final Added item = new Added(EventBus.create(busGroup, (Class) target), listener, owner);
                    synchronized (this) {
                        added.add(item);
                        fresh.add(item);
                    }
                }
            } catch (final LinkageError e) {
                synchronized (this) {
                    added.removeAll(fresh);
                }
                for (final Added item : fresh) {
                    item.bus.removeListener(item.listener);
                }
                LegacyNotices.leftOut(modId, event, what, LegacyNotices.reason(e));
            }
        }

        private BusGroup modGroupFor(final Class<?> event) {
            return group != BusGroup.DEFAULT ? group : activeModGroup();
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static EventListener addTo(final BusGroup group, final Class<?> target, final LegacyEventPriority priority, final boolean receiveCanceled,
                final Consumer<Object> call) {
            final EventBus bus = EventBus.create(group, (Class) target);
            if (bus instanceof CancellableEventBus cancellable) {
                if (priority == LegacyEventPriority.MONITOR) {
                    return cancellable.addListener((ObjBooleanBiConsumer<Object> & Wrapped) (event, canceled) -> {
                        if (!canceled || receiveCanceled) {
                            final Frame frame = push(event);
                            frame.canceled = canceled;
                            try {
                                call.accept(event);
                            } finally {
                                pop(frame);
                            }
                        }
                    });
                }
                return cancellable.addListener(priority.priority(), (Predicate<Object> & Wrapped) event -> {
                    final Frame frame = push(event);
                    try {
                        call.accept(event);
                        return frame.canceled;
                    } finally {
                        pop(frame);
                    }
                });
            }
            final Consumer<Object> framed = isMutable(target) ? (Consumer<Object> & Wrapped) event -> {
                final Frame frame = push(event);
                try {
                    call.accept(event);
                } finally {
                    pop(frame);
                }
            } : call;
            try {
                return bus.addListener(priority.priority(), framed);
            } catch (final IllegalArgumentException e) {
                if (priority != LegacyEventPriority.MONITOR) {
                    throw e;
                }
                return bus.addListener(LegacyEventPriority.LOWEST.priority(), framed);
            }
        }

        private static boolean isMutable(final Class<?> target) {
            return !target.isRecord();
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public boolean post(final Object event) {
            final Class<?> type = event.getClass();
            if (group != null && isGameEvent(type)) {
                final BusGroup busGroup = IModBusEvent.class.isAssignableFrom(type) ? modGroupFor(type) : BusGroup.DEFAULT;
                return busGroup != null && postGame(EventBus.create(busGroup, (Class) type), event);
            }
            final List<Local> listeners = dispatch.computeIfAbsent(type, this::listenersFor);
            if (listeners.isEmpty()) {
                return false;
            }
            final Frame frame = push(event);
            try {
                for (final Local local : listeners) {
                    if (!frame.canceled || local.receiveCanceled) {
                        local.call.accept(event);
                    }
                }
                return frame.canceled;
            } finally {
                pop(frame);
            }
        }

        private synchronized List<Local> listenersFor(final Class<?> type) {
            final List<Local> out = new ArrayList<>();
            for (final Local local : locals) {
                if (local.type.isAssignableFrom(type)) {
                    out.add(local);
                }
            }
            out.sort(Comparator.comparing(Local::priority));
            return List.copyOf(out);
        }
    }

    static Class<?> genericEvent(final Class<?> event, final Class<?> generic) {
        if (generic == null || event != net.minecraftforge.event.AttachCapabilitiesEvent.class) {
            return event;
        }
        return switch (generic.getName()) {
            case "net.minecraft.world.entity.Entity" -> net.minecraftforge.event.AttachCapabilitiesEvent.Entities.class;
            case "net.minecraft.world.level.block.entity.BlockEntity" -> net.minecraftforge.event.AttachCapabilitiesEvent.BlockEntities.class;
            case "net.minecraft.world.item.ItemStack" -> net.minecraftforge.event.AttachCapabilitiesEvent.ItemStacks.class;
            case "net.minecraft.world.level.chunk.LevelChunk" -> net.minecraftforge.event.AttachCapabilitiesEvent.LevelChunks.class;
            case "net.minecraft.world.level.Level" -> net.minecraftforge.event.AttachCapabilitiesEvent.Levels.class;
            default -> null;
        };
    }

    private static Class<?> genericOf(final String signature, final ClassLoader loader) {
        if (signature == null) {
            return null;
        }
        final int open = signature.indexOf('<');
        final int close = signature.indexOf(">;)");
        if (open < 0 || close < open || signature.charAt(open + 1) != 'L' || signature.charAt(close - 1) != ';') {
            return null;
        }
        final String name = signature.substring(open + 2, close - 1);
        if (name.indexOf('<') >= 0 || name.indexOf(';') >= 0) {
            return null;
        }
        try {
            return Class.forName(name.replace('/', '.'), false, loader);
        } catch (final ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private record Found(MethodHandle call, Class<?> event, LegacyEventPriority priority, boolean receiveCanceled, boolean statics,
            String what, String key) {
    }

    static List<Found> listenerMethods(final Class<?> type, final String modId) {
        final List<Found> out = new ArrayList<>();
        try {
            for (final Method method : type.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(LegacySubscribeEvent.class)) {
                    continue;
                }
                final String what = type.getName() + "." + method.getName();
                if (method.getParameterCount() != 1) {
                    LOGGER.warn("{} has @SubscribeEvent but takes {} parameters, not one event", what, method.getParameterCount());
                    continue;
                }
                final LegacySubscribeEvent subscribe = method.getAnnotation(LegacySubscribeEvent.class);
                if (subscribe == null) {
                    continue;
                }
                try {
                    method.setAccessible(true);
                    final java.lang.reflect.Type param = method.getGenericParameterTypes()[0];
                    final Class<?> generic = param instanceof java.lang.reflect.ParameterizedType parameterized
                            && parameterized.getActualTypeArguments().length == 1
                            && parameterized.getActualTypeArguments()[0] instanceof Class<?> c ? c : null;
                    final Class<?> event = genericEvent(method.getParameterTypes()[0], generic);
                    if (event == null) {
                        LOGGER.debug("{} listens to {}<{}>, which 1.21 never fired", what, method.getParameterTypes()[0].getName(), generic.getName());
                        continue;
                    }
                    out.add(new Found(LOOKUP.unreflect(method), event, subscribe.priority(), subscribe.receiveCanceled(),
                            Modifier.isStatic(method.getModifiers()), what, method.getName() + Type.getMethodDescriptor(method)));
                } catch (final IllegalAccessException | RuntimeException e) {
                    LOGGER.warn("{} can't listen: {}", what, e.toString());
                } catch (final LinkageError e) {
                    LegacyNotices.leftOut(modId, eventName(method), what, LegacyNotices.reason(e));
                }
            }
            return out;
        } catch (final LinkageError e) {
            LOGGER.debug("Reading the listeners of {} from its class file: {}", type.getName(), e.toString());
        }
        final String resource = type.getName().replace('.', '/') + ".class";
        final byte[] bytes;
        try (InputStream in = type.getModule().isNamed() ? type.getModule().getResourceAsStream(resource)
                : type.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                return out;
            }
            bytes = in.readAllBytes();
        } catch (final IOException e) {
            return out;
        }
        final String annotation = Type.getDescriptor(LegacySubscribeEvent.class);
        final List<Object[]> marked = new ArrayList<>();
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor, final String signature, final String[] exceptions) {
                final Object[] entry = {name, descriptor, Integer.valueOf(access), null, Boolean.FALSE, signature};
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public AnnotationVisitor visitAnnotation(final String desc, final boolean visible) {
                        if (!desc.equals(annotation)) {
                            return null;
                        }
                        marked.add(entry);
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            public void visit(final String key, final Object value) {
                                if ("receiveCanceled".equals(key)) {
                                    entry[4] = value;
                                }
                            }

                            @Override
                            public void visitEnum(final String key, final String desc, final String value) {
                                if ("priority".equals(key)) {
                                    entry[3] = value;
                                }
                            }
                        };
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (final Object[] method : marked) {
            final String name = (String) method[0];
            final String descriptor = (String) method[1];
            final boolean isStatic = ((Integer) method[2] & Opcodes.ACC_STATIC) != 0;
            final Type[] args = Type.getArgumentTypes(descriptor);
            final String what = type.getName() + "." + name;
            if (args.length != 1) {
                LOGGER.warn("{} has @SubscribeEvent but takes {} parameters, not one event", what, args.length);
                continue;
            }
            final String event = eventName(args[0]);
            final Class<?> eventType;
            final MethodType methodType;
            try {
                eventType = genericEvent(classOf(args[0], type.getClassLoader()), genericOf((String) method[5], type.getClassLoader()));
                methodType = MethodType.fromMethodDescriptorString(descriptor, type.getClassLoader());
            } catch (final ReflectiveOperationException | LinkageError | TypeNotPresentException e) {
                LegacyNotices.leftOut(modId, event, what, LegacyNotices.reason(e));
                continue;
            }
            if (eventType == null) {
                LOGGER.debug("{} listens to a kind of {} that 1.21 never fired", what, event);
                continue;
            }
            try {
                MethodHandles.Lookup lookup = LOOKUP;
                try {
                    lookup = MethodHandles.privateLookupIn(type, LOOKUP);
                } catch (final IllegalAccessException | RuntimeException ignored) {
                }
                final MethodHandle handle = isStatic ? lookup.findStatic(type, name, methodType)
                        : lookup.findVirtual(type, name, methodType);
                final LegacyEventPriority priority = method[3] == null ? LegacyEventPriority.NORMAL
                        : LegacyEventPriority.valueOf((String) method[3]);
                final boolean receiveCanceled = Boolean.TRUE.equals(method[4]);
                out.add(new Found(handle, eventType, priority, receiveCanceled, isStatic, what, name + descriptor));
            } catch (final ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("{} can't listen: {}", what, e.toString());
            }
        }
        return out;
    }

    private static String eventName(final Method method) {
        try {
            final Class<?>[] params = method.getParameterTypes();
            return params.length == 1 ? eventName(params[0]) : "an event";
        } catch (final LinkageError e) {
            return "an event";
        }
    }

    private static String eventName(final Class<?> type) {
        return type == null ? "an event" : LegacyNotices.simpleName(type.getName());
    }

    private static String eventName(final Type type) {
        if (type.getSort() != Type.OBJECT && type.getSort() != Type.ARRAY) {
            return "an event";
        }
        return LegacyNotices.simpleName(type.getClassName());
    }

    private static Class<?> classOf(final Type type, final ClassLoader loader) throws ClassNotFoundException {
        return switch (type.getSort()) {
            case Type.BOOLEAN -> boolean.class;
            case Type.BYTE -> byte.class;
            case Type.CHAR -> char.class;
            case Type.SHORT -> short.class;
            case Type.INT -> int.class;
            case Type.LONG -> long.class;
            case Type.FLOAT -> float.class;
            case Type.DOUBLE -> double.class;
            case Type.ARRAY -> Class.forName(type.getDescriptor().replace('/', '.'), false, loader);
            default -> Class.forName(type.getClassName(), false, loader);
        };
    }

    static String activeModId() {
        try {
            final ModContainer container = ModLoadingContext.get().getContainer();
            final String id = container == null ? null : container.getModId();
            return id == null ? "" : id;
        } catch (final RuntimeException | LinkageError e) {
            return "";
        }
    }
}
