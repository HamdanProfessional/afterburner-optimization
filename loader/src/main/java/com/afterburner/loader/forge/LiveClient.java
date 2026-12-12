package com.afterburner.loader.forge;

import com.google.common.collect.BiMap;
import com.google.common.collect.HashBiMap;
import com.google.common.collect.ImmutableBiMap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.ColorResolverManager;
import net.minecraftforge.client.EntitySpectatorShaderManager;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.ItemDecoratorHandler;
import net.minecraftforge.client.NamedRenderTypeManager;
import net.minecraftforge.client.PresetEditorManager;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ForgeEventFactoryClient;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterEntitySpectatorShadersEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterNamedRenderTypesEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RegisterPresetEditorsEvent;
import net.minecraftforge.client.event.RegisterTextureAtlasSpriteLoadersEvent;
import net.minecraftforge.client.gui.ClientTooltipComponentManager;
import net.minecraftforge.client.gui.overlay.ForgeLayer;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.client.textures.TextureAtlasSpriteLoaderManager;
import net.minecraftforge.eventbus.api.bus.EventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.unsafe.UnsafeHacks;
import org.jspecify.annotations.Nullable;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

final class LiveClient {
    private LiveClient() {
    }

    static void replayStartupEvents(final ListenerCapture capture, final List<ModContainer> containers, final List<String> warnings) {
        final Minecraft minecraft = Minecraft.getInstance();

        capture.fireForAdded(RegisterClientReloadListenersEvent.BUS, () -> RegisterClientReloadListenersEvent.BUS.post(
                new RegisterClientReloadListenersEvent((ReloadableResourceManager) minecraft.getResourceManager())));
        capture.fireForAdded(net.minecraftforge.event.AddPackFindersEvent.BUS, () -> net.minecraftforge.event.AddPackFindersEvent.BUS.post(
                new net.minecraftforge.event.AddPackFindersEvent(net.minecraft.server.packs.PackType.CLIENT_RESOURCES, LivePacks::addClientSource)));
        final Map<ModelLayerLocation, Supplier<LayerDefinition>> layers = Access.get(null, ForgeHooksClient.class, "layerDefinitions");
        final Set<ModelLayerLocation> layersBefore = new HashSet<>(layers.keySet());
        final Map<EntityType<?>, EntityRendererProvider<?>> providers = Access.get(null, EntityRenderers.class, "PROVIDERS");
        final Set<EntityType<?>> renderersBefore = new HashSet<>(providers.keySet());
        capture.fireForAdded(EntityRenderersEvent.RegisterLayerDefinitions.BUS,
                () -> EntityRenderersEvent.RegisterLayerDefinitions.BUS.post(new EntityRenderersEvent.RegisterLayerDefinitions()));
        capture.fireForAdded(EntityRenderersEvent.RegisterRenderers.BUS,
                () -> EntityRenderersEvent.RegisterRenderers.BUS.post(new EntityRenderersEvent.RegisterRenderers()));
        addModelsNow(layers, layersBefore, providers, renderersBefore);

        merge(capture, RegisterClientTooltipComponentFactoriesEvent.BUS, ClientTooltipComponentManager.class, "FACTORIES");
        merge(capture, RegisterEntitySpectatorShadersEvent.BUS, EntitySpectatorShaderManager.class, "SHADERS");
        merge(capture, RegisterNamedRenderTypesEvent.BUS, NamedRenderTypeManager.class, "RENDER_TYPES");
        merge(capture, RegisterItemDecorationsEvent.BUS, ItemDecoratorHandler.class, "DECORATOR_LOOKUP");
        merge(capture, RegisterTextureAtlasSpriteLoadersEvent.BUS, TextureAtlasSpriteLoaderManager.class, "LOADERS");
        registerPresetEditors(containers);
        if (merge(capture, RegisterColorHandlersEvent.ColorResolvers.BUS, ColorResolverManager.class, "colorResolvers")
                && minecraft.level != null) {
            warnings.add("Adds color resolvers; they apply to worlds opened from now on");
        }

        if (capture.fireForAdded(RegisterKeyMappingsEvent.BUS, () -> ForgeHooksClient.onRegisterKeyMappings(minecraft.options))) {
            minecraft.options.load(true);
            KeyMapping.resetMapping();
        }
        capture.fireForAdded(RegisterColorHandlersEvent.Block.BUS, () -> ForgeHooksClient.onBlockColorsInit(minecraft.getBlockColors()));
        final ParticleResources particles = Access.get(minecraft.particleEngine, ParticleEngine.class, "resourceManager");
        capture.fireForAdded(RegisterParticleProvidersEvent.BUS, () -> ForgeHooksClient.onRegisterParticleProviders(particles));
        replayGuiLayers(capture, warnings);
    }

