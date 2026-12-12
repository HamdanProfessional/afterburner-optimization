package com.afterburner.loader.hot;

import com.afterburner.loader.command.AfterburnerCommands;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

public final class HotModCommandRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("AfterburnerLoader");
    private static final Field[] NODE_MAPS;

    static {
        Field[] fields = null;
        try {
            fields = new Field[]{CommandNode.class.getDeclaredField("children"),
                    CommandNode.class.getDeclaredField("literals"), CommandNode.class.getDeclaredField("arguments")};
            for (final Field field : fields) {
                field.setAccessible(true);
            }
        } catch (final Throwable t) {
            LOGGER.warn("Cannot remove dynamic commands reflexively; commands stay guarded but inert", t);
            fields = null;
        }
        NODE_MAPS = fields;
    }

    private final HotModManager manager;
    private final Map<String, HotModContainer> owners = new HashMap<>();
    private CommandDispatcher<CommandSourceStack> dispatcher;
    private MinecraftServer server;

    HotModCommandRegistry(final HotModManager manager) {
        this.manager = manager;
    }

    synchronized void setServer(final MinecraftServer server) {
        this.server = server;
    }

    public synchronized void onRegisterCommands(final CommandDispatcher<CommandSourceStack> dispatcher) {
        this.dispatcher = dispatcher;
        LOGGER.debug("RegisterCommandsEvent on dispatcher@{} (live={})",
                identity(dispatcher), server == null ? "n/a" : identity(server.getCommands().getDispatcher()));

        try {
            dispatcher.register(AfterburnerCommands.build(manager));
        } catch (final IllegalArgumentException e) {
            LOGGER.warn("Could not register /afterburner; another mod may already use that name", e);
        }

        for (final HotModContainer mod : manager.snapshot()) {
            for (final LiteralCommandNode<CommandSourceStack> node : mod.commands().values()) {
                if (dispatcher.getRoot().getChild(node.getName()) == null) {
                    dispatcher.getRoot().addChild(node);
                }
            }
        }
    }

    public synchronized void register(final HotModContainer mod,
                                      final LiteralCommandNode<CommandSourceStack> node) {
        final String name = node.getName();
        if (mod.commands().containsKey(name)) {
            throw new IllegalArgumentException("Hot mod " + mod.id() + " already registered /" + name);
        }

        final LiteralCommandNode<CommandSourceStack> guarded = guard(mod, node);
        mod.commands().put(name, guarded);

        if (dispatcher == null) {
            owners.put(name, mod);
            return;
        }

        final CommandNode<CommandSourceStack> existing = dispatcher.getRoot().getChild(name);
        final HotModContainer owner = owners.get(name);
        if (existing != null && (owner == null || owner.isLoaded())) {
            mod.commands().remove(name);
            throw new IllegalArgumentException("Command /" + name + " is already registered");
        }

        if (existing != null) {
            LOGGER.debug("Replacing inert /{} left by unloaded hot mod {}", name, owner.id());
        }

        dispatcher.getRoot().addChild(guarded);
        owners.put(name, mod);
        sync();
    }

    public synchronized void unregister(final HotModContainer mod, final String name) {
        final LiteralCommandNode<CommandSourceStack> node = mod.commands().remove(name);
        if (node == null) {
            return;
        }
        owners.remove(name);

        if (dispatcher != null) {
            final boolean present = dispatcher.getRoot().getChild(name) != null;
            LOGGER.debug("Removing /{} (present={}, dispatcher@{}, live@{})", name, present,
                    identity(dispatcher), server == null ? "n/a" : identity(server.getCommands().getDispatcher()));
            final boolean removed = removeRootChild(dispatcher, name);
            LOGGER.debug("Removed /{}: {}", name, removed);
            sync();
        }
    }

    private void sync() {
        if (server == null) {
            return;
        }
        try {
            for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
                server.getCommands().sendCommands(player);
            }
        } catch (final Throwable t) {
            LOGGER.debug("Could not resend command tree", t);
        }
    }

    private static LiteralCommandNode<CommandSourceStack> guard(final HotModContainer mod,
                                                                final LiteralCommandNode<CommandSourceStack> node) {
        final Predicate<CommandSourceStack> original = node.getRequirement();
        final Predicate<CommandSourceStack> requirement = source -> mod.isLoaded()
                && (original == null || original.test(source));

        final LiteralArgumentBuilder<CommandSourceStack> builder =
                Commands.literal(node.getName()).requires(requirement);
        if (node.getCommand() != null) {
            builder.executes(node.getCommand());
        }

        final LiteralCommandNode<CommandSourceStack> guarded = builder.build();
        for (final CommandNode<CommandSourceStack> child : node.getChildren()) {
            guarded.addChild(child);
        }
        return guarded;
    }

    private static boolean removeRootChild(final CommandDispatcher<CommandSourceStack> dispatcher,
                                           final String name) {
        if (NODE_MAPS == null) {
            return false;
        }
        try {
            boolean removed = false;
            for (final Field field : NODE_MAPS) {
                removed |= ((Map<?, ?>) field.get(dispatcher.getRoot())).remove(name) != null;
            }
            return removed;
        } catch (final Throwable t) {
            LOGGER.warn("Could not remove command /{}", name, t);
            return false;
        }
    }

    private static String identity(final Object object) {
        return object == null ? "null" : Integer.toHexString(System.identityHashCode(object));
    }
}
