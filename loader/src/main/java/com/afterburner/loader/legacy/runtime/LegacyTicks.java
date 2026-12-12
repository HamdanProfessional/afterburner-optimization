package com.afterburner.loader.legacy.runtime;

import net.minecraft.client.DeltaTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.LogicalSide;

public final class LegacyTicks {
    private LegacyTicks() {
    }

    public static LegacyTickPhase phase(final Object event) {
        return event instanceof TickEvent.ServerTickEvent.Post || event instanceof TickEvent.ClientTickEvent.Post
                || event instanceof TickEvent.LevelTickEvent.Post || event instanceof TickEvent.PlayerTickEvent.Post
                || event instanceof TickEvent.RenderTickEvent.Post ? LegacyTickPhase.END : LegacyTickPhase.START;
    }

    public static LegacyTickType type(final Object event) {
        if (event instanceof TickEvent.ServerTickEvent) {
            return LegacyTickType.SERVER;
        }
        if (event instanceof TickEvent.ClientTickEvent) {
            return LegacyTickType.CLIENT;
        }
        if (event instanceof TickEvent.LevelTickEvent) {
            return LegacyTickType.LEVEL;
        }
        if (event instanceof TickEvent.PlayerTickEvent) {
            return LegacyTickType.PLAYER;
        }
        return LegacyTickType.RENDER;
    }

    public static LogicalSide side(final Object event) {
        if (event instanceof TickEvent.LevelTickEvent.Pre e) {
            return e.side();
        }
        if (event instanceof TickEvent.LevelTickEvent.Post e) {
            return e.side();
        }
        if (event instanceof TickEvent.PlayerTickEvent.Pre e) {
            return e.side();
        }
        if (event instanceof TickEvent.PlayerTickEvent.Post e) {
            return e.side();
        }
        return event instanceof TickEvent.ServerTickEvent ? LogicalSide.SERVER : LogicalSide.CLIENT;
    }

    public static Level level(final Object event) {
        if (event instanceof TickEvent.LevelTickEvent.Pre e) {
            return e.level();
        }
        if (event instanceof TickEvent.LevelTickEvent.Post e) {
            return e.level();
        }
        return null;
    }

    public static Player player(final Object event) {
        if (event instanceof TickEvent.PlayerTickEvent.Pre e) {
            return e.player();
        }
        if (event instanceof TickEvent.PlayerTickEvent.Post e) {
            return e.player();
        }
        return null;
    }

    public static MinecraftServer server(final Object event) {
        if (event instanceof TickEvent.ServerTickEvent.Pre e) {
            return e.server();
        }
        if (event instanceof TickEvent.ServerTickEvent.Post e) {
            return e.server();
        }
        return null;
    }

    public static boolean haveTime(final Object event) {
        if (event instanceof TickEvent.ServerTickEvent.Pre e) {
            return e.haveTimeSupplier().getAsBoolean();
        }
        if (event instanceof TickEvent.ServerTickEvent.Post e) {
            return e.haveTimeSupplier().getAsBoolean();
        }
        if (event instanceof TickEvent.LevelTickEvent.Pre e) {
            return e.haveTimeSupplier().getAsBoolean();
        }
        if (event instanceof TickEvent.LevelTickEvent.Post e) {
            return e.haveTimeSupplier().getAsBoolean();
        }
        return true;
    }

    public static DeltaTracker timer(final Object event) {
        if (event instanceof TickEvent.RenderTickEvent.Pre e) {
            return e.timer();
        }
        if (event instanceof TickEvent.RenderTickEvent.Post e) {
            return e.timer();
        }
        return null;
    }
}
