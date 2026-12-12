package com.afterburner.loader.forge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DebugLevelSource;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.GameData;
import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.registries.RegistryManager;

final class LiveRegistries {
    private static final Class<?> WRAPPER = wrapperClass();
    private static final Field WRAPPER_FROZEN = Access.field(WRAPPER, "frozen");
    private static final Field WRAPPER_HOLDERS_BY_ID = Access.field(WRAPPER, "holdersById");
    private static final Method WRAPPER_REFRESH_TAGS = Access.method(WRAPPER, "refreshTagsInHoldersForge");
    private static final Field MAPPED_FROZEN = Access.field(MappedRegistry.class, "frozen");
    private static final Field MAPPED_BY_ID = Access.field(MappedRegistry.class, "byId");
    private static final Field MAPPED_COMPONENT_LOOKUP = Access.field(MappedRegistry.class, "componentLookup");
    private static final Method MAPPED_REFRESH_TAGS = Access.method(MappedRegistry.class, "refreshTagsInHolders");
    private static final Method GET_WRAPPER = Access.method(ForgeRegistry.class, "getWrapper");
    private static final Field FORGE_FROZEN = Access.field(ForgeRegistry.class, "isFrozen");
    private static final Field MANAGER_REGISTRIES = Access.field(RegistryManager.class, "registries");
    private static final Constructor<RegisterEvent> REGISTER_EVENT = Access.constructor(RegisterEvent.class,
            ResourceKey.class, ForgeRegistry.class, Registry.class);

    private final Map<Registry<?>, Boolean> opened = new LinkedHashMap<>();
    private final Map<ForgeRegistry<?>, Boolean> unlocked = new LinkedHashMap<>();
    private final Map<Identifier, Set<Identifier>> namesBefore = new HashMap<>();
    private final Set<Object> created = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final int blockStateBitsBefore;
    private boolean initialOpenDone;
    private boolean closed;

    private LiveRegistries() {
        this.blockStateBitsBefore = Mth.ceillog2(Block.BLOCK_STATE_REGISTRY.size());
    }

    static LiveRegistries open() {
        final LiveRegistries session = new LiveRegistries();
        for (final Map.Entry<Identifier, ForgeRegistry<?>> entry : activeRegistries().entrySet()) {
            session.namesBefore.put(entry.getKey(), new HashSet<>(entry.getValue().getKeys()));
        }
        session.openAll();
        session.initialOpenDone = true;
        return session;
    }

    void openNew() {
        openAll();
    }

    private void openAll() {
        final Registry<?> root = BuiltInRegistries.REGISTRY;
        if (!opened.containsKey(root) && root instanceof MappedRegistry<?>) {
            opened.put(root, Access.getBoolean(MAPPED_FROZEN, root));
            Access.setBoolean(MAPPED_FROZEN, root, false);
        }
        for (final Registry<?> registry : BuiltInRegistries.REGISTRY) {
            if (opened.containsKey(registry)) {
                continue;
            }
            if (initialOpenDone) {
                created.add(registry);
            }
            if (WRAPPER.isInstance(registry)) {
                opened.put(registry, Access.getBoolean(WRAPPER_FROZEN, registry));
                Access.setBoolean(WRAPPER_FROZEN, registry, false);
            } else if (registry instanceof MappedRegistry<?>) {
                opened.put(registry, Access.getBoolean(MAPPED_FROZEN, registry));
                Access.setBoolean(MAPPED_FROZEN, registry, false);
            }
        }
        for (final ForgeRegistry<?> registry : activeRegistries().values()) {
            if (!unlocked.containsKey(registry)) {
                if (initialOpenDone) {
                    created.add(registry);
                }
                unlocked.put(registry, Access.getBoolean(FORGE_FROZEN, registry));
                registry.unfreeze();
            }
        }
    }

    int register(final ModContainer container) {
        openNew();
        if (container.getModBusGroup() == null) {
            return 0;
        }
        final Set<Identifier> keys = new HashSet<>(activeRegistries().keySet());
        keys.addAll(RegistryManager.getVanillaRegistryKeys());
        final Set<Identifier> ordered = new LinkedHashSet<>(vanillaRegistryOrder());
        ordered.retainAll(keys);
        ordered.addAll(keys.stream().sorted(Identifier::compareNamespaced).toList());

        final RuntimeException aggregate = new RuntimeException("Registration failed for " + container.getModId());
        for (final Identifier name : ordered) {
            try {
                final ResourceKey<? extends Registry<?>> key = ResourceKey.createRegistryKey(name);
                final ForgeRegistry<?> forge = RegistryManager.ACTIVE.getRegistry(name);
                final Registry<?> vanilla = BuiltInRegistries.REGISTRY.getValue(name);
                final RegisterEvent event = Access.construct(REGISTER_EVENT, key, forge, vanilla);
                RegisterEvent.getBus(container.getModBusGroup()).post(event);
            } catch (final Throwable t) {
                aggregate.addSuppressed(t);
            }
        }
        if (aggregate.getSuppressed().length > 0) {
            throw aggregate;
        }
        return addedEntries().values().stream().mapToInt(List::size).sum();
    }

