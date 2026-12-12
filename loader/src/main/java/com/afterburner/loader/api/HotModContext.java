package com.afterburner.loader.api;

import com.afterburner.loader.api.content.ContentRegistry;
import com.afterburner.loader.api.hud.HudApi;
import com.afterburner.loader.api.menu.Menus;
import com.afterburner.loader.api.server.ServerHud;
import com.afterburner.loader.api.world.WorldControl;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.nio.file.Path;

public interface HotModContext {
    String id();

    String name();

    String version();

    String description();

    Path dataDirectory();

    Logger logger();

    boolean isClient();

    boolean isDedicatedServer();

    void registerEvents(Object listener);

    void unregisterEvents(Object listener);

    void registerCommand(LiteralArgumentBuilder<CommandSourceStack> command);

    void unregisterCommand(String name);

    HotModKeybind registerKeybind(String actionId, String displayName, int defaultKey,
                                  Runnable onPress);

    HotModKeybind registerKeybind(KeybindDefinition definition);

    void unregisterKeybind(String actionId);

    void unregisterKeybinds();

    boolean isServerAvailable();

    MinecraftServer server();

    ContentRegistry content();

    HudApi hud();

    ServerHud serverHud();

    Menus menus();

    WorldControl world();

    Scheduler scheduler();

    Interactions interactions();
}
