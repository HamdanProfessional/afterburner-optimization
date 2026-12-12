package com.afterburner.client.network;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.LinkCodec;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLevelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChunkLinkClient {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final String MODE = System.getProperty("afterburner.chunkLinkMode", "");
	private static final boolean CACHE = MODE.isEmpty() && Features.CHUNK_CACHE.enabled();
	private static final String LETTER = MODE.equals("plain") ? "p" : MODE.equals("verify") ? "v" : CACHE ? "c" : "l";

	private static final int NO_LIGHT_BYTES = 6;
	private static ClientLevel manifestFor;
	private static final AtomicInteger WHOLE = new AtomicInteger(), REFERENCED = new AtomicInteger(), ASKED_AGAIN = new AtomicInteger();

	private ChunkLinkClient() {
	}

	public static void init() {
		if (!Features.CHUNK_LINK.enabled()) return;
		ClientPlayNetworking.registerGlobalReceiver(ChunkLink.ChunkPayload.TYPE, (payload, context) -> receive(context.client(), payload.blob(), 0, false));
		ClientPlayNetworking.registerGlobalReceiver(ChunkLink.Reference.TYPE, (payload, context) -> reference(context.client(), payload));
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> {
			if (client.isLocalServer()) return;
			if (MixinFailures.failed(Features.CHUNK_LINK)) return;
			listener.send(new ServerboundCustomPayloadPacket(ChunkLink.hello(LETTER.charAt(0))));
			LOGGER.info("Sent the chunk link hello");
			manifestFor = null;
			sendManifest(client);
		});
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
			if (client.isLocalServer()) return;
			LOGGER.info("Chunk link: {} chunks came whole, {} were read from the disk on a reference, {} had to be asked for again",
					WHOLE.getAndSet(0), REFERENCED.getAndSet(0), ASKED_AGAIN.getAndSet(0));
		});
		ClientLevelEvents.AFTER_CLIENT_LEVEL_CHANGE.register((client, level) -> {
			if (!client.isLocalServer() && client.getConnection() != null && !MixinFailures.failed(Features.CHUNK_LINK)) sendManifest(client);
		});
		LightCompute.init();
		LOGGER.info("Chunk link is on, asking servers for chunks with hello {}{}", ChunkLink.helloPrefix(), LETTER);
	}

	private static void sendManifest(Minecraft client) {
		ClientLevel level = client.level;
		if (!CACHE || level == null || level == manifestFor) return;
		manifestFor = level;
		String server = client.getCurrentServer() != null ? client.getCurrentServer().ip : "unknown";
		ChunkCache.open(client, server, level.dimension().identifier().toString(), () -> {
			byte[] manifest = ChunkCache.manifest();
			client.execute(() -> {
				ClientPacketListener listener = client.getConnection();
				if (listener != null && client.level == level) {
					listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Manifest(manifest)));
					LOGGER.info("Told the server of {} kept chunks", (manifest.length - 4) / 16);
				}
			});
		});
	}

	private static void reference(Minecraft client, ChunkLink.Reference reference) {
		byte[] blob = ChunkCache.read(reference.x(), reference.z(), reference.hash());
		if (blob != null && receive(client, blob, reference.hash(), true)) {
			REFERENCED.incrementAndGet();
		} else {
			ASKED_AGAIN.incrementAndGet();
			ClientPacketListener listener = client.getConnection();
			if (listener != null) listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Need(reference.x(), reference.z())));
		}
	}

	private static boolean receive(Minecraft client, byte[] blob, long expected, boolean fromDisk) {
		ClientPacketListener listener = client.getConnection();
		if (listener == null || client.level == null) return true;
		if (blob.length > ChunkCache.MOST_BYTES) {
			LOGGER.warn("A chunk of the chunk link is {} bytes, ignored", blob.length);
			return !fromDisk;
		}
		try {
			LinkCodec.Unpacked unpacked = LinkCodec.unpack(blob);
			long hash = LinkCodec.hash(unpacked.bytes());
			if (fromDisk && hash != expected) return false;
			byte[] bytes = unpacked.bytes();
			boolean noLight = (unpacked.flags() & LinkCodec.FLAG_NO_LIGHT) != 0, verify = (unpacked.flags() & LinkCodec.FLAG_VERIFY) != 0;
			ClientLevel level = client.level;
			RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), listener.registryAccess());
			int x = buffer.readInt(), z = buffer.readInt();
			if (verify) {
				new ClientboundLevelChunkPacketData(buffer, x, z);
				int end = buffer.readerIndex();
				LightCompute.expect(level, x, z, new ClientboundLightUpdatePacketData(buffer, x, z));
				bytes = Arrays.copyOf(bytes, end + NO_LIGHT_BYTES);
			} else if (noLight) {
				bytes = Arrays.copyOf(bytes, bytes.length + NO_LIGHT_BYTES);
			}
			listener.handleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket.STREAM_CODEC
					.decode(new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), listener.registryAccess())));
			if (noLight || verify) LightCompute.chunkLoaded(level, x, z);
			if (CACHE && noLight && !fromDisk) ChunkCache.store(x, z, hash, blob);
			if (!fromDisk) WHOLE.incrementAndGet();
			return true;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read a chunk of the chunk link", e);
			return !fromDisk;
		}
	}
}