    private static void replayGuiLayers(final ListenerCapture capture, final List<String> warnings) {
        capture.fireForAdded(AddGuiOverlayLayersEvent.BUS, () -> {
            final ForgeLayeredDraw root = Access.get(null, ForgeLayeredDraw.class, "instance");
            final List<Identifier> order = Access.get(root, ForgeLayeredDraw.class, "order");
            final List<Identifier> names = bakedNames(root);
            if (names == null || !order.isEmpty()) {
                warnings.add("Adds HUD layers, which could not be added to the running game");
                return;
            }
            final Map<ForgeLayeredDraw, List<ForgeLayer>> before = new IdentityHashMap<>();
            collectBaked(root, before);
            order.addAll(names);
            try {
                ForgeEventFactoryClient.onComputeLayerOrder(root);
                for (final ForgeLayeredDraw draw : before.keySet()) {
                    Access.<List<ForgeLayer>>get(draw, ForgeLayeredDraw.class, "bakedLayers").clear();
                }
                Access.invoke(Access.method(ForgeLayeredDraw.class, "resolveNested"), root);
                final Map<ForgeLayeredDraw, List<ForgeLayer>> after = new IdentityHashMap<>();
                collectBaked(root, after);
                LiveForgeMods.LOGGER.info("HUD layers of a live-loaded mod added: {} before, {} now",
                        before.values().stream().mapToInt(List::size).sum(), after.values().stream().mapToInt(List::size).sum());
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("Could not add a live-loaded mod's HUD layers", e);
                warnings.add("Adds HUD layers, which could not be added to the running game: " + LiveModLoad.rootMessage(e));
                for (final Map.Entry<ForgeLayeredDraw, List<ForgeLayer>> entry : before.entrySet()) {
                    final List<ForgeLayer> baked = Access.get(entry.getKey(), ForgeLayeredDraw.class, "bakedLayers");
                    baked.clear();
                    baked.addAll(entry.getValue());
                }
            } finally {
                order.clear();
            }
        });
    }

    private static @Nullable List<Identifier> bakedNames(final ForgeLayeredDraw draw) {
        final Map<Identifier, ForgeLayer> named = Access.get(draw, ForgeLayeredDraw.class, "namedLayers");
        final Map<Identifier, ?> stacks = Access.get(draw, ForgeLayeredDraw.class, "subLayerStacks");
        final Map<Object, Identifier> byLayer = new IdentityHashMap<>();
        named.forEach((name, layer) -> byLayer.put(layer, name));
        stacks.forEach((name, entry) -> byLayer.put(entry, name));
        final List<Identifier> names = new ArrayList<>();
        for (final ForgeLayer layer : Access.<List<ForgeLayer>>get(draw, ForgeLayeredDraw.class, "bakedLayers")) {
            Identifier name = byLayer.get(layer);
            if (name == null) {
                final Object entry = capturedEntry(layer);
                name = entry == null ? null : byLayer.get(entry);
            }
            if (name == null) {
                return null;
            }
            names.add(name);
        }
        return names;
    }

