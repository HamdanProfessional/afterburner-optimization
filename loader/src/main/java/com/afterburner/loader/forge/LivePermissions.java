package com.afterburner.loader.forge;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.server.permission.PermissionAPI;
import net.minecraftforge.server.permission.events.PermissionGatherEvent;
import net.minecraftforge.server.permission.handler.DefaultPermissionHandler;
import net.minecraftforge.server.permission.handler.IPermissionHandler;
import net.minecraftforge.server.permission.handler.IPermissionHandlerFactory;
import net.minecraftforge.server.permission.nodes.PermissionNode;
import org.jspecify.annotations.Nullable;

final class LivePermissions {
    private static final List<EventListener> LISTENERS = new CopyOnWriteArrayList<>();
    private static boolean listening;

    private LivePermissions() {}

    static synchronized void listen() {
        if (!listening) {
            listening = true;
            RegisterCommandsEvent.BUS.addListener(Priority.LOWEST, event -> gather(null));
        }
    }

    static void added(final ListenerCapture capture, final List<String> warnings) {
        final List<EventListener> added = capture.added(PermissionGatherEvent.Nodes.BUS);
        if (!added.isEmpty()) {
            LISTENERS.addAll(added);
            gather(warnings);
        }
    }

    private static synchronized void gather(final @Nullable List<String> warnings) {
        if (LISTENERS.isEmpty()) {
            return;
        }
        try {
            final Object handler = Access.get(null, PermissionAPI.class, "activeHandler");
            if (!(handler instanceof IPermissionHandler active)) {
                return;
            }
            final PermissionGatherEvent.Nodes event = new PermissionGatherEvent.Nodes();
            ListenerCapture.fireTo(PermissionGatherEvent.Nodes.BUS, LISTENERS, () -> PermissionGatherEvent.Nodes.BUS.fire(event));
            final Set<PermissionNode<?>> missing = new HashSet<>(event.getNodes());
            missing.removeAll(active.getRegisteredNodes());
            if (missing.isEmpty()) {
                return;
            }
            if (active instanceof DefaultPermissionHandler) {
                Access.<Set<PermissionNode<?>>>get(active, DefaultPermissionHandler.class, "registeredNodes").addAll(missing);
            } else {
                final IPermissionHandlerFactory factory = PermissionGatherEvent.Handler.BUS.fire(new PermissionGatherEvent.Handler())
                        .getAvailablePermissionHandlerFactories().get(active.getIdentifier());
                if (factory == null) {
                    throw new IllegalStateException("the permission handler " + active.getIdentifier() + " has no factory");
                }
                final Set<PermissionNode<?>> all = new HashSet<>(active.getRegisteredNodes());
                all.addAll(missing);
                Access.set(null, PermissionAPI.class, "activeHandler", factory.create(all));
            }
            LiveForgeMods.LOGGER.info("Registered {} permission node(s) of mods loaded live", missing.size());
        } catch (final RuntimeException e) {
            LiveForgeMods.LOGGER.warn("Could not register the permission nodes of mods loaded live", e);
            if (warnings != null) {
                warnings.add("Its permission nodes couldn't be registered: " + LiveModLoad.rootMessage(e));
            }
        }
    }
}
