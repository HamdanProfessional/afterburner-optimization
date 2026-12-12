package com.afterburner.loader.forge;

import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.BiFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.CreativeModeTabRegistry;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.AutoRegisterCapability;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.EntityAttributeModificationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.DeferredWorkQueue;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.ModLoadingStage;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.IModBusEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.event.lifecycle.FMLDedicatedServerSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.event.lifecycle.InterModEnqueueEvent;
import net.minecraftforge.fml.event.lifecycle.InterModProcessEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.moddiscovery.ModFile;
import net.minecraftforge.forgespi.language.IModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.forgespi.language.IModLanguageProvider;
import net.minecraftforge.forgespi.language.ModFileScanData;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.registries.DataPackRegistryEvent;
import net.minecraftforge.registries.NewRegistryEvent;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;

final class LiveModLoad {
    private static final Method SET_ACTIVE = Access.method(ModLoadingContext.class, "setActiveContainer", ModContainer.class);
    private static final Method ACCEPT_EVENT = Access.method(ModContainer.class, "acceptEvent", IModBusEvent.class);
    private static final Field ACTIVITY_MAP = Access.field(ModContainer.class, "activityMap");
    private static final Field STAGE = Access.field(ModContainer.class, "modLoadingStage");
    private static final Field CONFIGS = Access.field(ModContainer.class, "configs");
    private static final Field DEPENDENCIES = Access.field(ModContainer.class, "dependencies");
    private static final Field QUEUE_TASKS = Access.field(DeferredWorkQueue.class, "tasks");
    private static final Method OPEN_CONFIG = Access.method(ConfigTracker.class, "openConfig", ModConfig.class, Path.class);
    private static final Field NETWORK_LOCK = Access.field(NetworkRegistry.class, "lock");
    private static final Class<?> TASK_INFO = taskInfoClass();
    private static final String CLIENT_EVENT = "net.minecraftforge.client.event.";
    private static final Set<String> HANDLED_EVENTS = Set.of(
            "net.minecraftforge.registries.NewRegistryEvent",
            "net.minecraftforge.registries.DataPackRegistryEvent$NewRegistry",
            CLIENT_EVENT + "RegisterClientReloadListenersEvent",
            CLIENT_EVENT + "EntityRenderersEvent$RegisterLayerDefinitions",
            CLIENT_EVENT + "EntityRenderersEvent$RegisterRenderers",
            CLIENT_EVENT + "RegisterClientTooltipComponentFactoriesEvent",
            CLIENT_EVENT + "RegisterEntitySpectatorShadersEvent",
            CLIENT_EVENT + "RegisterNamedRenderTypesEvent",
            CLIENT_EVENT + "RegisterItemDecorationsEvent",
            CLIENT_EVENT + "RegisterTextureAtlasSpriteLoadersEvent",
            CLIENT_EVENT + "RegisterColorHandlersEvent$ColorResolvers",
            CLIENT_EVENT + "RegisterKeyMappingsEvent",
            CLIENT_EVENT + "AddGuiOverlayLayersEvent");

    final LiveModFile file;
    final List<ModContainer> containers = new ArrayList<>();
    final Set<String> addedPacks = new java.util.LinkedHashSet<>();
    final List<String> warnings;
    Map<Identifier, List<Identifier>> added = Map.of();
    boolean paletteGrew;
    private boolean addedToModList;
    Map<net.minecraftforge.eventbus.api.bus.EventBus<?>, List<ListenerCapture.Direct>> worldListeners = Map.of();
    List<LiveMixins.JoinHook> joinHooks = List.of();
    private ListenerCapture.@Nullable Held heldTicks;
    private @Nullable ListenerCapture loaded;

    private final StringBuilder phases = new StringBuilder();
    private long phaseStart = System.nanoTime();
    private @Nullable Thread gameThread;

    LiveModLoad(final LiveModFile file) {
        this.file = file;
        this.warnings = new ArrayList<>(file.warnings);
    }

