package com.afterburner.loader.forge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.bus.EventBus;

final class LiveWorldEvents {
    private static final List<EventBus<?>> BUSES = List.of(ServerAboutToStartEvent.BUS, LevelEvent.Load.BUS, ServerStartingEvent.BUS,
            ServerStartedEvent.BUS, PlayerEvent.PlayerLoggedInEvent.BUS, EntityJoinLevelEvent.BUS);

    private LiveWorldEvents() {}

    static Map<EventBus<?>, List<ListenerCapture.Direct>> capture(final ListenerCapture capture) {
        final Map<EventBus<?>, List<ListenerCapture.Direct>> found = new IdentityHashMap<>();
        for (final EventBus<?> bus : BUSES) {
            try {
                final List<ListenerCapture.Direct> direct = ListenerCapture.direct(capture.added(bus));
                if (!direct.isEmpty()) {
                    found.put(bus, direct);
                }
            } catch (final RuntimeException e) {
                LiveForgeMods.LOGGER.warn("Could not read the listeners of {}", bus, e);
            }
        }
        return found;
    }

    static void replay(final MinecraftServer server, final LiveModLoad load, final Collection<ResourceKey<Level>> createdLevels) {
        final Map<EventBus<?>, List<ListenerCapture.Direct>> listeners = load.worldListeners;
        if (listeners.isEmpty() && load.joinHooks.isEmpty()) {
            return;
        }
        final Set<String> failed = new HashSet<>();
        fire(load, failed, listeners.get(ServerAboutToStartEvent.BUS), "ServerAboutToStartEvent", () -> new ServerAboutToStartEvent(server));
        for (final ServerLevel level : server.getAllLevels()) {
            if (!createdLevels.contains(level.dimension())) {
                fire(load, failed, listeners.get(LevelEvent.Load.BUS), "LevelEvent.Load", () -> new LevelEvent.Load(level));
            }
        }
        fire(load, failed, listeners.get(ServerStartingEvent.BUS), "ServerStartingEvent", () -> new ServerStartingEvent(server));
        fire(load, failed, listeners.get(ServerStartedEvent.BUS), "ServerStartedEvent", () -> new ServerStartedEvent(server));
        for (final LiveMixins.JoinHook hook : load.joinHooks) {
            if (!hook.owner().equals("net/minecraft/server/players/PlayerList")) {
                continue;
            }
            for (final ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
                try {
                    hook.handle().invokeWithArguments(server.getPlayerList(), player, (ServerLevel) player.level(),
                            new org.spongepowered.asm.mixin.injection.callback.CallbackInfo("sendLevelInfo", false));
                } catch (final Throwable t) {
                    if (failed.add("sendLevelInfo")) {
                        LiveForgeMods.LOGGER.warn("{}: its mixin into a player's join failed handling the join it missed", load.file.displayName(), t);
                        load.warnings.add("Handling the player joins it missed failed: " + LiveModLoad.rootMessage(t));
                    }
                }
            }
        }
        for (final ServerPlayer player : List.copyOf(server.getPlayerList().getPlayers())) {
            fire(load, failed, listeners.get(PlayerEvent.PlayerLoggedInEvent.BUS), "PlayerLoggedInEvent",
                    () -> new PlayerEvent.PlayerLoggedInEvent(player));
        }
        final List<ListenerCapture.Direct> join = listeners.get(EntityJoinLevelEvent.BUS);
        if (join != null) {
            int refused = 0;
            for (final ServerLevel level : server.getAllLevels()) {
                final List<Entity> entities = new ArrayList<>();
                level.getAllEntities().forEach(entities::add);
                for (final Entity entity : entities) {
                    if (entity.isRemoved()) {
                        continue;
                    }
                    final boolean cancelled = fire(load, failed, join, "EntityJoinLevelEvent", () -> new EntityJoinLevelEvent(entity, level, true));
                    if (cancelled && !(entity instanceof Player)) {
                        entity.discard();
                        refused++;
                    }
                }
            }
            if (refused > 0) {
                LiveForgeMods.LOGGER.info("{} refused {} entities that were already in the world", load.file.displayName(), refused);
            }
        }
    }

    private static boolean fire(final LiveModLoad load, final Set<String> failed, final List<ListenerCapture.Direct> listeners,
            final String name, final Supplier<Object> event) {
        if (listeners == null) {
            return false;
        }
        try {
            return ListenerCapture.invokeDirectly(listeners, event.get());
        } catch (final Throwable t) {
            if (failed.add(name)) {
                LiveForgeMods.LOGGER.warn("{} failed handling the {} it missed", load.file.displayName(), name, t);
                load.warnings.add("Handling the " + name + " it missed failed: " + LiveModLoad.rootMessage(t));
            }
            return false;
        }
    }
}
