package com.afterburner.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.zip.Deflater;

public final class NetMeter {
	public static final int WINDOW = 10;

	private static final AttributeKey<Stats> STATS = AttributeKey.valueOf("afterburner_net");
	private static final ThreadLocal<@Nullable Kind> LAST = new ThreadLocal<>();

	public static final boolean SPLIT_LIGHT = Boolean.getBoolean("afterburner.netMeterLight");
	public static final LongAdder SPLIT_COUNT = new LongAdder(), BLOCKS_RAW = new LongAdder(), BLOCKS_PACKED = new LongAdder(),
			LIGHT_RAW = new LongAdder(), LIGHT_PACKED = new LongAdder(), BLOCKS_BEST = new LongAdder(), LIGHT_BEST = new LongAdder();

	private static final int ID_AND_POSITION = 1 + 4 + 4;

	private NetMeter() {
	}

	public static void splitLight(ByteBuf output, ClientboundLevelChunkWithLightPacket packet) {
		if (ChunkLink.isFrame(output)) return;
		ByteBuf light = Unpooled.buffer();
		ClientboundLightUpdatePacketData.STREAM_CODEC.encode(light, packet.lightData());
		byte[] lightBytes = new byte[light.readableBytes()];
		light.readBytes(lightBytes);
		byte[] blockBytes = new byte[output.readableBytes() - ID_AND_POSITION - lightBytes.length];
		output.getBytes(output.readerIndex() + ID_AND_POSITION, blockBytes);
		String dump = System.getProperty("afterburner.netMeterDump");
		if (dump != null && SPLIT_COUNT.sum() < 400) {
			try {
				java.nio.file.Path dir = java.nio.file.Path.of(dump);
				java.nio.file.Files.createDirectories(dir);
				java.nio.file.Files.write(dir.resolve("blocks" + SPLIT_COUNT.sum() + ".bin"), blockBytes);
				java.nio.file.Files.write(dir.resolve("light" + SPLIT_COUNT.sum() + ".bin"), lightBytes);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}
		SPLIT_COUNT.increment();
		BLOCKS_RAW.add(blockBytes.length);
		BLOCKS_PACKED.add(packed(blockBytes, SlowLinks.defaultLevel()));
		BLOCKS_BEST.add(packed(blockBytes, Deflater.BEST_COMPRESSION));
		LIGHT_RAW.add(lightBytes.length);
		LIGHT_PACKED.add(packed(lightBytes, SlowLinks.defaultLevel()));
		LIGHT_BEST.add(packed(lightBytes, Deflater.BEST_COMPRESSION));
	}

	private static int packed(byte[] bytes, int level) {
		Deflater deflater = new Deflater(level);
		deflater.setInput(bytes);
		deflater.finish();
		byte[] scratch = new byte[8192];
		int total = 0;
		while (!deflater.finished()) total += deflater.deflate(scratch);
		deflater.end();
		return total;
	}

	public static final class Kind {
		private final PacketType<?> type;
		private long count, raw, wire;
		private final long[] seconds = new long[WINDOW], bytes = new long[WINDOW];

		private Kind(PacketType<?> type) {
			this.type = type;
		}

		public String name() {
			return type.id().getPath();
		}

		public synchronized long count() {
			return count;
		}

		public synchronized long raw() {
			return raw;
		}

		public synchronized long wire() {
			return wire;
		}

		public synchronized long recent(long nowSecond) {
			long sum = 0;
			for (int i = 0; i < WINDOW; i++) {
				if (seconds[i] > nowSecond - WINDOW) sum += bytes[i];
			}
			return sum;
		}

		private synchronized void written(int length) {
			count++;
			raw += length;
		}

		private synchronized void sent(int length, long nowSecond) {
			wire += length;
			int slot = (int) (nowSecond % WINDOW);
			if (seconds[slot] != nowSecond) {
				seconds[slot] = nowSecond;
				bytes[slot] = 0;
			}
			bytes[slot] += length;
		}
	}

	public static final class Stats {
		private final Map<PacketType<?>, Kind> kinds = new ConcurrentHashMap<>();
		public final long since = System.currentTimeMillis();

		public List<Kind> kinds() {
			return new ArrayList<>(kinds.values());
		}
	}

	public static @Nullable Stats of(Channel channel) {
		return channel == null ? null : channel.attr(STATS).get();
	}

	public static void written(Channel channel, PacketType<?> type, int length) {
		if (channel == null) return;
		Stats stats = channel.attr(STATS).get();
		if (stats == null) {
			channel.attr(STATS).setIfAbsent(new Stats());
			stats = channel.attr(STATS).get();
		}
		Kind kind = stats.kinds.computeIfAbsent(type, Kind::new);
		kind.written(length);
		LAST.set(kind);
	}

	public static void sent(int length) {
		Kind kind = LAST.get();
		if (kind == null) return;
		LAST.set(null);
		kind.sent(length, System.currentTimeMillis() / 1000);
	}
}