    void apply(final @Nullable MinecraftServer server) {
        phaseStart = System.nanoTime();
        final Thread thread = Thread.currentThread();
        gameThread = thread;
        final ClassLoader previousLoader = thread.getContextClassLoader();
        thread.setContextClassLoader(GameLayer.gameClassLoader());
        final boolean networkWasLocked = Access.getBoolean(NETWORK_LOCK, null);
        Access.setBoolean(NETWORK_LOCK, null, false);
        final boolean modLoadingBefore = FMLEnvironment.dist.isClient() && LiveClient.setModLoading(true);
        LiveRegistries registries = null;
        ListenerCapture listening = null;
        ModuleLayer modLayer = null;
        try {
            registries = LiveRegistries.open();
            final ModuleLayer layer = GameLayer.add(file.jars);
            modLayer = layer;
            lap("layer");
            LiveMixins.apply(file, layer, warnings);
            lap("mixins");
            buildContainers(layer);
            addToModList();
            rescanLibraries();
            lap("containers");

            LivePermissions.listen();
            final ListenerCapture capture = ListenerCapture.snapshot();
            listening = capture;
            final LiveRegistries open = registries;

            stage(ModLoadingStage.CONSTRUCT, FMLConstructModEvent::new);
            createRegistries(capture);
            injectCapabilities();
            final ComponentLookup lookup = new ComponentLookup(server);
            open.registerAll(containers, LiveModLoad::withActive, () -> {
                if (com.afterburner.loader.legacy.runtime.LegacyHooks.takeMadeItems()) {
                    LiveRegistries.bindNewComponents(lookup.get(), true);
                }
            });
            replayCommonStartupEvents(capture);
            lap("registration");

            final LiveRegistries closing = registries;
            registries = null;
            added = closing.addedEntries();
            paletteGrew = closing.close();
            if (added.containsKey(Registries.CREATIVE_MODE_TAB.identifier())) {
                sortCreativeTabs();
            }
            if (added.containsKey(Registries.ITEM.identifier())) {
                LiveRegistries.bindNewComponents(lookup.get());
            }
            lap("registries");
            if (FMLEnvironment.dist.isClient()) {
                LiveClient.replayStartupEvents(capture, containers, warnings);
                lap("client events");
            }

            openConfigs(server);
            lap("configs");
            final boolean client = FMLEnvironment.dist.isClient();
            stage(ModLoadingStage.COMMON_SETUP, FMLCommonSetupEvent::new);
            if (client) {
                stage(ModLoadingStage.SIDED_SETUP, FMLClientSetupEvent::new);
            } else {
                stage(ModLoadingStage.SIDED_SETUP, FMLDedicatedServerSetupEvent::new);
            }
            if (client) {
                LiveClient.addRenderersNow();
                lap("renderers");
            }
            stage(ModLoadingStage.ENQUEUE_IMC, InterModEnqueueEvent::new);
            stage(ModLoadingStage.PROCESS_IMC, InterModProcessEvent::new);
            stage(ModLoadingStage.COMPLETE, FMLLoadCompleteEvent::new);
            for (final ModContainer container : containers) {
                Access.set(STAGE, container, ModLoadingStage.DONE);
            }
            LivePermissions.added(capture, warnings);
            worldListeners = LiveWorldEvents.capture(capture);
            joinHooks = LiveMixins.joinHooks(file);
            lap("permissions");
            LiveCapabilities.attach(capture, server, warnings);
            lap("capabilities");
            reportUnreplayed(capture);
            LiveMixins.keep(file);
            loaded = capture;
        } catch (final Throwable t) {
            if (addedToModList) {
                removeFromModList();
            }
            LiveMixins.undo(file);
            for (final ModContainer container : containers) {
                if (container instanceof net.minecraftforge.fml.javafmlmod.FMLModContainer fml) {
                    try {
                        fml.getModBusGroup().dispose();
                    } catch (final RuntimeException e) {
                        LiveForgeMods.LOGGER.debug("Could not dispose the event bus group of {}", container.getModId(), e);
                    }
                }
            }
            if (listening != null && modLayer != null) {
                try {
                    final int removed = listening.removeAdded(GameLayer.modules(modLayer));
                    if (removed > 0) {
                        LiveForgeMods.LOGGER.info("Removed {} event listeners of the mod that failed to load", removed);
                    }
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Could not remove the event listeners of the mod that failed to load", e);
                }
            }
            if (modLayer != null && FMLEnvironment.dist.isClient()) {
                try {
                    final int removed = LiveClient.removeReloadListeners(modLayer);
                    if (removed > 0) {
                        LiveForgeMods.LOGGER.info("Removed {} resource reload listeners of the mod that failed to load", removed);
                    }
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Could not remove the resource reload listeners of the mod that failed to load", e);
                }
            }
            try {
                emptyCreativeTabs(registries != null ? registries.addedEntries() : added);
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.error("Could not empty the creative tabs of the mod that failed to load", e);
            }
            throw t;
        } finally {
            if (registries != null) {
                try {
                    registries.close();
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Could not lock the registries again", e);
                }
            }
            Access.setBoolean(NETWORK_LOCK, null, networkWasLocked);
            if (FMLEnvironment.dist.isClient()) {
                LiveClient.setModLoading(modLoadingBefore);
            }
            thread.setContextClassLoader(previousLoader);
        }
    }

