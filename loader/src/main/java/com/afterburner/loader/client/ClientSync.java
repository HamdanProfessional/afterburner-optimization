package com.afterburner.loader.client;

import com.afterburner.loader.AfterburnerLoader;
import com.afterburner.loader.content.ContentManager;
import com.afterburner.loader.network.AfterburnerNetwork;
import com.afterburner.loader.network.AfterburnerNetwork.Transfer;
import com.afterburner.loader.pack.GeneratedPacks;
import com.afterburner.loader.pack.PackOutput;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public final class ClientSync {
    private static final Map<Byte, Assembly> ASSEMBLIES = new HashMap<>();

    private static final class Assembly {
        private final int id;
        private final byte[][] parts;
        private int received;
        private long size;

        private Assembly(final int id, final int total) {
            this.id = id;
            this.parts = new byte[total][];
        }
    }

    private ClientSync() {}

    public static void init() {
        AfterburnerNetwork.setClientHandler(ClientSync::receive);
        ContentManager.get().setClientProvider(ClientSync::registries);
        com.afterburner.loader.service.WorldControlImpl.setClientLevel(() -> Minecraft.getInstance().level);
    }

    private static HolderLookup.Provider registries() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            return minecraft.level.registryAccess();
        }
        return minecraft.getConnection() != null ? minecraft.getConnection().registryAccess() : null;
    }

    private static void receive(final Transfer transfer) {
        if (transfer.total() <= 0 || transfer.total() > 4096 || transfer.index() < 0
                || transfer.index() >= transfer.total()) {
            return;
        }
        Assembly assembly = ASSEMBLIES.get(transfer.kind());
        if (assembly == null || assembly.id != transfer.id() || assembly.parts.length != transfer.total()) {
            assembly = new Assembly(transfer.id(), transfer.total());
            ASSEMBLIES.put(transfer.kind(), assembly);
        }
        if (assembly.parts[transfer.index()] == null) {
            assembly.parts[transfer.index()] = transfer.data();
            assembly.received++;
            assembly.size += transfer.data().length;
        }
        final long limit = transfer.kind() == AfterburnerNetwork.ASSETS ? GeneratedPacks.MAX_REMOTE_ASSETS
                : AfterburnerNetwork.MAX_BINDINGS;
        if (assembly.size > limit) {
            AfterburnerLoader.LOGGER.error("Hot content transfer from the server is too large, ignoring it");
            ASSEMBLIES.remove(transfer.kind());
            return;
        }
        if (assembly.received < assembly.parts.length) {
            return;
        }
        ASSEMBLIES.remove(transfer.kind());
        final ByteArrayOutputStream joined = new ByteArrayOutputStream((int) assembly.size);
        for (final byte[] part : assembly.parts) {
            joined.writeBytes(part);
        }
        apply(transfer.kind(), joined.toByteArray());
    }

    private static void apply(final byte kind, final byte[] payload) {
        try {
            if (kind == AfterburnerNetwork.BINDINGS) {
                ContentManager.get().applyRemote(AfterburnerNetwork.decodeBindings(payload));
            } else if (kind == AfterburnerNetwork.ASSETS) {
                GeneratedPacks.setRemoteAssets(PackOutput.unzip(payload, GeneratedPacks.MAX_REMOTE_ASSETS));
            } else if (kind == AfterburnerNetwork.WORLD_ENTRIES) {
                com.afterburner.loader.forge.HotWorldEntries.applyRemote(payload);
            }
        } catch (final IOException | RuntimeException e) {
            AfterburnerLoader.LOGGER.error("Could not apply hot content sent by the server", e);
        }
    }

    public static void onLeave() {
        ASSEMBLIES.clear();
        ContentManager.get().leaveRemote();
        GeneratedPacks.clearRemoteAssets();
    }
}