    private static @Nullable Object capturedEntry(final Object lambda) {
        for (final Field field : lambda.getClass().getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) && Map.Entry.class.isAssignableFrom(field.getType())) {
                UnsafeHacks.setAccessible(field);
                return Access.get(field, lambda);
            }
        }
        return null;
    }

    private static void collectBaked(final ForgeLayeredDraw draw, final Map<ForgeLayeredDraw, List<ForgeLayer>> into) {
        if (into.put(draw, List.copyOf(Access.<List<ForgeLayer>>get(draw, ForgeLayeredDraw.class, "bakedLayers"))) != null) {
            return;
        }
        final Map<Identifier, Map.Entry<ForgeLayeredDraw, ?>> stacks = Access.get(draw, ForgeLayeredDraw.class, "subLayerStacks");
        for (final Map.Entry<ForgeLayeredDraw, ?> stack : stacks.values()) {
            collectBaked(stack.getKey(), into);
        }
    }

    private static void registerPresetEditors(final List<ModContainer> containers) {
        final Map<ResourceKey<WorldPreset>, PresetEditor> gathered = new LinkedHashMap<>();
        final RegisterPresetEditorsEvent event = new RegisterPresetEditorsEvent(gathered);
        for (final ModContainer container : containers) {
            if (container.getModBusGroup() != null) {
                RegisterPresetEditorsEvent.getBus(container.getModBusGroup()).post(event);
            }
        }
        if (!gathered.isEmpty()) {
            final Field field = Access.field(PresetEditorManager.class, "editors");
            Access.set(field, null, combine(Access.get(field, null), gathered));
        }
    }

    private static boolean merge(final ListenerCapture capture, final EventBus<?> bus, final Class<?> owner, final String table) {
        final Field field = Access.field(owner, table);
        final Object before = Access.get(field, null);
        final boolean ran = capture.fireForAdded(bus, () -> Access.invoke(Access.method(owner, "init"), null));
        if (ran) {
            Access.set(field, null, combine(before, Access.get(field, null)));
        }
        return ran;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object combine(final Object before, final Object after) {
        if (after instanceof BiMap<?, ?> fresh) {
            final BiMap merged = HashBiMap.create();
            if (before instanceof Map<?, ?> old) {
                merged.putAll(old);
            }
            fresh.forEach((key, value) -> merged.forcePut(key, value));
            return ImmutableBiMap.copyOf(merged);
        }
        if (after instanceof Map<?, ?> fresh) {
            final Map merged = new LinkedHashMap();
            if (before instanceof Map<?, ?> old) {
                merged.putAll(old);
            }
            merged.putAll(fresh);
            return ImmutableMap.copyOf(merged);
        }
        if (after instanceof List<?> fresh) {
            final LinkedHashSet merged = new LinkedHashSet();
            if (before instanceof List<?> old) {
                merged.addAll(old);
            }
            merged.addAll(fresh);
            return ImmutableList.copyOf(merged);
        }
        return after;
    }

    private static final Overlay QUIET = new Overlay() {
        @Override
        public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
        }

        @Override
        public boolean isPausing() {
            return false;
        }
    };

    static void quietHotContent(final boolean on) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (on) {
            minecraft.gui.setOverlay(QUIET);
            java.util.concurrent.CompletableFuture.delayedExecutor(60, java.util.concurrent.TimeUnit.SECONDS)
                    .execute(() -> execute(() -> quietHotContent(false)));
        } else if (minecraft.gui.overlay() == QUIET) {
            minecraft.gui.setOverlay(null);
        }
    }

    static CompletableFuture<Void> reloadResources(final List<String> packIds) {
        LegacyMods.loadsApplied();
        final Minecraft minecraft = Minecraft.getInstance();
        final PackRepository repository = minecraft.getResourcePackRepository();
        LivePacks.ensureSource(repository, false);
        repository.reload();
        final List<String> missing = new ArrayList<>();
        for (final String id : packIds) {
            if (!repository.getAvailableIds().contains(id)) {
                missing.add(id);
            } else if (!repository.getSelectedIds().contains(id)) {
                repository.addPack(id);
            }
        }
        if (!missing.isEmpty()) {
            LiveForgeMods.LOGGER.warn("No client resource pack for {}", missing);
        }
        final boolean covered = LiveLoadingOverlay.release();
        final CompletableFuture<Void> reload = minecraft.reloadResourcePacks();
        if (covered) {
            LiveLoadingOverlay.coverAtOnce();
        }
        return reload;
    }

    static void showLoading(final String name) {
        final CompletableFuture<Void> covered = new CompletableFuture<>();
        execute(() -> {
            try {
                LiveLoadingOverlay.show(name).whenComplete((ignored, error) -> covered.complete(null));
            } catch (final RuntimeException | LinkageError e) {
                LiveForgeMods.LOGGER.debug("Could not show the loading screen", e);
                covered.complete(null);
            }
        });
        try {
            covered.get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (final java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
        }
    }

    static void hideLoading() {
        execute(LiveLoadingOverlay::hide);
    }

    static void announceChannels() {
        final var connection = Minecraft.getInstance().getConnection();
        if (connection != null) {
            net.minecraftforge.network.ChannelListManager.addChannels(connection.getConnection());
        }
    }

    static void invalidateCreativeTabs() {
        try {
            Access.set(null, net.minecraft.world.item.CreativeModeTabs.class, "CACHED_PARAMETERS", null);
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.debug("Could not invalidate the creative tab cache", e);
        }
    }

    static void addRenderersNow() {
        final Map<ModelLayerLocation, Supplier<LayerDefinition>> layers = Access.get(null, ForgeHooksClient.class, "layerDefinitions");
        final Map<EntityType<?>, EntityRendererProvider<?>> providers = Access.get(null, EntityRenderers.class, "PROVIDERS");
        addModelsNow(layers, Set.of(), providers, Set.of());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addModelsNow(final Map<ModelLayerLocation, Supplier<LayerDefinition>> layers, final Set<ModelLayerLocation> layersBefore,
            final Map<EntityType<?>, EntityRendererProvider<?>> providers, final Set<EntityType<?>> renderersBefore) {
        final Minecraft minecraft = Minecraft.getInstance();
        try {
            final ModelManager models = minecraft.getModelManager();
            final EntityModelSet current = models.entityModels().get();
            final Map<ModelLayerLocation, LayerDefinition> roots = new HashMap<>(Access.<Map<ModelLayerLocation, LayerDefinition>>get(current,
                    EntityModelSet.class, "roots"));
            int added = 0;
            for (final Map.Entry<ModelLayerLocation, Supplier<LayerDefinition>> layer : layers.entrySet()) {
                if (!layersBefore.contains(layer.getKey()) && !roots.containsKey(layer.getKey())) {
                    try {
                        roots.put(layer.getKey(), layer.getValue().get());
                        added++;
                    } catch (final RuntimeException | LinkageError e) {
                        LiveForgeMods.LOGGER.debug("Could not create the model layer {} yet", layer.getKey(), e);
                    }
                }
            }
            if (added > 0) {
                Access.set(models, ModelManager.class, "entityModelSet", new EntityModelSet(roots));
            }
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not add the new model layers before the resource reload", e);
        }
        try {
            final EntityRenderDispatcher dispatcher = minecraft.getEntityRenderDispatcher();
            EntityRendererProvider.Context context = null;
            final Map<EntityType<?>, EntityRenderer<?, ?>> renderers = new HashMap<>(dispatcher.renderers);
            for (final Map.Entry<EntityType<?>, EntityRendererProvider<?>> provider : providers.entrySet()) {
                if (renderersBefore.contains(provider.getKey()) || renderers.containsKey(provider.getKey())) {
                    continue;
                }
                if (context == null) {
                    context = new EntityRendererProvider.Context(dispatcher,
                            Access.get(dispatcher, EntityRenderDispatcher.class, "blockModelResolver"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "itemModelResolver"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "mapRenderer"),
                            minecraft.getResourceManager(), minecraft.getEntityModels(),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "equipmentAssets"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "atlasManager"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "font"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "playerSkinRenderCache"),
                            Access.get(dispatcher, EntityRenderDispatcher.class, "palettedTextures"));
                }
                try {
                    renderers.put(provider.getKey(), ((EntityRendererProvider) provider.getValue()).create(context));
                } catch (final RuntimeException | LinkageError e) {
                    LiveForgeMods.LOGGER.debug("Could not create the renderer of {} before the resource reload", provider.getKey(), e);
                    renderers.put(provider.getKey(), new net.minecraft.client.renderer.entity.NoopRenderer<>(context));
                }
            }
            if (renderers.size() != dispatcher.renderers.size()) {
                dispatcher.renderers = Map.copyOf(renderers);
            }
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not add the new entity renderers before the resource reload", e);
        }
    }

    static void replayJoin(final ListenerCapture capture, final List<LiveMixins.JoinHook> hooks, final List<String> warnings) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.getConnection() == null || minecraft.gameMode == null) {
            return;
        }
        final net.minecraft.client.multiplayer.ClientPacketListener connection = minecraft.getConnection();
        int replayed = 0;
        for (final LiveMixins.JoinHook hook : hooks) {
            if (!hook.owner().equals("net/minecraft/client/multiplayer/ClientPacketListener")) {
                continue;
            }
            final net.minecraft.network.protocol.game.ClientboundLoginPacket packet = com.afterburner.loader.client.LastLogin.of(connection);
            if (packet == null) {
                warnings.add("Its mixins hook joining a world, and this world was joined before Afterburner Loader could keep the login; rejoin to set it up fully");
                break;
            }
            try {
                hook.handle().invokeWithArguments(connection, packet,
                        new org.spongepowered.asm.mixin.injection.callback.CallbackInfo("handleLogin", false));
                replayed++;
            } catch (final Throwable t) {
                LiveForgeMods.LOGGER.warn("Its mixin into the client login failed handling the login it missed", t);
                warnings.add("Handling the login it missed failed: " + LiveModLoad.rootMessage(t));
            }
        }
        if (replayed > 0) {
            LiveForgeMods.LOGGER.info("Replayed the login to the world for {} of its mixins' hooks", replayed);
        }
        try {
            final List<ListenerCapture.Direct> login = ListenerCapture.direct(capture.added(ClientPlayerNetworkEvent.LoggingIn.BUS));
            if (!login.isEmpty()) {
                ListenerCapture.invokeDirectly(login, new ClientPlayerNetworkEvent.LoggingIn(minecraft.gameMode, minecraft.player,
                        minecraft.getConnection().getConnection()));
            }
        } catch (final Throwable t) {
            LiveForgeMods.LOGGER.warn("Handling the client login it missed failed", t);
            warnings.add("Handling the client login it missed failed: " + LiveModLoad.rootMessage(t));
        }
        try {
            final List<ListenerCapture.Direct> join = ListenerCapture.direct(capture.added(net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS));
            if (!join.isEmpty()) {
                final List<net.minecraft.world.entity.Entity> entities = new java.util.ArrayList<>();
                minecraft.level.entitiesForRendering().forEach(entities::add);
                for (final net.minecraft.world.entity.Entity entity : entities) {
                    ListenerCapture.invokeDirectly(join, new net.minecraftforge.event.entity.EntityJoinLevelEvent(entity, minecraft.level, true));
                }
            }
        } catch (final Throwable t) {
            LiveForgeMods.LOGGER.warn("Handling the client entities joining that it missed failed", t);
            warnings.add("Handling the client entities joining that it missed failed: " + LiveModLoad.rootMessage(t));
        }
    }

    static net.minecraft.world.level.@org.jspecify.annotations.Nullable Level clientLevel() {
        return Minecraft.getInstance().level;
    }

    static List<net.minecraft.world.entity.Entity> clientEntities(final net.minecraft.world.level.Level level) {
        final List<net.minecraft.world.entity.Entity> entities = new ArrayList<>();
        if (level instanceof net.minecraft.client.multiplayer.ClientLevel client) {
            client.entitiesForRendering().forEach(entities::add);
        }
        return entities;
    }

    static List<net.minecraft.world.level.chunk.LevelChunk> clientChunks(final net.minecraft.world.level.Level level) {
        final List<net.minecraft.world.level.chunk.LevelChunk> chunks = new ArrayList<>();
        if (level instanceof net.minecraft.client.multiplayer.ClientLevel client) {
            final Object storage = Access.get(client.getChunkSource(), net.minecraft.client.multiplayer.ClientChunkCache.class, "storage");
            final java.util.concurrent.atomic.AtomicReferenceArray<net.minecraft.world.level.chunk.LevelChunk> array =
                    Access.get(storage, storage.getClass(), "chunks");
            for (int i = 0; i < array.length(); i++) {
                final net.minecraft.world.level.chunk.LevelChunk chunk = array.get(i);
                if (chunk != null) {
                    chunks.add(chunk);
                }
            }
        }
        return chunks;
    }

    static void showMessage(final net.minecraft.network.chat.Component message) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.gui.hud.getChat().addClientSystemMessage(message);
        }
    }

    static boolean settledForLegacyLoad() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.overlay() != null) {
            return false;
        }
        final Screen screen = minecraft.gui.screen();
        return (minecraft.player != null && minecraft.level != null && screen == null) || screen instanceof TitleScreen;
    }

    static boolean isGameThread() {
        return Minecraft.getInstance().isSameThread();
    }

    private static final java.lang.reflect.Field MOD_LOADING = Access.field(net.minecraftforge.client.loading.ClientModLoader.class, "loading");

    static boolean setModLoading(final boolean loading) {
        final boolean before = Access.getBoolean(MOD_LOADING, null);
        Access.setBoolean(MOD_LOADING, null, loading);
        return before;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean EXIT_WATCH = new java.util.concurrent.atomic.AtomicBoolean();

    static void exitWithRenderThread() {
        if (!EXIT_WATCH.compareAndSet(false, true)) {
            return;
        }
        execute(() -> {
            final Thread render = Thread.currentThread();
            final Thread watchdog = new Thread(() -> {
                try {
                    render.join();
                    Thread.sleep(3_000L);
                } catch (final InterruptedException e) {
                    return;
                }
                LiveForgeMods.LOGGER.info("The game closed with 1.21 mod threads still running; exiting as 1.21 did");
                System.exit(0);
            }, "Afterburner legacy exit");
            watchdog.setDaemon(true);
            watchdog.start();
        });
    }

    static void execute(final Runnable task) {
        Minecraft.getInstance().execute(task);
    }

    static net.minecraft.core.@org.jspecify.annotations.Nullable RegistryAccess clientRegistries() {
        final net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.registryAccess();
    }

    static <T> T withClientRegistries(final java.util.function.Function<net.minecraft.core.@org.jspecify.annotations.Nullable RegistryAccess, T> work) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            return work.apply(clientRegistries());
        }
        final java.util.concurrent.atomic.AtomicInteger state = new java.util.concurrent.atomic.AtomicInteger();
        final CompletableFuture<T> result = new CompletableFuture<>();
        minecraft.execute(() -> {
            if (!state.compareAndSet(0, 1)) {
                return;
            }
            try {
                result.complete(work.apply(clientRegistries()));
            } catch (final Throwable t) {
                result.completeExceptionally(t);
            }
        });
        try {
            try {
                return result.get(15, java.util.concurrent.TimeUnit.SECONDS);
            } catch (final java.util.concurrent.TimeoutException e) {
                if (state.compareAndSet(0, 2)) {
                    LiveForgeMods.LOGGER.warn("The game thread was busy; adding the entries to the server only");
                    return work.apply(null);
                }
                return result.get();
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted");
        } catch (final java.util.concurrent.ExecutionException e) {
            throw Access.rethrow(e.getCause() != null ? e.getCause() : e);
        }
    }

    static void addLevelsLater(final java.util.List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> created) {
        Minecraft.getInstance().execute(() -> addLevels(created));
    }

    static void applyRemoteEntries(final java.util.List<LiveDynamicRegistries.SyncedEntry> entries) {
        final net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || entries.isEmpty()) {
            return;
        }
        final String problem = LiveDynamicRegistries.applyRemote(connection.registryAccess(), entries);
        if (problem == null) {
            LiveForgeMods.LOGGER.info("Added {} registry entries the server added: {}", entries.size(), entries.stream()
                    .map(entry -> entry.registry().identifier().getPath() + " " + entry.id()).toList());
            return;
        }
        LiveForgeMods.LOGGER.error("Could not add the registry entries the server added: {}", problem);
        connection.getConnection().disconnect(net.minecraft.network.chat.Component.literal(
                "The server added content this game could not read (" + problem + "). Join again to get it."));
    }

    static void addLevels(final java.util.List<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> created) {
        final net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null || created.isEmpty()) {
            return;
        }
        final java.util.Set<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>> levels =
                new java.util.LinkedHashSet<>(connection.levels());
        levels.addAll(created);
        Access.set(connection, net.minecraft.client.multiplayer.ClientPacketListener.class, "levels", levels);
    }

    static net.minecraft.server.@org.jspecify.annotations.Nullable MinecraftServer integratedServer() {
        return Minecraft.getInstance().getSingleplayerServer();
    }

    static int removeReloadListeners(final ModuleLayer layer) {
        LivePacks.removeClientSources(layer);
        final ReloadableResourceManager manager = (ReloadableResourceManager) Minecraft.getInstance().getResourceManager();
        final List<net.minecraft.server.packs.resources.PreparableReloadListener> current = List.copyOf(Access.<List<net.minecraft.server.packs.resources.PreparableReloadListener>>get(manager, ReloadableResourceManager.class, "listeners"));
        final List<net.minecraft.server.packs.resources.PreparableReloadListener> kept = current.stream()
                .filter(listener -> listener.getClass().getModule().getLayer() != layer).toList();
        if (kept.size() != current.size()) {
            Access.set(Access.field(ReloadableResourceManager.class, "listeners"), manager, new ArrayList<>(kept));
        }
        return current.size() - kept.size();
    }

    static net.minecraft.core.HolderLookup.@org.jspecify.annotations.Nullable Provider registryAccess() {
        final net.minecraft.client.multiplayer.ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return connection == null ? null : connection.registryAccess();
    }
}