    private static final class ComponentLookup {
        private final @Nullable MinecraftServer server;
        private boolean done;
        private net.minecraft.core.HolderLookup.@Nullable Provider lookup;

        ComponentLookup(final @Nullable MinecraftServer server) {
            this.server = server;
        }

        net.minecraft.core.HolderLookup.@Nullable Provider get() {
            if (!done) {
                done = true;
                lookup = find();
            }
            return lookup;
        }

        private net.minecraft.core.HolderLookup.@Nullable Provider find() {
            if (server != null) {
                return server.registryAccess();
            }
            if (!FMLEnvironment.dist.isClient()) {
                return null;
            }
            final net.minecraft.core.HolderLookup.@Nullable Provider world = LiveClient.registryAccess();
            if (world != null) {
                return world;
            }
            try {
                return net.minecraft.data.registries.VanillaRegistries.createWorldLookup();
            } catch (final RuntimeException | LinkageError e) {
                LiveForgeMods.LOGGER.warn("Could not build the game's registries for the new entries' components", e);
                return null;
            }
        }
    }

    private void buildContainers(final ModuleLayer layer) {
        for (final ModFile mod : file.mods) {
            final Map<String, IModInfo> infos = new LinkedHashMap<>();
            for (final IModInfo info : mod.getModInfos()) {
                infos.put(info.getModId(), info);
            }
            final ModFileScanData scan = mod.getScanResult();
            for (final Map.Entry<String, ? extends IModLanguageProvider.IModLanguageLoader> target : scan.getTargets().entrySet()) {
                final IModInfo info = infos.remove(target.getKey());
                if (info == null) {
                    throw new LiveLoadException(mod.getFileName() + " has a mod class for '" + target.getKey()
                            + "' that its mods.toml doesn't declare");
                }
                final ModContainer container = target.getValue().loadMod(info, scan, layer);
                containers.add(container);
            }
            if (!infos.isEmpty()) {
                throw new LiveLoadException(mod.getFileName() + " declares " + infos.keySet() + " but has no @Mod class for it");
            }
        }
        final Map<String, ModContainer> byId = new HashMap<>();
        containers.forEach(container -> byId.put(container.getModId(), container));
        for (final ModContainer container : containers) {
            for (final IModInfo.ModVersion dependency : container.getModInfo().getDependencies()) {
                final ModContainer target = byId.get(dependency.getModId());
                if (target == null) {
                    continue;
                }
                switch (dependency.getOrdering()) {
                    case AFTER -> Access.<Set<ModContainer>>get(DEPENDENCIES, container).add(target);
                    case BEFORE -> Access.<Set<ModContainer>>get(DEPENDENCIES, target).add(container);
                    default -> { }
                }
            }
        }
        final Map<ModContainer, Set<ModContainer>> after = new java.util.IdentityHashMap<>();
        for (final ModContainer container : containers) {
            for (final IModInfo.ModVersion dependency : container.getModInfo().getDependencies()) {
                final ModContainer target = byId.get(dependency.getModId());
                if (target == null || target == container) {
                    continue;
                }
                if (dependency.getOrdering() == IModInfo.Ordering.BEFORE) {
                    after.computeIfAbsent(target, key -> new java.util.HashSet<>()).add(container);
                } else {
                    after.computeIfAbsent(container, key -> new java.util.HashSet<>()).add(target);
                }
            }
        }
        final List<ModContainer> remaining = new ArrayList<>(containers);
        containers.clear();
        while (!remaining.isEmpty()) {
            ModContainer next = remaining.getFirst();
            for (final ModContainer candidate : remaining) {
                if (containers.containsAll(after.getOrDefault(candidate, Set.of()))) {
                    next = candidate;
                    break;
                }
            }
            remaining.remove(next);
            containers.add(next);
        }
    }

