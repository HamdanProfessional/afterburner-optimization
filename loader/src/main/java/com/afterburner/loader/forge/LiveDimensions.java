package com.afterburner.loader.forge;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundChangeDifficultyPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jspecify.annotations.Nullable;

public final class LiveDimensions {
    private static final Field CHANGING_DIMENSION = Access.field(ServerPlayer.class, "isChangingDimension");
    private static final Field AWAITING_TELEPORT = Access.field(ServerGamePacketListenerImpl.class, "awaitingPositionFromClient");
    private static final Field LEVEL_DATA = Access.field(ServerLevel.class, "serverLevelData");
    private static final Field SPAWNERS = Access.field(ServerLevel.class, "customSpawners");
    private static final Field TICK_TIME = Access.field(ServerLevel.class, "tickTime");
    private static final int MAX_WAIT_TICKS = 200;

    private record Held<T>(MappedRegistry<T> registry, @Nullable MappedRegistry<T> clientRegistry, ResourceKey<T> key, T value,
            @Nullable T clientValue, RegistrationInfo info) {
    }

    private record Parked(ResourceKey<Level> dimension, Vec3 position, float yRot, float xRot, boolean invulnerable, boolean mayfly,
            boolean flying) {
    }

    private enum Phase { WAIT_CLIENTS, CLOSE, DONE }

    private static final List<Held<?>> HELD = new ArrayList<>();
    private static @Nullable Rebuild active;

    private LiveDimensions() {
    }

    static synchronized <T> void hold(final MappedRegistry<T> registry, final @Nullable MappedRegistry<T> clientRegistry,
            final ResourceKey<T> key, final T value, final @Nullable T clientValue, final RegistrationInfo info) {
        HELD.removeIf(held -> held.key().equals(key));
        HELD.add(new Held<>(registry, clientRegistry, key, value, clientValue, info));
    }

    static synchronized List<ResourceKey<Level>> start(final MinecraftServer server, final List<String> warnings) {
        if (HELD.isEmpty() || active != null) {
            return List.of();
        }
        final Rebuild rebuild = new Rebuild(server, List.copyOf(HELD));
        HELD.clear();
        active = rebuild;
        rebuild.begin(warnings);
        rebuild.advance(warnings);
        if (rebuild.phase == Phase.DONE) {
            active = null;
            return rebuild.created;
        }
        return List.of();
    }

    public static synchronized void tick(final MinecraftServer server) {
        final Rebuild rebuild = active;
        if (rebuild == null) {
            if (!HELD.isEmpty()) {
                start(server, new ArrayList<>());
            }
            return;
        }
        if (rebuild.server != server) {
            active = null;
            return;
        }
        final List<String> warnings = new ArrayList<>();
        rebuild.ticks++;
        rebuild.advance(warnings);
        warnings.forEach(warning -> rebuild.tellOperators(warning));
        if (rebuild.phase == Phase.DONE) {
            active = null;
        }
    }

    private static final class Rebuild {
        final MinecraftServer server;
        final List<Held<?>> entries;
        final Set<ResourceKey<Level>> dimensions = new LinkedHashSet<>();
        final Map<ServerPlayer, Parked> parked = new LinkedHashMap<>();
        final List<ResourceKey<Level>> created = new ArrayList<>();
        final Map<ResourceKey<Level>, ServerLevel> closing = new LinkedHashMap<>();
        @Nullable ServerLevel parking;
        boolean typeChanged;
        Phase phase = Phase.CLOSE;
        int ticks;
        int phaseStart;

        Rebuild(final MinecraftServer server, final List<Held<?>> entries) {
            this.server = server;
            this.entries = entries;
        }

        void begin(final List<String> warnings) {
            for (final Held<?> held : entries) {
                if (held.registry().key().equals(Registries.LEVEL_STEM)) {
                    final ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, held.key().identifier());
                    final ServerLevel level = server.getLevel(dimension);
                    if (level != null) {
                        dimensions.add(dimension);
                        final LevelStem stem = (LevelStem) held.value();
                        if (!stem.type().is(level.dimensionTypeRegistration().unwrapKey().orElseThrow())) {
                            typeChanged = true;
                        }
                    }
                } else if (held.registry().key().equals(Registries.DIMENSION_TYPE)) {
                    for (final ServerLevel level : server.getAllLevels()) {
                        if (level.dimensionTypeRegistration().unwrapKey().map(key -> key.identifier().equals(held.key().identifier())).orElse(false)) {
                            dimensions.add(level.dimension());
                            typeChanged = true;
                        }
                    }
                }
            }
            if (dimensions.isEmpty()) {
                commit();
                phase = Phase.DONE;
                return;
            }
            final List<ServerPlayer> inside = playersInside();
            if (!inside.isEmpty()) {
                parking = parkingLevel();
                if (parking == null) {
                    warnings.add("The changes to " + names() + " apply at the next start: every dimension changes, so players"
                            + " have nowhere to wait while they are rebuilt");
                    phase = Phase.DONE;
                    return;
                }
            }
            LiveForgeMods.LOGGER.info("Rebuilding {} with the new dimension data", names());
            park(inside);
        }

