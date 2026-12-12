package com.afterburner.client.network;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.network.ChunkLink;
import com.afterburner.network.LinkCodec;
import com.afterburner.network.SectionLink;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.DiscardedPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.stream.Collectors;
import java.util.BitSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChunkLinkClient {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final String MODE = System.getProperty("afterburner.chunkLinkMode", "");
	private static final boolean CACHE = MODE.isEmpty() && Features.CHUNK_CACHE.enabled();
	private static final int MOST_FRAME = 1048576;
	private static final boolean SECTIONS = CACHE && Features.CHUNK_SECTIONS.enabled();
	private static final String LETTER = MODE.equals("plain") ? "p" : MODE.equals("verify") ? "v" : CACHE ? "c" : "l";

	public record Frame(ResourceLocation id, byte[] bytes) implements CustomPacketPayload {
		@Override
		public Type<Frame> type() {
			return new Type<>(id);
		}
	}

	public static StreamCodec<FriendlyByteBuf, Frame> codec(ResourceLocation id, int max) {
		return CustomPacketPayload.codec((frame, buffer) -> buffer.writeBytes(frame.bytes), buffer -> {
			int length = buffer.readableBytes();
			if (length > max) throw new IllegalArgumentException(id + " is " + length + " bytes, at most " + max);
			byte[] bytes = new byte[length];
			buffer.readBytes(bytes);
			return new Frame(id, bytes);
		});
	}

	public static boolean isFrame(ResourceLocation id) {
		return id.equals(ChunkLink.CHUNK) || id.equals(ChunkLink.REFERENCE) || (SECTIONS && (id.equals(ChunkLink.SECTION_CHUNK) || id.equals(ChunkLink.SECTION_REFERENCE) || id.equals(ChunkLink.SECTION_CAPS)));
	}

	private static final EnumSet<Heightmap.Types> SENT_HEIGHTMAPS = Arrays.stream(Heightmap.Types.values())
			.filter(Heightmap.Types::sendToClient).collect(Collectors.toCollection(() -> EnumSet.noneOf(Heightmap.Types.class)));
	private static final ClientboundLightUpdatePacketData NO_LIGHT = new ClientboundLightUpdatePacketData(
			new FriendlyByteBuf(Unpooled.wrappedBuffer(new byte[6])), 0, 0);
	private static ClientLevel manifestFor;
	private static boolean helloSent;
	private static volatile boolean sectionServer;
	private static final Map<Long, Integer> ASKS = new ConcurrentHashMap<>();
	private static final Map<Long, Long> WAITING = new ConcurrentHashMap<>();
	private static final long WAIT_MILLIS = 10000;
	private static final int MAX_ASKS = 3;
	private static final AtomicInteger WHOLE = new AtomicInteger(), REFERENCED = new AtomicInteger(), PARTIAL = new AtomicInteger(), ASKED_AGAIN = new AtomicInteger();

	private ChunkLinkClient() {
	}

	public static void init() {
		if (!Features.CHUNK_LINK.enabled()) return;
		for (ResourceLocation id : new ResourceLocation[] {ChunkLink.CHUNK, ChunkLink.REFERENCE, ChunkLink.SECTION_CHUNK, ChunkLink.SECTION_REFERENCE, ChunkLink.SECTION_CAPS}) {
			if (isFrame(id)) PayloadTypeRegistry.playS2C().register(new CustomPacketPayload.Type<Frame>(id), codec(id, MOST_FRAME));
		}
		ClientPlayConnectionEvents.JOIN.register((listener, sender, client) -> hello(client, listener.getConnection()));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> {
			helloSent = false;
			if (client.isLocalServer()) return;
			LOGGER.info("Chunk link: {} chunks came whole, {} were read from the disk on a reference, {} were made from the disk and some sections sent, {} had to be asked for again",
					WHOLE.getAndSet(0), REFERENCED.getAndSet(0), PARTIAL.getAndSet(0), ASKED_AGAIN.getAndSet(0));
		});
		LightCompute.init();
		LOGGER.info("Chunk link is on, asking servers for chunks with hello {}{}", ChunkLink.helloPrefix(), LETTER);
	}

	private static void hello(Minecraft client, Connection connection) {
		if (client.isLocalServer()) return;
		if (MixinFailures.failed(Features.CHUNK_LINK)) return;
		connection.send(hello(LETTER.charAt(0)));
		if (Features.LINK_HEIGHTMAPS.enabled()) connection.send(hello('h'));
		LOGGER.info("Sent the chunk link hello");
		helloSent = true;
		manifestFor = null;
		sectionServer = false;
		ASKS.clear();
		WAITING.clear();
		if (SECTIONS) {
			connection.send(hello('s'));
			connection.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.MANIFEST, new byte[4])));
		}
		sendManifest(client);
	}

	private static ServerboundCustomPayloadPacket hello(char letter) {
		return new ServerboundCustomPayloadPacket(new DiscardedPayload(Afterburner.id(ChunkLink.helloPrefix() + letter)));
	}

	public static void levelChanged(Minecraft client) {
		if (helloSent && !client.isLocalServer() && client.getConnection() != null && !MixinFailures.failed(Features.CHUNK_LINK)) sendManifest(client);
	}

	private static void sendManifest(Minecraft client) {
		ClientLevel level = client.level;
		if (!CACHE || level == null || level == manifestFor) return;
		manifestFor = level;
		String server = client.getCurrentServer() != null ? client.getCurrentServer().ip : "unknown";
		String dimension = level.dimension().location().toString();
		if (SECTIONS) {
			SectionCache.open(client, server, () -> {
				byte[] manifest = SectionCache.manifest(dimension);
				client.execute(() -> {
					ClientPacketListener listener = client.getConnection();
					if (listener != null && client.level == level) {
						listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.SECTION_MANIFEST, manifest)));
						LOGGER.info("Told the server of {} chunks kept by section", (manifest.length - 4) / 16);
					}
				});
			});
			return;
		}
		ChunkCache.open(client, server, dimension, () -> {
			byte[] manifest = ChunkCache.manifest();
			client.execute(() -> {
				ClientPacketListener listener = client.getConnection();
				if (listener != null && client.level == level) {
					listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.MANIFEST, manifest)));
					LOGGER.info("Told the server of {} kept chunks", (manifest.length - 4) / 16);
				}
			});
		});
	}

	public static void handle(Minecraft client, Frame frame) {
		if (frame.id().equals(ChunkLink.CHUNK)) {
			receive(client, frame.bytes(), 0, false);
		} else if (frame.id().equals(ChunkLink.SECTION_CAPS)) {
			sectionServer = true;
		} else if (frame.id().equals(ChunkLink.SECTION_CHUNK)) {
			if (frame.bytes().length < 8) return;
			var buffer = Unpooled.wrappedBuffer(frame.bytes());
			int x = buffer.readInt(), z = buffer.readInt();
			byte[] blob = new byte[buffer.readableBytes()];
			buffer.readBytes(blob);
			sectionChunk(client, x, z, blob);
		} else if (frame.id().equals(ChunkLink.SECTION_REFERENCE)) {
			if (frame.bytes().length != 16) return;
			var buffer = Unpooled.wrappedBuffer(frame.bytes());
			sectionReference(client, buffer.readInt(), buffer.readInt(), buffer.readLong());
		} else if (frame.bytes().length == 16) {
			var buffer = Unpooled.wrappedBuffer(frame.bytes());
			reference(client, buffer.readInt(), buffer.readInt(), buffer.readLong());
		}
	}

	private static void workOutHeightmaps(ClientLevel level, int x, int z) {
		LevelChunk chunk = level.getChunkSource().getChunk(x, z, false);
		if (chunk != null) Heightmap.primeHeightmaps(chunk, SENT_HEIGHTMAPS);
	}

	private static void reference(Minecraft client, int x, int z, long hash) {
		byte[] blob = ChunkCache.read(x, z, hash);
		if (blob == null || !receive(client, blob, hash, true)) {
			ClientPacketListener listener = client.getConnection();
			if (listener != null) {
				byte[] need = ByteBuffer.allocate(8).putInt(x).putInt(z).array();
				listener.send(new ServerboundCustomPayloadPacket(new ChunkLink.Message(ChunkLink.NEED, need)));
			}
		}
	}

	private static boolean receive(Minecraft client, byte[] blob, long expected, boolean fromDisk) {
		ClientPacketListener listener = client.getConnection();
		if (listener == null || client.level == null) return true;
		if (fromDisk && blob.length > ChunkCache.MOST_BYTES) {
			LOGGER.warn("A cached chunk of the chunk link is {} bytes, asked for again", blob.length);
			return false;
		}
		try {
			LinkCodec.Unpacked unpacked = LinkCodec.unpack(blob);
			long hash = LinkCodec.hash(unpacked.bytes());
			if (fromDisk && hash != expected) return false;
			deliver(client, unpacked.bytes(), unpacked.flags());
			boolean noLight = (unpacked.flags() & LinkCodec.FLAG_NO_LIGHT) != 0;
			if (SECTIONS) {
				long place = ChunkPos.asLong(readInt(unpacked.bytes(), 0), readInt(unpacked.bytes(), 4));
				ASKS.remove(place);
				WAITING.remove(place);
				if (noLight && !fromDisk && sectionServer && client.level != null) SectionCache.rememberWhole(client.level.dimension().location().toString(), unpacked.bytes());
			} else if (CACHE && noLight && !fromDisk) {
				ChunkCache.store(readInt(unpacked.bytes(), 0), readInt(unpacked.bytes(), 4), hash, blob);
			}
			if (!fromDisk) WHOLE.incrementAndGet();
			return true;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not read a chunk of the chunk link", e);
			return !fromDisk;
		}
	}

	private static int readInt(byte[] bytes, int at) {
		return (bytes[at] & 0xFF) << 24 | (bytes[at + 1] & 0xFF) << 16 | (bytes[at + 2] & 0xFF) << 8 | bytes[at + 3] & 0xFF;
	}

	private static void deliver(Minecraft client, byte[] body, int flags) throws IOException {
		ClientPacketListener listener = client.getConnection();
		RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(body), listener.registryAccess());
		int x = buffer.readInt(), z = buffer.readInt();
		ClientboundLevelChunkPacketData chunk = new ClientboundLevelChunkPacketData(buffer, x, z);
		boolean noLight = (flags & LinkCodec.FLAG_NO_LIGHT) != 0, verify = (flags & LinkCodec.FLAG_VERIFY) != 0;
		ClientboundLightUpdatePacketData light = noLight ? NO_LIGHT : new ClientboundLightUpdatePacketData(buffer, x, z);
		ClientLevel level = client.level;
		if (verify) {
			LightCompute.expect(level, x, z, light);
			light = NO_LIGHT;
		}
		RegistryFriendlyByteBuf whole = new RegistryFriendlyByteBuf(Unpooled.buffer(body.length + 16), listener.registryAccess());
		whole.writeInt(x);
		whole.writeInt(z);
		chunk.write(whole);
		light.write(whole);
		listener.handleLevelChunkWithLight(ClientboundLevelChunkWithLightPacket.STREAM_CODEC.decode(whole));
		if (chunk.getHeightmaps().isEmpty()) workOutHeightmaps(level, x, z);
		if (noLight || verify) LightCompute.chunkLoaded(level, x, z);
	}

	private static void sectionReference(Minecraft client, int x, int z, long hash) {
		resolved(client, x, z, SectionLink.fromReference(SectionCache.source(), hash));
	}

	private static void sectionChunk(Minecraft client, int x, int z, byte[] blob) {
		SectionLink.Outcome outcome = SectionLink.fromMessage(SectionCache.source(), blob);
		if (outcome.directory != null && (outcome.directory.x() != x || outcome.directory.z() != z)) {
			outcome.body = null;
			outcome.parts = null;
			outcome.missing = new int[0];
			outcome.whole = true;
		}
		if (outcome.whole) LOGGER.warn("Could not read a directory of the chunk link for chunk {}, {}, asking for the chunk whole", x, z);
		resolved(client, x, z, outcome);
	}

	private static void resolved(Minecraft client, int x, int z, SectionLink.Outcome outcome) {
		ClientPacketListener listener = client.getConnection();
		if (listener == null || client.level == null) return;
		long place = ChunkPos.asLong(x, z);
		String dimension = client.level.dimension().location().toString();
		SectionCache.learn(outcome.learned);
		if (outcome.body != null) {
			try {
				deliver(client, outcome.body, LinkCodec.FLAG_NO_LIGHT);
				SectionCache.remember(dimension, outcome.parts);
				ASKS.remove(place);
				WAITING.remove(place);
				if (outcome.learned.isEmpty()) REFERENCED.incrementAndGet();
				else PARTIAL.incrementAndGet();
				return;
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("Could not read a chunk made from kept sections", e);
				outcome.whole = true;
			}
		}
		ASKED_AGAIN.incrementAndGet();
		int asks = ASKS.merge(place, 1, Integer::sum);
		if (ASKS.size() > 4096) ASKS.clear();
		boolean whole = outcome.whole || asks > 2 || outcome.missing.length > ChunkLink.MAX_WANTED;
		listener.send(new ServerboundCustomPayloadPacket(ChunkLink.sectionNeedMessage(x, z, whole, whole ? new int[0] : outcome.missing)));
		waitFor(client, x, z, MAX_ASKS);
	}

	private static void waitFor(Minecraft client, int x, int z, int retries) {
		long place = ChunkPos.asLong(x, z);
		Long at = System.currentTimeMillis();
		WAITING.put(place, at);
		SectionCache.later(WAIT_MILLIS, () -> client.execute(() -> {
			ClientPacketListener now = client.getConnection();
			if (now == null || client.level == null || !WAITING.remove(place, at)) return;
			now.send(new ServerboundCustomPayloadPacket(ChunkLink.sectionNeedMessage(x, z, true, new int[0])));
			if (retries > 1) waitFor(client, x, z, retries - 1);
		}));
	}
}