    private void stage(final ModLoadingStage stage, final BiFunction<ModContainer, ModLoadingStage, ? extends IModBusEvent> event) {
        final Runnable dispatch = () -> {
            for (final ModContainer container : containers) {
                heartbeat();
                Access.set(STAGE, container, stage);
                withActive(container, () -> {
                    final Map<ModLoadingStage, Runnable> activities = Access.get(ACTIVITY_MAP, container);
                    final Runnable activity = activities.get(stage);
                    if (activity != null) {
                        activity.run();
                    }
                    Access.invoke(ACCEPT_EVENT, container, event.apply(container, stage));
                });
            }
        };
        if (stage != ModLoadingStage.CONSTRUCT && FMLEnvironment.dist.isClient()) {
            aside(dispatch);
        } else {
            dispatch.run();
        }
        final String name = stage.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        lap(name);
        runDeferredWork(stage);
        lap(name + " work");
    }

    void lap(final String phase) {
        heartbeat();
        final long now = System.nanoTime();
        final long millis = java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(now - phaseStart);
        phaseStart = now;
        if (millis >= 5) {
            if (!phases.isEmpty()) {
                phases.append(", ");
            }
            phases.append(phase).append(' ').append(millis);
        }
    }

    String phases() {
        return phases.toString();
    }

    private void heartbeat() {
        if (FMLEnvironment.dist.isClient() && Thread.currentThread() == gameThread) {
            WindowHeartbeat.beat();
        }
    }

    private static void aside(final Runnable work) {
        final ClassLoader loader = Thread.currentThread().getContextClassLoader();
        final CompletableFuture<Void> done = new CompletableFuture<>();
        final Thread worker = new Thread(() -> {
            Thread.currentThread().setContextClassLoader(loader);
            try {
                work.run();
                done.complete(null);
            } catch (final Throwable t) {
                done.completeExceptionally(t);
            }
        }, "Afterburner live mod setup");
        worker.setDaemon(true);
        worker.start();
        try {
            LiveNetwork.await(done);
        } catch (final java.util.concurrent.ExecutionException e) {
            final Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(cause);
        }
    }