        boolean park(final List<ServerPlayer> players) {
            if (players.isEmpty()) {
                return false;
            }
            for (final ServerPlayer player : players) {
                if (typeChanged && !isHost(player)) {
                    player.connection.disconnect(Component.literal("The server loaded a mod that changes "
                            + player.level().dimension().identifier() + ". Please join again."));
                    continue;
                }
                final Abilities abilities = player.getAbilities();
                parked.put(player, new Parked(player.level().dimension(), player.position(), player.getYRot(), player.getXRot(),
                        abilities.invulnerable, abilities.mayfly, abilities.flying));
                player.sendSystemMessage(Component.literal("Rebuilding " + player.level().dimension().identifier()
                        + " for the mods just loaded; you are back in a moment"));
                abilities.invulnerable = true;
                abilities.mayfly = true;
                abilities.flying = true;
                final ServerLevel to = parking;
                move(player, to, new Vec3(0.5, to.getMaxY() + 2, 0.5), player.getYRot(), player.getXRot());
            }
            phase = parked.isEmpty() ? Phase.CLOSE : Phase.WAIT_CLIENTS;
            phaseStart = ticks;
            return true;
        }

        void advance(final List<String> warnings) {
            if (phase == Phase.WAIT_CLIENTS) {
                final boolean waiting = parked.keySet().stream().anyMatch(player -> !player.hasDisconnected()
                        && Access.get(AWAITING_TELEPORT, player.connection) != null);
                if (waiting && ticks - phaseStart < MAX_WAIT_TICKS) {
                    return;
                }
                phase = Phase.CLOSE;
                phaseStart = ticks;
            }
            if (phase == Phase.CLOSE) {
                if (closing.isEmpty()) {
                    if (park(playersInside())) {
                        return;
                    }
                    @SuppressWarnings("deprecation")
                    final Map<ResourceKey<Level>, ServerLevel> levels = server.forgeGetWorldMap();
                    for (final ResourceKey<Level> dimension : dimensions) {
                        final ServerLevel level = server.getLevel(dimension);
                        if (level != null) {
                            synchronized (server) {
                                levels.remove(dimension);
                            }
                            closing.put(dimension, level);
                        }
                    }
                    server.markWorldsDirty();
                    phaseStart = ticks;
                }
                boolean working = false;
                for (final ServerLevel level : closing.values()) {
                    working |= unload(level.getChunkSource());
                }
                if (working && ticks - phaseStart < MAX_WAIT_TICKS) {
                    return;
                }
                if (working) {
                    LiveForgeMods.LOGGER.warn("{} still had chunk work after {} ticks; closing anyway", names(), ticks - phaseStart);
                }
                rebuild(warnings);
                phase = Phase.DONE;
            }
        }

        private static boolean unload(final ServerChunkCache chunks) {
            for (int i = 0; i < 8 && chunks.chunkMap.hasWork(); i++) {
                chunks.deactivateTicketsOnClosing();
                chunks.tick(() -> true, false);
                while (chunks.pollTask()) {
                }
            }
            return chunks.chunkMap.hasWork();
        }

        private void rebuild(final List<String> warnings) {
            final Map<ResourceKey<Level>, ServerLevel> old = closing;
            for (final Map.Entry<ResourceKey<Level>, ServerLevel> entry : old.entrySet()) {
                final ServerLevel level = entry.getValue();
                level.save(null, true, false);
                ForgeEventFactory.onLevelUnload(level);
                try {
                    level.close();
                } catch (final IOException | RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Closing {} failed", entry.getKey().identifier(), e);
                }
            }
            commit();
            for (final Map.Entry<ResourceKey<Level>, ServerLevel> entry : old.entrySet()) {
                final ServerLevel before = entry.getValue();
                try {
                    final ServerLevel level = LiveDynamicRegistries.createLevel(server,
                            ResourceKey.create(Registries.LEVEL_STEM, entry.getKey().identifier()), Access.get(LEVEL_DATA, before),
                            Access.get(SPAWNERS, before), Access.getBoolean(TICK_TIME, before));
                    if (level == null) {
                        throw new IllegalStateException("its dimension entry is gone");
                    }
                    level.noSave = before.noSave;
                    final TicketStorage tickets = level.getDataStorage().get(TicketStorage.TYPE);
                    if (tickets != null) {
                        tickets.activateAllDeactivatedTickets();
                    }
                    created.add(entry.getKey());
                    LiveForgeMods.LOGGER.info("Rebuilt {} ({} ticks)", entry.getKey().identifier(), ticks);
                } catch (final RuntimeException e) {
                    LiveForgeMods.LOGGER.error("Creating {} again failed", entry.getKey().identifier(), e);
                    warnings.add("Could not create " + entry.getKey().identifier() + " again: " + LiveModLoad.rootMessage(e)
                            + ". It comes back at the next start");
                }
            }
            for (final Map.Entry<ServerPlayer, Parked> entry : parked.entrySet()) {
                final ServerPlayer player = entry.getKey();
                final Parked where = entry.getValue();
                if (player.hasDisconnected()) {
                    continue;
                }
                final Abilities abilities = player.getAbilities();
                abilities.invulnerable = where.invulnerable();
                abilities.mayfly = where.mayfly();
                abilities.flying = where.flying();
                final ServerLevel level = server.getLevel(where.dimension());
                if (level == null) {
                    player.onUpdateAbilities();
                    continue;
                }
                final double y = Math.clamp(where.position().y, level.getMinY(), level.getMaxY() + 1.0);
                move(player, level, new Vec3(where.position().x, y, where.position().z), where.yRot(), where.xRot());
                player.resetFallDistance();
            }
        }