    void registerAll(final List<ModContainer> containers, final java.util.function.BiConsumer<ModContainer, Runnable> withActive,
            final @org.jspecify.annotations.Nullable Runnable afterItems) {
        openNew();
        boolean looped = false;
        try {
            looped = LiveRegisterLoop.run(containers, afterItems);
        } finally {
            if (looped) {
                unlocked.keySet().forEach(ForgeRegistry::unfreeze);
            }
        }
        if (looped) {
            openNew();
            return;
        }
        for (final ModContainer container : containers) {
            withActive.accept(container, () -> register(container));
        }
    }

    Map<Identifier, List<Identifier>> addedEntries() {
        final Map<Identifier, List<Identifier>> added = new LinkedHashMap<>();
        for (final Map.Entry<Identifier, ForgeRegistry<?>> entry : activeRegistries().entrySet()) {
            final Set<Identifier> before = namesBefore.getOrDefault(entry.getKey(), Set.of());
            final List<Identifier> names = new ArrayList<>();
            for (final Identifier name : entry.getValue().getKeys()) {
                if (!before.contains(name)) {
                    names.add(name);
                }
            }
            if (!names.isEmpty()) {
                names.sort(Identifier::compareNamespaced);
                added.put(entry.getKey(), names);
            }
        }
        return added;
    }

    boolean close() {
        if (closed) {
            return false;
        }
        closed = true;
        final Map<Identifier, List<Identifier>> added = addedEntries();

        for (final Map.Entry<ForgeRegistry<?>, Boolean> entry : unlocked.entrySet()) {
            final ForgeRegistry<?> registry = entry.getKey();
            if (entry.getValue()) {
                registry.freeze();
            } else if (created.contains(registry)) {
                registry.freeze();
                try {
                    registry.bake();
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.warn("Baking new registry {} failed", registry.getRegistryName(), e);
                }
            }
        }

        for (final Map.Entry<Registry<?>, Boolean> entry : opened.entrySet()) {
            final Registry<?> registry = entry.getKey();
            final boolean wasFrozen = entry.getValue();
            if (WRAPPER.isInstance(registry)) {
                if (wasFrozen) {
                    Access.setBoolean(WRAPPER_FROZEN, registry, true);
                    refreshHolders(registry, WRAPPER_REFRESH_TAGS, Access.get(WRAPPER_HOLDERS_BY_ID, registry));
                } else if (created.contains(registry)) {
                    freezeNew(registry);
                }
            } else if (registry instanceof MappedRegistry<?>) {
                if (wasFrozen) {
                    Access.setBoolean(MAPPED_FROZEN, registry, true);
                    refreshHolders(registry, MAPPED_REFRESH_TAGS, Access.get(MAPPED_BY_ID, registry));
                } else if (created.contains(registry)) {
                    freezeNew(registry);
                }
            }
        }

        final List<Identifier> blocks = added.get(BuiltInRegistries.BLOCK.key().identifier());
        if (blocks != null) {
            addBlockStates(blocks);
        }
        copyToFrozenSnapshot(added);
        for (final Identifier registry : added.keySet()) {
            applyObjectHolders(registry);
        }
        final int bitsAfter = Mth.ceillog2(Block.BLOCK_STATE_REGISTRY.size());
        return bitsAfter > blockStateBitsBefore;
    }