    private void runDeferredWork(final ModLoadingStage stage) {
        final ConcurrentLinkedDeque<Object> tasks = Access.get(QUEUE_TASKS, stage.getDeferredWorkQueue());
        final Set<ModContainer> loading = Collections.newSetFromMap(new IdentityHashMap<>());
        loading.addAll(containers);
        final List<Object> mine = new ArrayList<>();
        for (final Object task : tasks) {
            if (loading.contains(Access.<ModContainer>get(task, TASK_INFO, "owner"))) {
                mine.add(task);
            }
        }
        for (final Object task : mine) {
            heartbeat();
            tasks.removeIf(other -> other == task);
            final ModContainer container = Access.get(task, TASK_INFO, "owner");
            final Runnable work = Access.get(task, TASK_INFO, "task");
            final CompletableFuture<?> future = Access.get(task, TASK_INFO, "future");
            if (work != null) {
                withActive(container, work);
            }
            if (future != null && future.isCompletedExceptionally()) {
                try {
                    future.join();
                } catch (final RuntimeException e) {
                    throw new LiveLoadException(container.getModId() + " failed in its " + stage + " work: "
                            + rootMessage(e), e.getCause() == null ? e : e.getCause());
                }
            }
        }
    }

    private static void withActive(final ModContainer container, final Runnable action) {
        Access.invoke(SET_ACTIVE, ModLoadingContext.get(), container);
        try {
            action.run();
        } finally {
            Access.invoke(SET_ACTIVE, ModLoadingContext.get(), (Object) null);
        }
    }

    private void createRegistries(final ListenerCapture capture) {
        capture.fireForAdded(NewRegistryEvent.BUS, () -> {
            final NewRegistryEvent event = NewRegistryEvent.BUS.fire(new NewRegistryEvent());
            final List<?> registries = Access.get(event, NewRegistryEvent.class, "registries");
            if (!registries.isEmpty()) {
                Access.invoke(Access.method(NewRegistryEvent.class, "fill"), event);
            }
        });
        if (capture.hasAdded(DataPackRegistryEvent.NewRegistry.BUS)) {
            capture.fireForAdded(DataPackRegistryEvent.NewRegistry.BUS, () -> {
                final DataPackRegistryEvent.NewRegistry event = DataPackRegistryEvent.NewRegistry.BUS.fire(new DataPackRegistryEvent.NewRegistry());
                Access.invoke(Access.method(DataPackRegistryEvent.NewRegistry.class, "process"), event);
            });
            warnings.add("Adds data-driven registries; a world picks those up when it is opened again");
        }
    }

    private void injectCapabilities() {
        final Type autoRegister = Type.getType(AutoRegisterCapability.class);
        final Method get = Access.method(net.minecraftforge.common.capabilities.CapabilityManager.class, "get",
                String.class, Identifier.class, boolean.class);
        for (final ModFile mod : file.mods) {
            for (final ModFileScanData.AnnotationData annotation : mod.getScanResult().getAnnotations()) {
                if (autoRegister.equals(annotation.annotationType())) {
                    Access.invoke(get, null, annotation.clazz().getInternalName(), null, true);
                }
            }
        }
    }

    void holdWorldTicks() {
        if (loaded != null && heldTicks == null) {
            heldTicks = loaded.holdWorldTicks();
        }
    }

    void replayClientJoin() {
        final ListenerCapture capture = loaded;
        if (capture == null) {
            return;
        }
        try {
            LiveClient.replayJoin(capture, joinHooks, warnings);
        } catch (final Throwable t) {
            LiveForgeMods.LOGGER.warn("{}: replaying the world join it missed failed", file.displayName(), t);
            warnings.add("Replaying the world join it missed failed: " + rootMessage(t));
        }
    }

    void releaseWorldTicks() {
        final ListenerCapture.Held held = heldTicks;
        if (held != null) {
            held.release();
        }
    }

    private static void replayCommonStartupEvents(final ListenerCapture capture) {
        capture.fireForAdded(List.of(EntityAttributeCreationEvent.BUS, EntityAttributeModificationEvent.BUS),
                ForgeHooks::modifyAttributes);
        capture.fireForAdded(SpawnPlacementRegisterEvent.BUS, SpawnPlacements::fireSpawnPlacementEvent);
    }

