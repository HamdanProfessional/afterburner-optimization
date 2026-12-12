package com.afterburner.loader.api.content;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public interface HotAdvancement {
    Identifier id();

    boolean grant(ServerPlayer player);

    boolean revoke(ServerPlayer player);

    boolean isDone(ServerPlayer player);
}
