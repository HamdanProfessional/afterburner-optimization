package com.afterburner.loader.forge;

import com.afterburner.loader.network.AfterburnerNetwork;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.loading.FMLEnvironment;

public final class HotWorldEntries {
    private static final long MAX_PAYLOAD = AfterburnerNetwork.MAX_BINDINGS;

    private static volatile boolean added;

    private HotWorldEntries() {
    }

    public record Applied(Set<String> files, int entries, int replaced, List<String> warnings) {
    }

    public static Applied apply(final MinecraftServer server, final String packId, final Set<String> files) {
        final boolean integratedClient = FMLEnvironment.dist.isClient() && !server.isDedicatedServer();
        try (CloseableResourceManager resources = LivePacks.openServerData(server.getPackRepository(), List.of(packId))) {
            final Set<String> packs = Set.of(packId);
            final LiveDynamicRegistries.Outcome outcome = integratedClient
                    ? LiveClient.withClientRegistries(client -> LiveDynamicRegistries.load(server, resources, packs, client, files::contains, true))
                    : LiveDynamicRegistries.load(server, resources, packs, null, files::contains, true);
            if (!outcome.synced().isEmpty()) {
                AfterburnerNetwork.sendWorldEntries(server, encode(outcome.synced()));
            }
            int count = 0;
            for (final List<Identifier> ids : outcome.added().values()) {
                count += ids.size();
            }
            if (count > 0 || outcome.replaced() > 0) {
                added = true;
            }
            return new Applied(outcome.appliedFiles(), count, outcome.replaced(), outcome.warnings());
        } catch (final RuntimeException | LinkageError e) {
            LiveForgeMods.LOGGER.error("Adding hot world-registry entries to the running game failed", e);
            return new Applied(Set.of(), 0, 0, List.of("Adding them to the running game failed: " + LiveModLoad.rootMessage(e)));
        }
    }

    public static void afterReload(final MinecraftServer server) {
        if (!added) {
            return;
        }
        added = false;
        final List<String> warnings = new ArrayList<>();
        final List<ResourceKey<Level>> created = LiveDynamicRegistries.afterReload(server, warnings);
        if (!created.isEmpty() && FMLEnvironment.dist.isClient() && !server.isDedicatedServer()) {
            LiveClient.addLevelsLater(created);
        }
        for (final String warning : warnings) {
            LiveForgeMods.LOGGER.warn("Hot world-registry entries: {}", warning);
        }
    }

    private static byte[] encode(final List<LiveDynamicRegistries.SyncedEntry> entries) {
        final ListTag list = new ListTag();
        for (final LiveDynamicRegistries.SyncedEntry entry : entries) {
            final CompoundTag tag = new CompoundTag();
            tag.putString("registry", entry.registry().identifier().toString());
            tag.putString("id", entry.id().toString());
            tag.put("value", entry.value());
            list.add(tag);
        }
        final CompoundTag root = new CompoundTag();
        root.put("entries", list);
        try {
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(root, bytes);
            return bytes.toByteArray();
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void applyRemote(final byte[] payload) throws IOException {
        final CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(payload), NbtAccounter.create(MAX_PAYLOAD));
        final List<LiveDynamicRegistries.SyncedEntry> entries = new ArrayList<>();
        for (final Tag element : root.getListOrEmpty("entries")) {
            if (!(element instanceof CompoundTag tag)) {
                continue;
            }
            final Identifier registry = Identifier.tryParse(tag.getStringOr("registry", ""));
            final Identifier id = Identifier.tryParse(tag.getStringOr("id", ""));
            final Tag value = tag.get("value");
            if (registry == null || id == null || value == null) {
                throw new IOException("Malformed world-registry entry from the server: " + tag);
            }
            final ResourceKey<? extends Registry<?>> key = ResourceKey.createRegistryKey(registry);
            entries.add(new LiveDynamicRegistries.SyncedEntry(key, id, value));
        }
        LiveClient.applyRemoteEntries(entries);
    }
}