    private static void emptyCreativeTabs(final Map<Identifier, List<Identifier>> added) {
        final List<Identifier> tabs = added.get(Registries.CREATIVE_MODE_TAB.identifier());
        if (tabs == null) {
            return;
        }
        for (final Identifier name : tabs) {
            final net.minecraft.world.item.CreativeModeTab tab = net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getValue(name);
            if (tab != null) {
                Access.set(tab, net.minecraft.world.item.CreativeModeTab.class, "displayItemsGenerator",
                        (net.minecraft.world.item.CreativeModeTab.DisplayItemsGenerator) (parameters, output) -> { });
                LiveForgeMods.LOGGER.info("Emptied creative tab {} of the mod that failed to load", name);
            }
        }
    }

    private static void sortCreativeTabs() {
        final List<?> defaults = Access.get(null, CreativeModeTabRegistry.class, "DEFAULT_TABS");
        defaults.clear();
        CreativeModeTabRegistry.sortTabs();
    }

    private void openConfigs(final @Nullable MinecraftServer server) {
        final Path configDir = FMLPaths.CONFIGDIR.get();
        for (final ModContainer container : containers) {
            final Map<ModConfig.Type, ModConfig> configs = Access.get(CONFIGS, container);
            for (final ModConfig config : configs.values()) {
                try {
                    switch (config.getType()) {
                        case CLIENT -> {
                            if (FMLEnvironment.dist.isClient()) {
                                Access.invoke(OPEN_CONFIG, null, config, configDir);
                            }
                        }
                        case COMMON -> Access.invoke(OPEN_CONFIG, null, config, configDir);
                        case SERVER -> {
                            if (server != null) {
                                final Path serverConfig = server.getWorldPath(new LevelResource("serverconfig"));
                                Files.createDirectories(serverConfig);
                                Access.invoke(OPEN_CONFIG, null, config, serverConfig);
                            }
                        }
                        default -> { }
                    }
                } catch (final Exception e) {
                    throw new LiveLoadException("Could not load config " + config.getFileName() + ": " + rootMessage(e), e);
                }
            }
        }
    }

    private void addToModList() {
        final List<ModContainer> mods = new ArrayList<>(Access.<List<ModContainer>>get(null, ModList.class, "mods"));
        final List<ModContainer> sorted = new ArrayList<>(Access.<List<ModContainer>>get(null, ModList.class, "sortedContainers"));
        final Map<String, ModContainer> indexed = new HashMap<>(Access.<Map<String, ModContainer>>get(null, ModList.class, "indexedMods"));
        mods.addAll(containers);
        sorted.addAll(containers);
        containers.forEach(container -> indexed.put(container.getModId(), container));
        Access.set(null, ModList.class, "mods", List.copyOf(mods));
        Access.set(null, ModList.class, "sortedContainers", List.copyOf(sorted));
        Access.set(null, ModList.class, "indexedMods", Map.copyOf(indexed));

        final List<IModFileInfo> files = new ArrayList<>(ModList.getModFiles());
        final List<IModInfo> infos = new ArrayList<>(ModList.getMods());
        final Map<String, IModFileInfo> byId = new HashMap<>(Access.<Map<String, IModFileInfo>>get(null, ModList.class, "FILE_BY_ID"));
        for (final ModFile mod : file.mods) {
            files.add(mod.getModFileInfo());
            for (final IModInfo info : mod.getModInfos()) {
                infos.add(info);
                byId.put(info.getModId(), mod.getModFileInfo());
            }
        }
        Access.set(null, ModList.class, "MOD_FILES", List.copyOf(files));
        Access.set(null, ModList.class, "SORTED_LIST", List.copyOf(infos));
        Access.set(null, ModList.class, "FILE_BY_ID", Map.copyOf(byId));
        setScanData(true);
        addToLoadingModList();
        addedToModList = true;
        refreshConstants();
    }

