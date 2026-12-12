package com.afterburner.loader.service;

import com.afterburner.loader.api.server.HotBossBar;
import com.afterburner.loader.api.server.HotSidebar;
import com.afterburner.loader.api.server.ServerHud;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

public final class ServerHudImpl implements ServerHud {
    private static final List<ServerHudImpl> ACTIVE = new CopyOnWriteArrayList<>();
    private static int sidebarCounter;

    private final String owner;
    private final Supplier<@Nullable MinecraftServer> server;
    private final Map<String, BossBarImpl> bossBars = new ConcurrentHashMap<>();
    private final List<SidebarImpl> sidebars = new CopyOnWriteArrayList<>();

    public ServerHudImpl(final String owner, final Supplier<@Nullable MinecraftServer> server) {
        this.owner = owner;
        this.server = server;
        ACTIVE.add(this);
    }

    private MinecraftServer requireServer() {
        final MinecraftServer current = server.get();
        if (current == null) {
            throw new IllegalStateException("No server is running (the server HUD needs the logical server)");
        }
        return current;
    }

    public static void tickAll(final MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) {
            return;
        }
        for (final ServerHudImpl hud : ACTIVE) {
            for (final BossBarImpl bar : hud.bossBars.values()) {
                if (bar.showToAll) {
                    for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
                        if (!bar.event.getPlayers().contains(player)) {
                            bar.event.addPlayer(player);
                        }
                    }
                }
            }
        }
    }

    @Override
    public void title(final ServerPlayer player, final Component title, final Component subtitle,
                      final int fadeInTicks, final int stayTicks, final int fadeOutTicks) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(fadeInTicks, stayTicks, fadeOutTicks));
        if (subtitle != null) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        }
        player.connection.send(new ClientboundSetTitleTextPacket(title == null ? Component.empty() : title));
    }

    @Override
    public void titleAll(final Component title, final Component subtitle, final int fadeInTicks, final int stayTicks,
                         final int fadeOutTicks) {
        for (final ServerPlayer player : requireServer().getPlayerList().getPlayers()) {
            title(player, title, subtitle, fadeInTicks, stayTicks, fadeOutTicks);
        }
    }

    @Override
    public void actionBar(final ServerPlayer player, final Component message) {
        player.connection.send(new ClientboundSetActionBarTextPacket(message));
    }

    @Override
    public void actionBarAll(final Component message) {
        for (final ServerPlayer player : requireServer().getPlayerList().getPlayers()) {
            actionBar(player, message);
        }
    }

    @Override
    public void broadcast(final Component message) {
        requireServer().getPlayerList().broadcastSystemMessage(message, false);
    }

    @Override
    public HotBossBar bossBar(final String name, final Component title, final String color, final String style) {
        final BossBarImpl existing = bossBars.get(name);
        if (existing != null) {
            return existing.title(title).color(color).style(style);
        }
        final BossBarImpl bar = new BossBarImpl(name, new ServerBossEvent(
                UUID.nameUUIDFromBytes(("afterburner:" + owner + ":" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                title, parseColor(color), parseStyle(style)));
        bossBars.put(name, bar);
        return bar;
    }

    @Override
    public HotSidebar sidebar(final Component title) {
        final MinecraftServer current = requireServer();
        final SidebarImpl sidebar = new SidebarImpl(current.getScoreboard(), title);
        sidebars.add(sidebar);
        return sidebar;
    }

    public static void purgeStale(final MinecraftServer server) {
        final Scoreboard scoreboard = server.getScoreboard();
        for (final Objective objective : List.copyOf(scoreboard.getObjectives())) {
            if (objective.getName().startsWith("afterburner_")) {
                scoreboard.removeObjective(objective);
            }
        }
    }

    public void dispose() {
        ACTIVE.remove(this);
        for (final BossBarImpl bar : bossBars.values()) {
            bar.event.removeAllPlayers();
        }
        bossBars.clear();
        for (final SidebarImpl sidebar : sidebars) {
            sidebar.remove();
        }
        sidebars.clear();
    }

    static BossEvent.BossBarColor parseColor(final String color) {
        if (color != null) {
            for (final BossEvent.BossBarColor value : BossEvent.BossBarColor.values()) {
                if (value.getName().equalsIgnoreCase(color.trim())) {
                    return value;
                }
            }
        }
        return BossEvent.BossBarColor.WHITE;
    }

    static BossEvent.BossBarOverlay parseStyle(final String style) {
        if (style != null) {
            final String normalized = style.trim().toLowerCase(Locale.ROOT);
            for (final BossEvent.BossBarOverlay value : BossEvent.BossBarOverlay.values()) {
                if (value.getName().equals(normalized) || value.getName().equals("notched_" + normalized)) {
                    return value;
                }
            }
        }
        return BossEvent.BossBarOverlay.PROGRESS;
    }

    private final class BossBarImpl implements HotBossBar {
        private final String name;
        private final ServerBossEvent event;
        private volatile boolean showToAll;

        private BossBarImpl(final String name, final ServerBossEvent event) {
            this.name = name;
            this.event = event;
        }

        @Override
        public HotBossBar title(final Component title) {
            event.setName(title == null ? Component.empty() : title);
            return this;
        }

        @Override
        public HotBossBar progress(final float progress) {
            event.setProgress(Math.max(0.0F, Math.min(1.0F, progress)));
            return this;
        }

        @Override
        public HotBossBar color(final String color) {
            event.setColor(parseColor(color));
            return this;
        }

        @Override
        public HotBossBar style(final String style) {
            event.setOverlay(parseStyle(style));
            return this;
        }

        @Override
        public HotBossBar visible(final boolean visible) {
            event.setVisible(visible);
            return this;
        }

        @Override
        public HotBossBar darkenSky(final boolean darken) {
            event.setDarkenScreen(darken);
            return this;
        }

        @Override
        public HotBossBar addPlayer(final ServerPlayer player) {
            event.addPlayer(player);
            return this;
        }

        @Override
        public HotBossBar removePlayer(final ServerPlayer player) {
            event.removePlayer(player);
            return this;
        }

        @Override
        public HotBossBar showToAll(final boolean all) {
            showToAll = all;
            final MinecraftServer current = server.get();
            if (current != null) {
                if (all) {
                    current.getPlayerList().getPlayers().forEach(event::addPlayer);
                } else {
                    event.removeAllPlayers();
                }
            }
            return this;
        }

        @Override
        public void remove() {
            event.removeAllPlayers();
            bossBars.remove(name, this);
        }
    }

    private final class SidebarImpl implements HotSidebar {
        private final Scoreboard scoreboard;
        private final String objectiveName;
        private final List<ScoreHolder> holders = new ArrayList<>();
        private @Nullable Objective objective;

        private SidebarImpl(final Scoreboard scoreboard, final Component title) {
            this.scoreboard = scoreboard;
            synchronized (ServerHudImpl.class) {
                this.objectiveName = "afterburner_" + (sidebarCounter++);
            }
            final Objective old = scoreboard.getObjective(objectiveName);
            if (old != null) {
                scoreboard.removeObjective(old);
            }
            this.objective = scoreboard.addObjective(objectiveName, ObjectiveCriteria.DUMMY,
                    title == null ? Component.empty() : title, ObjectiveCriteria.RenderType.INTEGER, false,
                    BlankFormat.INSTANCE);
            scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
        }

        @Override
        public synchronized HotSidebar title(final Component title) {
            if (objective != null) {
                objective.setDisplayName(title == null ? Component.empty() : title);
            }
            return this;
        }

        @Override
        public synchronized HotSidebar lines(final List<Component> lines) {
            final int count = Math.min(15, lines.size());
            for (int i = 0; i < count; i++) {
                line(i, lines.get(i));
            }
            if (objective != null) {
                while (holders.size() > count) {
                    scoreboard.resetSinglePlayerScore(holders.remove(holders.size() - 1), objective);
                }
            }
            return this;
        }

        @Override
        public synchronized HotSidebar line(final int index, final Component line) {
            if (objective == null || index < 0 || index >= 15) {
                return this;
            }
            while (holders.size() <= index) {
                holders.add(ScoreHolder.forNameOnly("afterburner." + objectiveName.substring(12) + "." + holders.size()));
            }
            final ScoreAccess score = scoreboard.getOrCreatePlayerScore(holders.get(index), objective, true);
            score.set(15 - index);
            score.display(line == null ? Component.empty() : line);
            return this;
        }

        @Override
        public synchronized HotSidebar clear() {
            if (objective != null) {
                for (final ScoreHolder holder : holders) {
                    scoreboard.resetSinglePlayerScore(holder, objective);
                }
            }
            holders.clear();
            return this;
        }

        @Override
        public synchronized void remove() {
            if (objective != null) {
                clear();
                if (scoreboard.getObjective(objectiveName) == objective) {
                    scoreboard.removeObjective(objective);
                }
                objective = null;
            }
            sidebars.remove(this);
        }
    }
}
