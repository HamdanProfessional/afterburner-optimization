package com.afterburner.loader.network;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.content.ContentRegistration;
import com.afterburner.loader.content.SlotConfig;
import com.afterburner.loader.pack.GeneratedPacks;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.event.network.GatherLoginConfigurationTasksEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.ConnectionType;
import net.minecraftforge.network.NetworkContext;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import net.minecraftforge.network.config.SimpleConfigurationTask;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class AfterburnerNetwork {
    public static final byte BINDINGS = 0;
    public static final byte ASSETS = 1;
    public static final byte WORLD_ENTRIES = 2;
    private static final int CHUNK = 512 * 1024;
    public static final long MAX_BINDINGS = 32L * 1024 * 1024;
    private static final Gson GSON = new Gson();

    public record Transfer(byte kind, int id, int index, int total, byte[] data) {
        static final StreamCodec<RegistryFriendlyByteBuf, Transfer> STREAM_CODEC = StreamCodec.of(
                (buf, transfer) -> {
                    buf.writeByte(transfer.kind);
                    buf.writeVarInt(transfer.id);
                    buf.writeVarInt(transfer.index);
                    buf.writeVarInt(transfer.total);
                    buf.writeByteArray(transfer.data);
                },
                buf -> new Transfer(buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                        buf.readByteArray(CHUNK)));
    }

    public record PoolSizes(Map<String, Integer> sizes) {
        private static final int MAX_POOLS = 64;
        static final StreamCodec<FriendlyByteBuf, PoolSizes> STREAM_CODEC = StreamCodec.of(
                (buf, message) -> {
                    buf.writeVarInt(message.sizes.size());
                    message.sizes.forEach((pool, size) -> {
                        buf.writeUtf(pool, 64);
                        buf.writeVarInt(size);
                    });
                },
                buf -> {
                    final int count = buf.readVarInt();
                    if (count < 0 || count > MAX_POOLS) {
                        throw new IllegalArgumentException("Bad slot pool count " + count);
                    }
                    final Map<String, Integer> sizes = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        sizes.put(buf.readUtf(64), buf.readVarInt());
                    }
                    return new PoolSizes(sizes);
                });
    }

    private static final ConfigurationTask.Type POOL_SIZES_TASK =
            new ConfigurationTask.Type(AfterburnerLoader.MODID + ":slot_pools");

    private static volatile Consumer<Transfer> clientHandler = transfer -> {
    };
    private static @Nullable SimpleChannel channel;

    private static int nextTransferId;
    private static int sentBindingRevision = -1;
    private static @Nullable String sentAssetsSignature;
    private static long sentAssetsHash;
    private static int tickCounter;

    private AfterburnerNetwork() {}

    public static void init() {
        channel = ChannelBuilder.named(Identifier.fromNamespaceAndPath(AfterburnerLoader.MODID, "sync"))
                .networkProtocolVersion(2)
                .optional()
                .simpleChannel()
                .configuration()
                .clientbound()
                .add(PoolSizes.class, PoolSizes.STREAM_CODEC, AfterburnerNetwork::checkPoolSizes)
                .play()
                .clientbound()
                .addMain(Transfer.class, Transfer.STREAM_CODEC, (transfer, context) -> clientHandler.accept(transfer))
                .build();
        GatherLoginConfigurationTasksEvent.BUS.addListener(Priority.HIGH, AfterburnerNetwork::addPoolSizesTask);
    }

    private static void addPoolSizesTask(final GatherLoginConfigurationTasksEvent event) {
        final var connection = event.getConnection();
        final SlotConfig sizes = ContentRegistration.registeredSizes();
        if (channel == null || sizes == null || !ContentRegistration.hasPools() || connection.isMemoryConnection()
                || NetworkContext.get(connection).getType() != ConnectionType.MODDED) {
            return;
        }
        final PoolSizes message = new PoolSizes(sizes.asMap());
        event.addTask(new SimpleConfigurationTask(POOL_SIZES_TASK, context -> channel.send(message, context.getConnection())));
    }

    private static void checkPoolSizes(final PoolSizes message, final CustomPayloadEvent.Context context) {
        context.setPacketHandled(true);
        final SlotConfig registered = ContentRegistration.registeredSizes();
        if (registered == null) {
            return;
        }
        final Map<String, Integer> mine = registered.asMap();
        final Map<String, Integer> needed = new LinkedHashMap<>();
        final StringBuilder pools = new StringBuilder();
        message.sizes().forEach((pool, size) -> {
            final Integer have = mine.get(pool);
            if (have != null && have < size) {
                needed.put(pool, size);
                pools.append(pools.isEmpty() ? "" : ", ").append(pool).append(' ').append(have).append(" < ").append(size);
            }
        });
        if (needed.isEmpty()) {
            return;
        }
        final boolean raised = SlotConfig.raiseTo(needed);
        AfterburnerLoader.LOGGER.warn("The server has bigger content slot pools than this game ({}); {}", pools,
                raised ? "raised them in " + SlotConfig.file() + ", restart to join" : "they exceed what this version allows");
        context.getConnection().disconnect(raised && !ContentRegistration.hasPools()
                ? Component.translatableWithFallback(AfterburnerLoader.MODID + ".disconnect.slot_pools_off",
                        "This server runs Afterburner hot mods, which need content slots that your game sets up when it "
                                + "starts. They are turned on now; restart Minecraft and join again.")
                : raised
                ? Component.translatableWithFallback(AfterburnerLoader.MODID + ".disconnect.slot_pools",
                        "This server has more Afterburner content slots than your game (%s). Your slot settings were "
                                + "raised to match; restart Minecraft and join again.", pools.toString())
                : Component.translatableWithFallback(AfterburnerLoader.MODID + ".disconnect.slot_pools_too_big",
                        "This server has more Afterburner content slots (%s) than this version of Afterburner Loader "
                                + "allows. Update Afterburner Loader to join.", pools.toString()));
    }

    public static void setClientHandler(final Consumer<Transfer> handler) {
        clientHandler = Objects.requireNonNull(handler);
    }

    private static boolean isRemote(final ServerPlayer player) {
        final SimpleChannel current = channel;
        return player.connection != null && !player.connection.getConnection().isMemoryConnection()
                && current != null && current.isRemotePresent(player.connection.getConnection());
    }

    private static List<ServerPlayer> remotePlayers(final MinecraftServer server) {
        final List<ServerPlayer> players = new ArrayList<>();
        for (final ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (isRemote(player)) {
                players.add(player);
            }
        }
        return players;
    }

    public static void onPlayerJoin(final ServerPlayer player) {
        if (channel == null || !com.afterburner.loader.Config.syncToClients || !isRemote(player)) {
            return;
        }
        try {
            send(List.of(player), BINDINGS, bindingsPayload());
            send(List.of(player), ASSETS, GeneratedPacks.serverAssetsZip());
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.error("Could not sync hot content to {}", player.getName().getString(), e);
        }
    }

    public static void tick(final MinecraftServer server) {
        if (channel == null || ++tickCounter % 20 != 0) {
            return;
        }
        if (!com.afterburner.loader.Config.syncToClients) {
            sentBindingRevision = -1;
            sentAssetsSignature = null;
            sentAssetsHash = 0;
            return;
        }
        final int bindingRevision = ContentManager.get().bindingRevision();
        final String assetsSignature = GeneratedPacks.signature();
        final boolean bindingsChanged = bindingRevision != sentBindingRevision;
        final boolean assetsChanged = !assetsSignature.equals(sentAssetsSignature);
        sentBindingRevision = bindingRevision;
        sentAssetsSignature = assetsSignature;
        if (!bindingsChanged && !assetsChanged) {
            return;
        }
        final List<ServerPlayer> players = remotePlayers(server);
        if (players.isEmpty()) {
            return;
        }
        try {
            if (bindingsChanged) {
                send(players, BINDINGS, bindingsPayload());
            }
            if (assetsChanged) {
                final byte[] zip = GeneratedPacks.serverAssetsZip();
                final long hash = (long) Arrays.hashCode(zip) << 32 | zip.length;
                if (hash != sentAssetsHash) {
                    sentAssetsHash = hash;
                    send(players, ASSETS, zip);
                }
            }
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.error("Could not sync hot content changes", e);
        }
    }

    public static void sendWorldEntries(final MinecraftServer server, final byte[] payload) {
        final SimpleChannel current = channel;
        if (current == null) {
            return;
        }
        final List<ServerPlayer> players = new ArrayList<>();
        for (final ServerPlayer player : remotePlayers(server)) {
            if (current.isRemotePresent(player.connection.getConnection())) {
                players.add(player);
            }
        }
        if (!players.isEmpty()) {
            send(players, WORLD_ENTRIES, payload);
        }
    }

    private static byte[] bindingsPayload() throws IOException {
        final String json = GSON.toJson(ContentManager.get().remoteBindings());
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return bytes.toByteArray();
    }

    private static void send(final List<ServerPlayer> players, final byte kind, final byte[] payload) {
        final SimpleChannel current = channel;
        if (current == null) {
            return;
        }
        final int id = ++nextTransferId;
        final int total = Math.max(1, (payload.length + CHUNK - 1) / CHUNK);
        for (int index = 0; index < total; index++) {
            final int from = index * CHUNK;
            final byte[] data = Arrays.copyOfRange(payload, from, Math.min(payload.length, from + CHUNK));
            final Transfer transfer = new Transfer(kind, id, index, total, data);
            for (final ServerPlayer player : players) {
                current.send(transfer, PacketDistributor.PLAYER.with(player));
            }
        }
    }

    public static List<ContentManager.RemoteBinding> decodeBindings(final byte[] payload) throws IOException {
        final byte[] json;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(payload))) {
            json = gzip.readNBytes((int) MAX_BINDINGS);
        }
        final List<ContentManager.RemoteBinding> bindings = GSON.fromJson(new String(json, StandardCharsets.UTF_8),
                new TypeToken<List<ContentManager.RemoteBinding>>() { }.getType());
        return bindings == null ? List.of() : bindings;
    }
}