    private void setScanData(final boolean add) {
        try {
            final Class<?> holder = Class.forName(ModList.class.getName() + "$1LazyInit", true, ModList.class.getClassLoader());
            final Set<ModFileScanData> ours = Collections.newSetFromMap(new IdentityHashMap<>());
            for (final ModFile mod : file.mods) {
                if (mod.getScanResult() != null) {
                    ours.add(mod.getScanResult());
                }
            }
            final List<ModFileScanData> data = new ArrayList<>(Access.<List<ModFileScanData>>get(null, holder, "MOD_FILE_SCAN_DATA"));
            data.removeIf(ours::contains);
            if (add) {
                data.addAll(ours);
            }
            Access.set(null, holder, "MOD_FILE_SCAN_DATA", List.copyOf(data));
        } catch (final ClassNotFoundException | RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.debug("Could not update the mod scan data", e);
        }
    }

    private void rescanLibraries() {
        final Set<String> adding = new java.util.HashSet<>(file.modIds());
        final Set<String> libraries = new java.util.LinkedHashSet<>();
        for (final ModFile mod : file.mods) {
            for (final IModInfo info : mod.getModInfos()) {
                for (final IModInfo.ModVersion dependency : info.getDependencies()) {
                    final String id = dependency.getModId();
                    if (!adding.contains(id) && !id.equals("forge") && !id.equals("minecraft") && ModList.isLoaded(id)) {
                        libraries.add(id);
                    }
                }
            }
        }
        for (final String id : libraries) {
            final IModFileInfo info = ModList.getModFileById(id);
            if (info == null) {
                continue;
            }
            for (final String[] method : LiveCompanions.scanDataReaders(info.getFile().getFilePath())) {
                final String className = method[0].replace('/', '.');
                if (!GameLayer.isClassLoaded(className)) {
                    continue;
                }
                try {
                    final Method reader = Class.forName(className, false, GameLayer.gameClassLoader()).getDeclaredMethod(method[1]);
                    Access.open(reader);
                    reader.invoke(null);
                    LiveForgeMods.LOGGER.info("{} read the mods' annotations again ({}.{})", id, className, method[1]);
                } catch (final ReflectiveOperationException | RuntimeException | LinkageError e) {
                    warnings.add(id + " could not read the new mods' annotations: " + rootMessage(e));
                }
            }
        }
    }

    private void refreshConstants() {
        try {
            final Instrumentation instrumentation = LiveInstrumentation.get();
            instrumentation.retransformClasses(ModList.class, Class.forName("net.minecraftforge.fml.loading.LoadingModListImpl"),
                    Class.forName("net.minecraftforge.fml.loading.LoadingModList"));
        } catch (final ReflectiveOperationException | UnmodifiableClassException | RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.debug("Could not refresh the compiled mod list lookups", e);
        }
    }

