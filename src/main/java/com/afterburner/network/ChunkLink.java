package com.afterburner.network;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.SharedConstants;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ChunkLink {
	public static final Identifier CHUNK = Afterburner.id("chunk");
	public static final Identifier REFERENCE = Afterburner.id("chunkref");
	public static final Identifier MANIFEST = Afterburner.id("manifest");
	public static final Identifier NEED = Afterburner.id("need");
	public static final Identifier SECTION_REFERENCE = Afterburner.id("sref");
	public static final Identifier SECTION_CHUNK = Afterburner.id("schunk");
	public static final Identifier SECTION_MANIFEST = Afterburner.id("smanifest");
	public static final Identifier SECTION_NEED = Afterburner.id("sneed");
	public static final Identifier SECTION_CAPS = Afterburner.id("scaps");

	private static final int MAX_MANIFEST = 4096, MAX_KEPT = 40000, MAX_WHOLE = 4096;
	private static final int NEEDS_PER_SECOND = 64, SECTION_NEEDS_PER_SECOND = 64;
	private static final long PLAYER_NANOS = Long.getLong("afterburner.chunkLinkPlayerMillis", 400) * 1_000_000L,
			SERVER_NANOS = Long.getLong("afterburner.chunkLinkServerMillis", 1500) * 1_000_000L;
	private static final long WAIT_MILLIS = 8000;
	private static final int MAX_CHUNK_BYTES = 1 << 20;
	public static final int MAX_WANTED = 64;
	private static final long REQUEST_AGE_MILLIS = 60_000, MANIFEST_GAP_MILLIS = 1000;

	private static final AttributeKey<Boolean> HEIGHTMAPS = AttributeKey.valueOf("afterburner_link_heightmaps");
	private static final AttributeKey<Integer> MODE = AttributeKey.valueOf("afterburner_link");
	private static final AttributeKey<Map<Long, Long>> KEPT = AttributeKey.valueOf("afterburner_link_kept");
	private static final AttributeKey<Map<Long, Long>> SECTION_KEPT = AttributeKey.valueOf("afterburner_link_skept");
	private static final AttributeKey<Requests<int[]>> SECTION_WANTED = AttributeKey.valueOf("afterburner_link_swanted");
	private static final AttributeKey<Requests<Boolean>> WHOLE = AttributeKey.valueOf("afterburner_link_whole");
	private static final AttributeKey<Long> MANIFEST_AT = AttributeKey.valueOf("afterburner_link_manifest_at");
	private static final AttributeKey<Long> HELLO_AT = AttributeKey.valueOf("afterburner_link_hello_at");
	private static final AttributeKey<long[]> NEEDS = AttributeKey.valueOf("afterburner_link_needs");
	private static final AttributeKey<long[]> PACKED = AttributeKey.valueOf("afterburner_link_packed");
	private static final ThreadLocal<@Nullable ByteBuf> FRAME = new ThreadLocal<>();
	private static long serverSecond, serverNanos;

	private ChunkLink() {
	}

	public static String helloPrefix() {
		return "hello/" + LinkCodec.VERSION + "/" + SharedConstants.getCurrentVersion().protocolVersion() + "/";
	}

	public record ChunkPayload(byte[] blob) implements CustomPacketPayload {
		public static final Type<ChunkPayload> TYPE = new Type<>(CHUNK);
		public static final StreamCodec<RegistryFriendlyByteBuf, ChunkPayload> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeBytes(payload.blob),
				buffer -> new ChunkPayload(rest(buffer, TYPE.id(), MAX_CHUNK_BYTES)));

		@Override
		public Type<ChunkPayload> type() {
			return TYPE;
		}
	}

	public record Reference(int x, int z, long hash) implements CustomPacketPayload {
		public static final Type<Reference> TYPE = new Type<>(REFERENCE);
		public static final StreamCodec<RegistryFriendlyByteBuf, Reference> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeInt(payload.x).writeInt(payload.z).writeLong(payload.hash),
				buffer -> new Reference(buffer.readInt(), buffer.readInt(), buffer.readLong()));

		@Override
		public Type<Reference> type() {
			return TYPE;
		}
	}

	public record Manifest(byte[] bytes) implements CustomPacketPayload {
		public static final Type<Manifest> TYPE = new Type<>(MANIFEST);
		public static final StreamCodec<RegistryFriendlyByteBuf, Manifest> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeBytes(payload.bytes),
				buffer -> new Manifest(rest(buffer, TYPE.id(), 4 + 16 * MAX_MANIFEST)));

		@Override
		public Type<Manifest> type() {
			return TYPE;
		}
	}

	public record Need(int x, int z) implements CustomPacketPayload {
		public static final Type<Need> TYPE = new Type<>(NEED);
		public static final StreamCodec<RegistryFriendlyByteBuf, Need> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeInt(payload.x).writeInt(payload.z),
				buffer -> new Need(buffer.readInt(), buffer.readInt()));

		@Override
		public Type<Need> type() {
			return TYPE;
		}
	}

	public record SectionReference(int x, int z, long hash) implements CustomPacketPayload {
		public static final Type<SectionReference> TYPE = new Type<>(SECTION_REFERENCE);
		public static final StreamCodec<RegistryFriendlyByteBuf, SectionReference> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeInt(payload.x).writeInt(payload.z).writeLong(payload.hash),
				buffer -> new SectionReference(buffer.readInt(), buffer.readInt(), buffer.readLong()));

		@Override
		public Type<SectionReference> type() {
			return TYPE;
		}
	}

	public record SectionChunk(int x, int z, byte[] blob) implements CustomPacketPayload {
		public static final Type<SectionChunk> TYPE = new Type<>(SECTION_CHUNK);
		public static final StreamCodec<RegistryFriendlyByteBuf, SectionChunk> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeInt(payload.x).writeInt(payload.z).writeBytes(payload.blob),
				buffer -> new SectionChunk(buffer.readInt(), buffer.readInt(), rest(buffer, TYPE.id(), MAX_CHUNK_BYTES)));

		@Override
		public Type<SectionChunk> type() {
			return TYPE;
		}
	}

	public record SectionManifest(byte[] bytes) implements CustomPacketPayload {
		public static final Type<SectionManifest> TYPE = new Type<>(SECTION_MANIFEST);
		public static final StreamCodec<RegistryFriendlyByteBuf, SectionManifest> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> buffer.writeBytes(payload.bytes),
				buffer -> new SectionManifest(rest(buffer, TYPE.id(), 4 + 16 * MAX_MANIFEST)));

		@Override
		public Type<SectionManifest> type() {
			return TYPE;
		}
	}

	public record SectionNeed(int x, int z, boolean whole, int[] sections) implements CustomPacketPayload {
		public static final Type<SectionNeed> TYPE = new Type<>(SECTION_NEED);
		public static final StreamCodec<RegistryFriendlyByteBuf, SectionNeed> CODEC = CustomPacketPayload.codec(
				(payload, buffer) -> {
					buffer.writeInt(payload.x).writeInt(payload.z).writeBoolean(payload.whole);
					buffer.writeVarInt(payload.sections.length);
					for (int section : payload.sections) buffer.writeVarInt(section);
				},
				buffer -> {
					int x = buffer.readInt(), z = buffer.readInt();
					boolean whole = buffer.readBoolean();
					int n = buffer.readVarInt();
					if (n < 0 || n > MAX_WANTED) throw new IllegalArgumentException("sneed names " + n + " sections");
					int[] sections = new int[n];
					for (int i = 0; i < n; i++) sections[i] = buffer.readVarInt();
					return new SectionNeed(x, z, whole, sections);
				});

		@Override
		public Type<SectionNeed> type() {
			return TYPE;
		}
	}

	public record SectionCaps() implements CustomPacketPayload {
		public static final Type<SectionCaps> TYPE = new Type<>(SECTION_CAPS);
		public static final StreamCodec<RegistryFriendlyByteBuf, SectionCaps> CODEC = StreamCodec.unit(new SectionCaps());

		@Override
		public Type<SectionCaps> type() {
			return TYPE;
		}
	}

	public record Hello(Type<Hello> type) implements CustomPacketPayload {
	}

	private static final String LETTERS = "lcpvsh";
	private static final Map<Character, Hello> HELLOS = new ConcurrentHashMap<>();

	public static Hello hello(char letter) {
		return HELLOS.computeIfAbsent(letter, l -> new Hello(new CustomPacketPayload.Type<>(Afterburner.id(helloPrefix() + l))));
	}

	private static byte[] rest(ByteBuf buffer, Identifier id, int most) {
		int length = buffer.readableBytes();
		if (length > most) throw new IllegalArgumentException(id + " is " + length + " bytes, at most " + most);
		byte[] bytes = new byte[length];
		buffer.readBytes(bytes);
		return bytes;
	}

	private static boolean registered;

	public static synchronized void registerPayloads() {
		if (registered) return;
		registered = true;
		PayloadTypeRegistry.clientboundPlay().register(ChunkPayload.TYPE, ChunkPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Reference.TYPE, Reference.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Manifest.TYPE, Manifest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Need.TYPE, Need.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SectionReference.TYPE, SectionReference.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SectionChunk.TYPE, SectionChunk.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SectionCaps.TYPE, SectionCaps.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SectionManifest.TYPE, SectionManifest.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SectionNeed.TYPE, SectionNeed.CODEC);
		for (char letter : LETTERS.toCharArray()) {
			Hello hello = hello(letter);
			PayloadTypeRegistry.serverboundPlay().register(hello.type(), StreamCodec.unit(hello));
		}
	}

	public static boolean isHello(Identifier id) {
		return id.getNamespace().equals(Afterburner.MOD_ID) && id.getPath().startsWith("hello/");
	}

	public static boolean hello(Channel channel, Identifier id) {
		String path = id.getPath(), prefix = helloPrefix();
		if (!path.startsWith(prefix) || path.length() != prefix.length() + 1) return false;
		if (path.charAt(path.length() - 1) == 's') {
			Integer now = channel.attr(MODE).get();
			if (now == null || (now & LinkCodec.FLAG_CACHE) == 0) return false;
			boolean first = (now & LinkCodec.FLAG_SECTIONS) == 0;
			if (first) Afterburner.LOGGER.info("{} keeps chunks by section", channel.remoteAddress());
			channel.attr(MODE).set(now | LinkCodec.FLAG_SECTIONS);
			return first;
		}
		if (path.charAt(path.length() - 1) == 'h') {
			channel.attr(HEIGHTMAPS).set(Boolean.TRUE);
			return false;
		}
		int mode = switch (path.charAt(path.length() - 1)) {
			case 'l' -> LinkCodec.FLAG_NO_LIGHT;
			case 'c' -> LinkCodec.FLAG_NO_LIGHT | LinkCodec.FLAG_CACHE;
			case 'p' -> 0;
			case 'v' -> LinkCodec.FLAG_VERIFY;
			default -> -1;
		};
		if (mode < 0) return false;
		channel.attr(HELLO_AT).set(System.currentTimeMillis());
		if (channel.attr(MODE).getAndSet(mode) == null) {
			Afterburner.LOGGER.info("{} sends chunks packed with LZMA2{}{}", channel.remoteAddress(),
					(mode & LinkCodec.FLAG_NO_LIGHT) != 0 ? ", without the light" : "", (mode & LinkCodec.FLAG_CACHE) != 0 ? ", with a chunk cache" : "");
		}
		return false;
	}

	public static void sectionManifest(Channel channel, byte[] bytes) {
		if (!sections(channel) || bytes.length < 4) return;
		long now = System.currentTimeMillis();
		Long last = channel.attr(MANIFEST_AT).getAndSet(now);
		if (last != null && now - last < MANIFEST_GAP_MILLIS) return;
		ByteBuf buffer = Unpooled.wrappedBuffer(bytes);
		Map<Long, Long> kept = new ConcurrentHashMap<>();
		int count = Math.min(buffer.readInt(), MAX_MANIFEST);
		for (int i = 0; i < count && buffer.readableBytes() >= 16; i++) {
			int x = buffer.readInt(), z = buffer.readInt();
			kept.put(ChunkPos.pack(x, z), buffer.readLong());
		}
		channel.attr(SECTION_KEPT).set(kept);
		Afterburner.LOGGER.debug("{} keeps {} chunks by section", channel.remoteAddress(), kept.size());
	}

	public static boolean sectionNeed(Channel channel, int x, int z, boolean whole, int[] sections) {
		if (!sections(channel)) return false;
		Map<Long, Long> kept = channel.attr(SECTION_KEPT).get();
		long place = ChunkPos.pack(x, z);
		if (kept == null || !kept.containsKey(place) || !needAllowed(channel, SECTION_NEEDS_PER_SECOND)) return false;
		if (whole) {
			markWhole(channel, place);
			return true;
		}
		Requests<int[]> wanted = channel.attr(SECTION_WANTED).get();
		if (wanted == null) {
			channel.attr(SECTION_WANTED).setIfAbsent(new Requests<>(MAX_WHOLE, REQUEST_AGE_MILLIS));
			wanted = channel.attr(SECTION_WANTED).get();
		}
		wanted.add(place, sections.length > MAX_WANTED ? java.util.Arrays.copyOf(sections, MAX_WANTED) : sections, System.currentTimeMillis());
		return true;
	}

	private static boolean needAllowed(Channel channel, int most) {
		long second = System.nanoTime() / 1_000_000_000L;
		long[] needs = channel.attr(NEEDS).get();
		if (needs == null) {
			channel.attr(NEEDS).setIfAbsent(new long[2]);
			needs = channel.attr(NEEDS).get();
		}
		synchronized (needs) {
			if (needs[0] != second) {
				needs[0] = second;
				needs[1] = 0;
			}
			return ++needs[1] <= most;
		}
	}

	private static void markWhole(Channel channel, long place) {
		Requests<Boolean> whole = channel.attr(WHOLE).get();
		if (whole == null) {
			channel.attr(WHOLE).setIfAbsent(new Requests<>(MAX_WHOLE, REQUEST_AGE_MILLIS));
			whole = channel.attr(WHOLE).get();
		}
		whole.add(place, Boolean.TRUE, System.currentTimeMillis());
	}

	public static void manifest(Channel channel, byte[] bytes) {
		if (mode(channel) < 0 || bytes.length < 4) return;
		ByteBuf buffer = Unpooled.wrappedBuffer(bytes);
		Map<Long, Long> kept = new ConcurrentHashMap<>();
		int count = Math.min(buffer.readInt(), MAX_MANIFEST);
		for (int i = 0; i < count && buffer.readableBytes() >= 16; i++) {
			int x = buffer.readInt(), z = buffer.readInt();
			kept.put(ChunkPos.pack(x, z), buffer.readLong());
		}
		channel.attr(KEPT).set(kept);
		Afterburner.LOGGER.debug("{} keeps {} chunks", channel.remoteAddress(), kept.size());
	}

	public static boolean whole(Channel channel, int x, int z) {
		if (channel == null) return false;
		Map<Long, Long> kept = channel.attr(KEPT).get();
		long place = ChunkPos.pack(x, z);
		if (mode(channel) < 0 || kept == null || !kept.containsKey(place) || !needAllowed(channel, NEEDS_PER_SECOND)) return false;
		markWhole(channel, place);
		return true;
	}

	public static boolean sections(Channel channel) {
		int mode = mode(channel);
		return mode >= 0 && (mode & LinkCodec.FLAG_SECTIONS) != 0;
	}

	public static int mode(Channel channel) {
		if (channel == null) return -1;
		Integer mode = channel.attr(MODE).get();
		return mode == null ? -1 : mode;
	}

	public static boolean waitingForManifest(Channel channel) {
		if (channel == null) return false;
		Integer mode = channel.attr(MODE).get();
		if (mode == null || (mode & LinkCodec.FLAG_CACHE) == 0) return false;
		if (channel.attr((mode & LinkCodec.FLAG_SECTIONS) != 0 ? SECTION_KEPT : KEPT).get() != null) return false;
		Long at = channel.attr(HELLO_AT).get();
		return at != null && System.currentTimeMillis() - at < WAIT_MILLIS;
	}

	public static boolean isFrame(ByteBuf buffer) {
		return FRAME.get() == buffer;
	}

	public static void noFrame() {
		FRAME.set(null);
	}

	private static boolean affordable(Channel channel) {
		long second = System.nanoTime() / 1_000_000_000L;
		long[] mine = channel.attr(PACKED).get();
		if (mine != null) {
			synchronized (mine) {
				if (mine[0] == second && mine[1] > PLAYER_NANOS) return false;
			}
		}
		synchronized (ChunkLink.class) {
			return serverSecond != second || serverNanos <= SERVER_NANOS;
		}
	}

	private static void spent(Channel channel, long nanos) {
		long second = System.nanoTime() / 1_000_000_000L;
		long[] mine = channel.attr(PACKED).get();
		if (mine == null) {
			channel.attr(PACKED).setIfAbsent(new long[2]);
			mine = channel.attr(PACKED).get();
		}
		synchronized (mine) {
			if (mine[0] != second) {
				mine[0] = second;
				mine[1] = 0;
			}
			mine[1] += nanos;
		}
		synchronized (ChunkLink.class) {
			if (serverSecond != second) {
				serverSecond = second;
				serverNanos = 0;
			}
			serverNanos += nanos;
		}
	}

	public static void rewrite(Channel channel, ByteBuf output, ClientboundLevelChunkWithLightPacket packet, int customPayloadId, int mode) {
		long start = System.nanoTime();
		try {
			int idLength = 1;
			while ((output.getByte(output.readerIndex() + idLength - 1) & 0x80) != 0) idLength++;
			int length = output.readableBytes() - idLength;
			if ((mode & LinkCodec.FLAG_NO_LIGHT) != 0) {
				ByteBuf light = Unpooled.buffer();
				ClientboundLightUpdatePacketData.STREAM_CODEC.encode(light, packet.lightData());
				length -= light.readableBytes();
			}
			byte[] body = new byte[length];
			output.getBytes(output.readerIndex() + idLength, body);
			boolean noHeightmaps = Features.LINK_HEIGHTMAPS.enabled() && Boolean.TRUE.equals(channel.attr(HEIGHTMAPS).get());
			if (noHeightmaps) body = ChunkShape.withoutHeightmaps(body);
			body = ChunkShape.canonical(body);
			FriendlyByteBuf frame;
			if ((mode & LinkCodec.FLAG_SECTIONS) != 0) {
				rewriteSections(channel, output, packet, customPayloadId, mode, body);
				return;
			}
			Map<Long, Long> keptChunks = (mode & LinkCodec.FLAG_CACHE) != 0 ? channel.attr(KEPT).get() : null;
			long place = 0, hash = 0;
			Long kept = null;
			if (keptChunks != null) {
				place = ChunkPos.pack(packet.x(), packet.z());
				hash = LinkCodec.hash(body);
				Requests<Boolean> whole = channel.attr(WHOLE).get();
				boolean forced = whole != null && whole.take(place) != null;
				kept = keptChunks.get(place);
				if (!forced && kept != null && kept == hash) {
					output.clear();
					frame = new FriendlyByteBuf(output);
					frame.writeVarInt(customPayloadId);
					frame.writeUtf(REFERENCE.toString());
					frame.writeInt(packet.x());
					frame.writeInt(packet.z());
					frame.writeLong(hash);
					FRAME.set(output);
					return;
				}
			}
			if (!affordable(channel)) return;
			byte[] blob = LinkCodec.pack(body, mode & (LinkCodec.FLAG_NO_LIGHT | LinkCodec.FLAG_VERIFY) | (noHeightmaps ? LinkCodec.FLAG_NO_HEIGHTMAPS : 0));
			if (keptChunks != null && (keptChunks.size() < MAX_KEPT || kept != null)) keptChunks.put(place, hash);
			output.clear();
			frame = new FriendlyByteBuf(output);
			frame.writeVarInt(customPayloadId);
			frame.writeUtf(CHUNK.toString());
			frame.writeBytes(blob);
			FRAME.set(output);
		} catch (IOException | RuntimeException e) {
			Afterburner.LOGGER.warn("Could not pack chunk {}, {} for the chunk link, sending it as usual", packet.x(), packet.z(), e);
		} finally {
			spent(channel, System.nanoTime() - start);
		}
	}

	private static void rewriteSections(Channel channel, ByteBuf output, ClientboundLevelChunkWithLightPacket packet, int customPayloadId, int mode, byte[] body) throws IOException {
		Map<Long, Long> kept = channel.attr(SECTION_KEPT).get();
		if (kept == null) {
			channel.attr(SECTION_KEPT).setIfAbsent(new ConcurrentHashMap<>());
			kept = channel.attr(SECTION_KEPT).get();
		}
		long place = ChunkPos.pack(packet.x(), packet.z());
		SectionLink.Parts parts = SectionLink.parse(body);
		Requests<Boolean> wholes = channel.attr(WHOLE).get();
		boolean forced = wholes != null && wholes.take(place) != null;
		Requests<int[]> wantedMap = channel.attr(SECTION_WANTED).get();
		int[] wanted = wantedMap == null ? null : wantedMap.take(place);
		Long was = kept.get(place);
		FriendlyByteBuf frame;
		if (parts != null && !forced && wanted == null && was != null && was == parts.directoryHash()) {
			output.clear();
			frame = new FriendlyByteBuf(output);
			frame.writeVarInt(customPayloadId);
			frame.writeUtf(SECTION_REFERENCE.toString());
			frame.writeInt(packet.x());
			frame.writeInt(packet.z());
			frame.writeLong(parts.directoryHash());
			FRAME.set(output);
			return;
		}
		if (!affordable(channel)) return;
		SectionLink.Plan plan = SectionLink.plan(body, parts, was, forced, wanted, mode & (LinkCodec.FLAG_NO_LIGHT | LinkCodec.FLAG_VERIFY));
		if (parts != null && (kept.size() < MAX_KEPT || was != null)) kept.put(place, plan.directoryHash());
		else if (parts == null) kept.remove(place);
		output.clear();
		frame = new FriendlyByteBuf(output);
		frame.writeVarInt(customPayloadId);
		frame.writeUtf(plan.kind() == SectionLink.Kind.DIRECTORY ? SECTION_CHUNK.toString() : CHUNK.toString());
		if (plan.kind() == SectionLink.Kind.DIRECTORY) {
			frame.writeInt(packet.x());
			frame.writeInt(packet.z());
		}
		frame.writeBytes(plan.blob());
		FRAME.set(output);
	}
}
