package com.afterburner.loader.hot;

import com.afterburner.loader.api.HotModContext;
import com.afterburner.loader.api.HotModKeybind;
import com.afterburner.loader.api.KeybindDefinition;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class HotModContextImpl implements HotModContext {
    private final HotModManager manager;
    private final HotModContainer container;
    private final Logger logger;

    private final Map<Object, List<EventRegistrar.Registered>> listeners = new IdentityHashMap<>();
    private final List<HotModKeybind> keybinds = new ArrayList<>();

    HotModContextImpl(final HotModManager manager, final HotModContainer container) {
        this.manager = manager;
        this.container = container;
        this.logger = LoggerFactory.getLogger("Afterburner/" + container.id());
    }

    @Override
    public String id() {
        return container.descriptor().id();
    }

    @Override
    public String name() {
        return container.descriptor().name();
    }

    @Override
    public String version() {
        return container.descriptor().version();
    }

    @Override
    public String description() {
        return container.descriptor().description();
    }

    @Override
    public Path dataDirectory() {
        final Path dir = FMLPaths.GAMEDIR.get()
                .resolve("afterburner")
                .resolve("data")
                .resolve(id());
        try {
            Files.createDirectories(dir);
        } catch (final IOException e) {
            throw new UncheckedIOException("Could not create data directory for " + id(), e);
        }
        return dir;
    }

    @Override
    public Logger logger() {
        return logger;
    }

    @Override
    public boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }

    @Override
    public boolean isDedicatedServer() {
        return FMLEnvironment.dist == Dist.DEDICATED_SERVER;
    }

    @Override
    public void registerEvents(final Object listener) {
        Objects.requireNonNull(listener, "listener");
        synchronized (listeners) {
            if (listeners.containsKey(listener)) {
                return;
            }
            listeners.put(listener, EventRegistrar.register(listener));
        }
    }

    @Override
    public void unregisterEvents(final Object listener) {
        final List<EventRegistrar.Registered> handles;
        synchronized (listeners) {
            handles = listeners.remove(listener);
        }
        if (handles != null) {
            EventRegistrar.unregister(handles);
        }
    }

    void unregisterAllEvents() {
        final List<List<EventRegistrar.Registered>> all;
        synchronized (listeners) {
            all = List.copyOf(listeners.values());
            listeners.clear();
        }
        for (final List<EventRegistrar.Registered> handles : all) {
            try {
                EventRegistrar.unregister(handles);
            } catch (final Throwable t) {
                logger.warn("Failed to unregister an event listener", t);
            }
        }
    }

    @Override
    public void registerCommand(final LiteralArgumentBuilder<CommandSourceStack> command) {
        Objects.requireNonNull(command, "command");
        manager.commands().register(container, command.build());
    }

    @Override
    public void unregisterCommand(final String name) {
        manager.commands().unregister(container, name);
    }

    @Override
    public HotModKeybind registerKeybind(final String actionId, final String displayName,
                                         final int defaultKey, final Runnable onPress) {
        return registerKeybind(KeybindDefinition.builder(actionId, displayName, defaultKey)
                .onPress(onPress)
                .build());
    }

    @Override
    public HotModKeybind registerKeybind(final KeybindDefinition definition) {
        Objects.requireNonNull(definition, "definition");
        if (!isClient()) {
            logger.warn("Ignoring keybind '{}': no client on this side", definition.actionId());
            return NoopHotModKeybind.INSTANCE;
        }
        final KeybindService service = manager.keybindService();
        if (service == null) {
            logger.warn("Ignoring keybind '{}': client keybind service is not ready",
                    definition.actionId());
            return NoopHotModKeybind.INSTANCE;
        }

        final HotModKeybind binding = service.register(id(), definition);
        synchronized (keybinds) {
            keybinds.add(binding);
        }
        return binding;
    }

    @Override
    public void unregisterKeybind(final String actionId) {
        final String fullId = id() + ":" + actionId;
        synchronized (keybinds) {
            keybinds.removeIf(binding -> binding.id().equals(fullId));
        }
        final KeybindService service = manager.keybindService();
        if (service != null) {
            service.unregister(id(), actionId);
        }
    }

    @Override
    public void unregisterKeybinds() {
        final List<HotModKeybind> copy;
        synchronized (keybinds) {
            copy = List.copyOf(keybinds);
            keybinds.clear();
        }
        for (final HotModKeybind binding : copy) {
            try {
                binding.unregister();
            } catch (final Throwable t) {
                logger.warn("Failed to unregister keybind {}", binding.id(), t);
            }
        }
        final KeybindService service = manager.keybindService();
        if (service != null) {
            service.unregisterMod(id());
        }
    }

    @Override
    public boolean isServerAvailable() {
        return manager.server() != null;
    }

    @Override
    public MinecraftServer server() {
        return manager.server();
    }

    private com.afterburner.loader.content.ContentRegistryImpl content;
    private com.afterburner.loader.service.HudApiImpl hud;
    private com.afterburner.loader.service.ServerHudImpl serverHud;
    private com.afterburner.loader.service.MenusImpl menus;
    private com.afterburner.loader.service.WorldControlImpl world;
    private com.afterburner.loader.service.SchedulerImpl scheduler;
    private com.afterburner.loader.service.InteractionsImpl interactions;
    private boolean disposed;

    private void checkOpen() {
        if (disposed) {
            throw new IllegalStateException("Hot mod " + id() + " has been unloaded");
        }
    }

    private boolean serverSide() {
        return manager.server() != null;
    }

    @Override
    public synchronized com.afterburner.loader.api.content.ContentRegistry content() {
        checkOpen();
        if (content == null) {
            content = new com.afterburner.loader.content.ContentRegistryImpl(id());
        }
        return content;
    }

    @Override
    public synchronized com.afterburner.loader.api.hud.HudApi hud() {
        checkOpen();
        if (hud == null) {
            hud = new com.afterburner.loader.service.HudApiImpl(id());
        }
        return hud;
    }

    @Override
    public synchronized com.afterburner.loader.api.server.ServerHud serverHud() {
        checkOpen();
        if (serverHud == null) {
            serverHud = new com.afterburner.loader.service.ServerHudImpl(id(), manager::server);
        }
        return serverHud;
    }

    @Override
    public synchronized com.afterburner.loader.api.menu.Menus menus() {
        checkOpen();
        if (menus == null) {
            menus = new com.afterburner.loader.service.MenusImpl(id(), logger);
        }
        return menus;
    }

    @Override
    public synchronized com.afterburner.loader.api.world.WorldControl world() {
        checkOpen();
        if (world == null) {
            world = new com.afterburner.loader.service.WorldControlImpl(manager::server);
        }
        return world;
    }

    @Override
    public synchronized com.afterburner.loader.api.Scheduler scheduler() {
        checkOpen();
        if (scheduler == null) {
            scheduler = new com.afterburner.loader.service.SchedulerImpl(id(), logger, serverSide());
        }
        return scheduler;
    }

    @Override
    public synchronized com.afterburner.loader.api.Interactions interactions() {
        checkOpen();
        if (interactions == null) {
            interactions = new com.afterburner.loader.service.InteractionsImpl(id(), logger, serverSide());
        }
        return interactions;
    }

    synchronized void disposeServices() {
        disposed = true;
        final List<Runnable> steps = new ArrayList<>();
        if (scheduler != null) {
            steps.add(scheduler::dispose);
        }
        if (interactions != null) {
            steps.add(interactions::dispose);
        }
        if (menus != null) {
            steps.add(menus::dispose);
        }
        if (serverHud != null) {
            steps.add(serverHud::dispose);
        }
        if (hud != null) {
            steps.add(hud::dispose);
        }
        if (content != null) {
            steps.add(content::dispose);
        }
        for (final Runnable step : steps) {
            try {
                step.run();
            } catch (final Throwable t) {
                logger.warn("Could not release a service of hot mod {}", id(), t);
            }
        }
        scheduler = null;
        interactions = null;
        menus = null;
        serverHud = null;
        hud = null;
        content = null;
        world = null;
    }
}