    private void addToLoadingModList() {
        final Set<Object> fileInfos = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Object> modInfos = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final ModFile mod : file.mods) {
            fileInfos.add(mod.getModFileInfo());
            modInfos.addAll(mod.getModInfos());
        }
        replaceLoadingModList(fileInfos, modInfos, true);
    }

    private void replaceLoadingModList(final Set<Object> fileInfos, final Set<Object> modInfos, final boolean add) {
        try {
            final Class<?> impl = Class.forName("net.minecraftforge.fml.loading.LoadingModListImpl");
            final Object current = Access.invoke(Access.method(impl, "get"), null);
            final List<Object> files = new ArrayList<>(Access.<List<Object>>invoke(Access.method(impl, "getModFiles"), current));
            final List<Object> infos = new ArrayList<>(Access.<List<Object>>invoke(Access.method(impl, "getMods"), current));
            final Map<String, Object> byId = new HashMap<>(Access.<Map<String, Object>>invoke(Access.method(impl, "fileById"), current));
            files.removeIf(fileInfos::contains);
            infos.removeIf(modInfos::contains);
            byId.values().removeIf(fileInfos::contains);
            if (add) {
                for (final ModFile mod : file.mods) {
                    files.add(mod.getModFileInfo());
                    for (final IModInfo info : mod.getModInfos()) {
                        infos.add(info);
                        byId.put(info.getModId(), mod.getModFileInfo());
                    }
                }
            }
            final Object errors = Access.invoke(Access.method(impl, "getErrors"), current);
            final Object broken = Access.invoke(Access.method(impl, "getBrokenFiles"), current);
            @SuppressWarnings({"unchecked", "rawtypes"})
            final java.lang.reflect.Constructor<Object> constructor = Access.constructor((Class) impl, List.class, List.class, Map.class,
                    ArrayList.class, ArrayList.class);
            final Object updated = Access.construct(constructor, List.copyOf(files), List.copyOf(infos), Map.copyOf(byId), errors, broken);
            Access.set(null, Class.forName("net.minecraftforge.fml.loading.LoadingModListImpl$1LazyInit"), "INSTANCE", updated);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not update FML's loading mod list for {}; a mod that looks itself up there may fail",
                    file.displayName(), e);
        }
    }

    private void removeFromModList() {
        final Set<Object> fileInfos = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<Object> modInfos = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final ModFile mod : file.mods) {
            fileInfos.add(mod.getModFileInfo());
            modInfos.addAll(mod.getModInfos());
        }
        Access.set(null, ModList.class, "MOD_FILES", ModList.getModFiles().stream().filter(info -> !fileInfos.contains(info)).toList());
        Access.set(null, ModList.class, "SORTED_LIST", ModList.getMods().stream().filter(info -> !modInfos.contains(info)).toList());
        final Map<String, IModFileInfo> byId = new HashMap<>(Access.<Map<String, IModFileInfo>>get(null, ModList.class, "FILE_BY_ID"));
        byId.values().removeIf(fileInfos::contains);
        Access.set(null, ModList.class, "FILE_BY_ID", Map.copyOf(byId));
        replaceLoadingModList(fileInfos, modInfos, false);
        setScanData(false);
        refreshConstants();

        final Collection<String> ids = containers.stream().map(ModContainer::getModId).toList();
        final List<ModContainer> mods = new ArrayList<>(Access.<List<ModContainer>>get(null, ModList.class, "mods"));
        final List<ModContainer> sorted = new ArrayList<>(Access.<List<ModContainer>>get(null, ModList.class, "sortedContainers"));
        final Map<String, ModContainer> indexed = new HashMap<>(Access.<Map<String, ModContainer>>get(null, ModList.class, "indexedMods"));
        mods.removeAll(containers);
        sorted.removeAll(containers);
        ids.forEach(indexed::remove);
        Access.set(null, ModList.class, "mods", List.copyOf(mods));
        Access.set(null, ModList.class, "sortedContainers", List.copyOf(sorted));
        Access.set(null, ModList.class, "indexedMods", Map.copyOf(indexed));
    }

    private void reportUnreplayed(final ListenerCapture capture) {
        for (final Map.Entry<String, EventBus<?>> entry : capture.busesWithAdditions().entrySet()) {
            final String name = entry.getKey();
            if (HANDLED_EVENTS.contains(name) || name.startsWith("net.minecraftforge.fml.event.lifecycle")) {
                continue;
            }
            if (ListenerCapture.isSelfDestructing(entry.getValue())) {
                warnings.add("Listens to the start-up event " + name.substring(name.lastIndexOf('.') + 1)
                        + ", which is not fired again for mods loaded later");
            }
        }
    }

    static String rootMessage(final Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        final String message = root.getMessage();
        return root.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    private static Class<?> taskInfoClass() {
        try {
            return Class.forName("net.minecraftforge.fml.DeferredWorkQueue$TaskInfo");
        } catch (final ClassNotFoundException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