        private void commit() {
            final Map<MappedRegistry<?>, List<Held<?>>> byRegistry = new LinkedHashMap<>();
            for (final Held<?> held : entries) {
                byRegistry.computeIfAbsent(held.registry(), k -> new ArrayList<>()).add(held);
            }
            byRegistry.values().forEach(Rebuild::commit);
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void commit(final List<Held<?>> group) {
            final MappedRegistry registry = group.getFirst().registry();
            final MappedRegistry client = group.getFirst().clientRegistry();
            final Map values = new LinkedHashMap<>();
            final Map clientValues = new LinkedHashMap<>();
            final Map infos = new LinkedHashMap<>();
            for (final Held held : group) {
                values.put(held.key(), held.value());
                infos.put(held.key(), held.info());
                if (held.clientValue() != null) {
                    clientValues.put(held.key(), held.clientValue());
                }
            }
            LiveDynamicRegistries.commitTo(registry, values, Map.of(), infos, null);
            if (client != null && !clientValues.isEmpty()) {
                LiveDynamicRegistries.commitTo(client, clientValues, Map.of(), infos, null);
            }
        }

        private List<ServerPlayer> playersInside() {
            final List<ServerPlayer> players = new ArrayList<>();
            for (final ResourceKey<Level> dimension : dimensions) {
                final ServerLevel level = server.getLevel(dimension);
                if (level != null) {
                    players.addAll(level.players());
                }
            }
            return players;
        }

        private @Nullable ServerLevel parkingLevel() {
            final ServerLevel overworld = server.overworld();
            if (overworld != null && !dimensions.contains(overworld.dimension())) {
                return overworld;
            }
            for (final ServerLevel level : server.getAllLevels()) {
                if (!dimensions.contains(level.dimension())) {
                    return level;
                }
            }
            return null;
        }

        private boolean isHost(final ServerPlayer player) {
            return !server.isDedicatedServer() && server.isSingleplayerOwner(player.nameAndId());
        }

        private String names() {
            return String.join(", ", dimensions.stream().map(key -> key.identifier().toString()).toList());
        }

        void tellOperators(final String message) {
            LiveForgeMods.LOGGER.warn(message);
            for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (server.getPlayerList().isOp(player.nameAndId())) {
                    player.sendSystemMessage(Component.literal(message));
                }
            }
        }
    }

    static void move(final ServerPlayer player, final ServerLevel to, final Vec3 position, final float yRot, final float xRot) {
        final ServerLevel from = player.level();
        final PlayerList list = to.getServer().getPlayerList();
        player.stopRiding();
        player.ejectPassengers();
        Access.setBoolean(CHANGING_DIMENSION, player, true);
        final LevelData data = to.getLevelData();
        player.connection.send(new ClientboundRespawnPacket(player.createCommonSpawnInfo(to), ClientboundRespawnPacket.KEEP_ALL_DATA));
        player.connection.send(new ClientboundChangeDifficultyPacket(data.getDifficulty(), data.isDifficultyLocked()));
        list.sendPlayerPermissionLevel(player);
        from.removePlayerImmediately(player, Entity.RemovalReason.CHANGED_DIMENSION);
        player.revive();
        player.setServerLevel(to);
        player.connection.teleport(new PositionMoveRotation(position, Vec3.ZERO, yRot, xRot), Set.of());
        player.connection.resetPosition();
        to.addDuringTeleport(player);
        player.stopUsingItem();
        player.connection.send(new ClientboundPlayerAbilitiesPacket(player.getAbilities()));
        list.sendLevelInfo(player, to);
        list.sendAllPlayerInfo(player);
        list.sendActivePlayerEffects(player);
        player.sendPostEffects();
        player.resetSentInfo();
    }
}
