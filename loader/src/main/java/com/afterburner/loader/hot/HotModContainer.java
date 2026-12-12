package com.afterburner.loader.hot;

import com.mojang.brigadier.tree.LiteralCommandNode;
import com.afterburner.loader.api.HotMod;
import net.minecraft.commands.CommandSourceStack;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class HotModContainer {
    private final HotModDescriptor descriptor;
    private final Path source;
    private final HotModClassLoader classLoader;
    private final HotMod instance;
    private final Map<String, LiteralCommandNode<CommandSourceStack>> commands = new LinkedHashMap<>();
    private HotModContextImpl context;
    private volatile boolean loaded = true;

    HotModContainer(final HotModDescriptor descriptor, final Path source,
                    final HotModClassLoader classLoader, final HotMod instance) {
        this.descriptor = descriptor;
        this.source = source;
        this.classLoader = classLoader;
        this.instance = instance;
    }

    public HotModDescriptor descriptor() {
        return descriptor;
    }

    public String id() {
        return descriptor.id();
    }

    public Path source() {
        return source;
    }

    public Path codeSource() {
        return classLoader.codeSource();
    }

    HotModClassLoader classLoader() {
        return classLoader;
    }

    public HotMod instance() {
        return instance;
    }

    HotModContextImpl context() {
        return context;
    }

    void setContext(final HotModContextImpl context) {
        this.context = context;
    }

    public Map<String, LiteralCommandNode<CommandSourceStack>> commands() {
        return commands;
    }

    public boolean isLoaded() {
        return loaded;
    }

    void markUnloaded() {
        loaded = false;
    }
}
