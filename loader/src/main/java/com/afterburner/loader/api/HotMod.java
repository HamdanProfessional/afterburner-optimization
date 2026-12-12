package com.afterburner.loader.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public interface HotMod {
    default void onLoad(final HotModContext context) throws Exception {}

    default void onUnload() {}

    default void onWorldJoin(final ServerPlayer player) {}

    default void onWorldLeave(final ServerPlayer player) {}

    default void onServerTick(final MinecraftServer server) {}

    default void onClientTick() {}
}