    private static void refreshHolders(final Registry<?> registry, final Method refreshTags, final Object holdersById) {
        try {
            Access.invoke(refreshTags, registry);
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not refresh tags of {}", registry.key().identifier(), e);
        }
        resetComponentLookup(registry, holdersById);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    static void resetComponentLookup(final Registry<?> registry, final Object holdersById) {
        if (holdersById instanceof Iterable<?> holders) {
            Access.set(MAPPED_COMPONENT_LOOKUP, registry, new DataComponentLookup((Iterable) holders));
        }
    }

    static void resetComponentLookups() {
        for (final Registry<?> registry : BuiltInRegistries.REGISTRY) {
            if (WRAPPER.isInstance(registry)) {
                resetComponentLookup(registry, Access.get(WRAPPER_HOLDERS_BY_ID, registry));
            } else if (registry instanceof MappedRegistry<?>) {
                resetComponentLookup(registry, Access.get(MAPPED_BY_ID, registry));
            }
        }
    }

    private static void freezeNew(final Registry<?> registry) {
        try {
            ((MappedRegistry<?>) registry).freeze();
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Freezing new registry {} failed", registry.key().identifier(), e);
        }
    }

    private static void addBlockStates(final List<Identifier> names) {
        for (final Identifier name : names) {
            final Block block = BuiltInRegistries.BLOCK.getValue(name);
            for (final BlockState state : block.getStateDefinition().getPossibleStates()) {
                if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) {
                    Block.BLOCK_STATE_REGISTRY.add(state);
                }
                try {
                    state.initCache();
                } catch (final IllegalArgumentException e) {
                    if (!com.afterburner.loader.legacy.runtime.LegacyShapes.isOn() && e.getMessage() != null
                            && e.getMessage().startsWith("Cannot set property")) {
                        throw new LiveLoadException.NeedsRestart(name + " builds on a game block in a way that only works when"
                                + " 1.21 mods are in mods/legacy as the game starts; it loads at the next start");
                    }
                    throw e;
                }
            }
            block.getLootTable();
        }
        DebugLevelSource.initValidStates();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void copyToFrozenSnapshot(final Map<Identifier, List<Identifier>> added) {
        for (final Map.Entry<Identifier, List<Identifier>> entry : added.entrySet()) {
            final ForgeRegistry active = RegistryManager.ACTIVE.getRegistry(entry.getKey());
            final ForgeRegistry frozen = RegistryManager.FROZEN.getRegistry(entry.getKey());
            if (active == null || frozen == null) {
                continue;
            }
            final boolean wasLocked = Access.getBoolean(FORGE_FROZEN, frozen);
            frozen.unfreeze();
            try {
                for (final Identifier name : entry.getValue()) {
                    final Object value = active.getRaw(name);
                    if (value != null && !frozen.containsKey(name)) {
                        frozen.register(active.getID(name), name, value);
                    }
                }
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("Could not copy new {} entries into the frozen registry snapshot", entry.getKey(), e);
            } finally {
                if (wasLocked) {
                    frozen.freeze();
                }
            }
        }
    }

    private static void applyObjectHolders(final Identifier registry) {
        try {
            final Class<?> holders = Class.forName("net.minecraftforge.registries.ObjectHolderRegistry");
            Method byName = null;
            for (final Method method : holders.getDeclaredMethods()) {
                if (method.getName().equals("applyObjectHolders") && method.getParameterCount() == 1) {
                    byName = method;
                }
            }
            if (byName == null) {
                throw new IllegalStateException("No applyObjectHolders method with one parameter (this Forge version is not supported)");
            }
            final Method apply = Access.method(holders, "applyObjectHolders", byName.getParameterTypes()[0]);
            final Object argument = byName.getParameterTypes()[0] == Identifier.class ? registry
                    : (java.util.function.Predicate<Identifier>) registry::equals;
            Access.invoke(apply, null, argument);
        } catch (final ClassNotFoundException | RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Applying object holders for {} failed", registry, e);
        }
    }

    @SuppressWarnings("unchecked")
    static Map<Identifier, ForgeRegistry<?>> activeRegistries() {
        return new LinkedHashMap<>((Map<Identifier, ForgeRegistry<?>>) Access.get(MANAGER_REGISTRIES, RegistryManager.ACTIVE));
    }

    @SuppressWarnings("unchecked")
    private static Set<Identifier> vanillaRegistryOrder() {
        final Set<Identifier> order = Access.get(null, GameData.class, "vanillaRegistryOrder");
        return order == null ? Set.of() : order;
    }

    private static Class<?> wrapperClass() {
        try {
            return Class.forName("net.minecraftforge.registries.NamespacedWrapper");
        } catch (final ClassNotFoundException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unused")
    private static Object wrapperOf(final ForgeRegistry<?> registry) {
        return Access.invoke(GET_WRAPPER, registry);
    }

    static void bindNewComponents(final net.minecraft.core.HolderLookup.@org.jspecify.annotations.Nullable Provider lookup) {
        bindNewComponents(lookup, false);
    }

    static void bindNewComponents(final net.minecraft.core.HolderLookup.@org.jspecify.annotations.Nullable Provider lookup, final boolean early) {
        if (lookup == null) {
            BOUND_EARLY.clear();
            return;
        }
        final List<net.minecraft.core.component.DataComponentInitializers.PendingComponents<?>> pending;
        try {
            pending = BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(lookup);
        } catch (final RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.warn("Could not give the new entries their components; they get them at the next reload", e);
            BOUND_EARLY.clear();
            return;
        }
        int bound = 0;
        for (final net.minecraft.core.component.DataComponentInitializers.PendingComponents<?> registry : pending) {
            bound += bindUnbound(registry, early);
        }
        if (!early) {
            BOUND_EARLY.clear();
        }
        if (bound > 0) {
            LiveForgeMods.LOGGER.debug("Bound the components of {} new entries{}", bound, early ? " (early)" : "");
        }
    }

    private static final Set<net.minecraft.core.Holder.Reference<?>> BOUND_EARLY =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private static <T> int bindUnbound(final net.minecraft.core.component.DataComponentInitializers.PendingComponents<T> pending,
            final boolean early) {
        final int[] bound = {0};
        pending.forEach((holder, components) -> {
            if (!holder.areComponentsBound() || (!early && BOUND_EARLY.remove(holder))) {
                holder.bindComponents(components);
                if (early) {
                    BOUND_EARLY.add(holder);
                }
                bound[0]++;
            }
        });
        return bound[0];
    }
}
