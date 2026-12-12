package com.afterburner.network;

import com.afterburner.Afterburner;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.SharedConstants;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class ChunkLink {
	public static final ResourceLocation CHUNK = Afterburner.id("chunk");
	public static final ResourceLocation REFERENCE = Afterburner.id("chunkref");
	public static final ResourceLocation MANIFEST = Afterburner.id("manifest");
	public static final ResourceLocation NEED = Afterburner.id("need");

	private static final int MAX_MANIFEST = 4096, MAX_KEPT = 40000, MAX_WHOLE = 4096;
	private static final int MAX_CHUNK = 1 << 20;
	private static final int NEEDS_PER_SECOND = 64;
	private static final long PLAYER_NANOS = Long.getLong("afterburner.chunkLinkPlayerMillis", 400) * 1_000_000L,
			SERVER_NANOS = Long.getLong("afterburner.chunkLinkServerMillis", 1500) * 1_000_000L;
	private static final long WAIT_MILLIS = 8000;

	private static final AttributeKey<Integer> MODE = AttributeKey.valueOf("afterburner_link");
	private static final AttributeKey<Map<Long, Long>> KEPT = AttributeKey.valueOf("afterburner_link_kept");
	private static final AttributeKey<Set<Long>> WHOLE = AttributeKey.valueOf("afterburner_link_whole");
	private static final AttributeKey<Long> HELLO_AT = AttributeKey.valueOf("afterburner_link_hello_at");
	private static final AttributeKey<long[]> NEEDS = AttributeKey.valueOf("afterburner_link_needs");
	private static final AttributeKey<long[]> PACKED = AttributeKey.valueOf("afterburner_link_packed");
	private static final ThreadLocal<@Nullable ByteBuf> FRAME = new ThreadLocal<>();
	private static long serverSecond, serverNanos;

	private ChunkLink() {
	}

	public static String helloPrefix() {
		return "hello/" + LinkCodec.VERSION + "/" + SharedConstants.getCurrentVersion().getProtocolVersion() + "/";
	}

	public record Message(ResourceLocation id, byte[] bytes) implements CustomPacketPayload {
		@Override
		public Type<Message> type() {
			return new Type<>(id);
		}
	}

	public static StreamCodec<FriendlyByteBuf, Message> codec(ResourceLocation id) {
		int most = id.equals(MANIFEST) ? 4 + 16 * MAX_MANIFEST : id.equals(CHUNK) ? MAX_CHUNK : id.equals(REFERENCE) ? 16 : 8;
		return CustomPacketPayload.codec((message, buffer) -> buffer.writeBytes(message.bytes), buffer -> {
			int length = buffer.readableBytes();
			if (length > most) throw new IllegalArgumentException(id + " is " + length + " bytes, at most " + most);
			byte[] bytes = new byte[length];
			buffer.readBytes(bytes);
			return new Message(id, bytes);
		});
	}

	public static void registerPayloads() {
		for (ResourceLocation id : new ResourceLocation[] {MANIFEST, NEED}) {
			PayloadTypeRegistry.playC2S().register(new CustomPacketPayload.Type<Message>(id), codec(id));
		}
	}

	public static boolean isMessage(ResourceLocation id) {
		return id.equals(MANIFEST) || id.equals(NEED);
	}

	public static boolean isIncoming(ResourceLocation id) {
		return id.equals(CHUNK) || id.equals(REFERENCE);
	}

	public static boolean isHello(ResourceLocation id) {
		return id.getNamespace().equals(Afterburner.MOD_ID) && id.getPath().startsWith("hello/");
	}

	public static void hello(Channel channel, ResourceLocation id) {
		String path = id.getPath(), prefix = helloPrefix();
		if (!path.startsWith(prefix) || path.length() != prefix.length() + 1) return;
		int mode = switch (path.charAt(path.length() - 1)) {
			case 'l' -> LinkCodec.FLAG_NO_LIGHT;
			case 'c' -> LinkCodec.FLAG_NO_LIGHT | LinkCodec.FLAG_CACHE;
			case 'p' -> 0;
			case 'v' -> LinkCodec.FLAG_VERIFY;
			default -> -1;
		};
		if (mode < 0) return;
		channel.attr(HELLO_AT).set(System.currentTimeMillis());
		if (channel.attr(MODE).getAndSet(mode) == null) {
			Afterburner.LOGGER.info("{} sends chunks packed with LZMA2{}{}", channel.remoteAddress(),
					(mode & LinkCodec.FLAG_NO_LIGHT) != 0 ? ", without the light" : "", (mode & LinkCodec.FLAG_CACHE) != 0 ? ", with a chunk cache" : "");
		}
	}

	public static void manifest(Channel channel, byte[] bytes) {
		if (mode(channel) < 0 || bytes.length < 4) return;
		ByteBuf buffer = Unpooled.wrappedBuffer(bytes);
		Map<Long, Long> kept = new ConcurrentHashMap<>();
		int count = Math.min(buffer.readInt(), MAX_MANIFEST);
		for (int i = 0; i < count && buffer.readableBytes() >= 16; i++) {
			int x = buffer.readInt(), z = buffer.readInt();
			kept.put(ChunkPos.asLong(x, z), buffer.readLong());
		}
		channel.attr(KEPT).set(kept);
		Afterburner.LOGGER.debug("{} keeps {} chunks", channel.remoteAddress(), kept.size());
	}

	public static boolean whole(Channel channel, int x, int z) {
		Map<Long, Long> kept = channel.attr(KEPT).get();
		long place = ChunkPos.asLong(x, z);
		if (mode(channel) < 0 || kept == null || !kept.containsKey(place)) return false;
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
			if (++needs[1] > NEEDS_PER_SECOND) return false;
		}
		Set<Long> whole = channel.attr(WHOLE).get();
		if (whole == null) {
			channel.attr(WHOLE).setIfAbsent(ConcurrentHashMap.newKeySet());
			whole = channel.attr(WHOLE).get();
		}
		if (whole.size() < MAX_WHOLE) whole.add(place);
		return true;
	}

	public static int mode(Channel channel) {
		Integer mode = channel.attr(MODE).get();
		return mode == null ? -1 : mode;
	}

	public static boolean waitingForManifest(Channel channel) {
		Integer mode = channel.attr(MODE).get();
		if (mode == null || (mode & LinkCodec.FLAG_CACHE) == 0 || channel.attr(KEPT).get() != null) return false;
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
				packet.getLightData().write(new FriendlyByteBuf(light));
				length -= light.readableBytes();
			}
			byte[] body = new byte[length];
			output.getBytes(output.readerIndex() + idLength, body);
			body = ChunkShape.canonical(body);
			FriendlyByteBuf frame;
			Map<Long, Long> keptChunks = (mode & LinkCodec.FLAG_CACHE) != 0 ? channel.attr(KEPT).get() : null;
			long place = 0, hash = 0;
			Long kept = null;
			if (keptChunks != null) {
				place = ChunkPos.asLong(packet.getX(), packet.getZ());
				hash = LinkCodec.hash(body);
				Set<Long> whole = channel.attr(WHOLE).get();
				boolean forced = whole != null && whole.remove(place);
				kept = keptChunks.get(place);
				if (!forced && kept != null && kept == hash) {
					output.clear();
					frame = new FriendlyByteBuf(output);
					frame.writeVarInt(customPayloadId);
					frame.writeUtf(REFERENCE.toString());
					frame.writeInt(packet.getX());
					frame.writeInt(packet.getZ());
					frame.writeLong(hash);
					FRAME.set(output);
					return;
				}
			}
			if (!affordable(channel)) return;
			byte[] blob = LinkCodec.pack(body, mode & (LinkCodec.FLAG_NO_LIGHT | LinkCodec.FLAG_VERIFY));
			if (keptChunks != null && (keptChunks.size() < MAX_KEPT || kept != null)) keptChunks.put(place, hash);
			output.clear();
			frame = new FriendlyByteBuf(output);
			frame.writeVarInt(customPayloadId);
			frame.writeUtf(CHUNK.toString());
			frame.writeBytes(blob);
			FRAME.set(output);
		} catch (IOException | RuntimeException e) {
			Afterburner.LOGGER.warn("Could not pack chunk {}, {} for the chunk link, sending it as usual", packet.getX(), packet.getZ(), e);
		} finally {
			spent(channel, System.nanoTime() - start);
		}
	}
}
