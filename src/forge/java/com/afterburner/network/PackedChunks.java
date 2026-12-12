package com.afterburner.network;

import io.netty.buffer.ByteBuf;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.zip.CRC32;

public final class PackedChunks {
	public interface Packable {
		boolean afterburner$shared();

		void afterburner$markShared();

		@Nullable Packed afterburner$packed();

		void afterburner$keepPacked(Packed packed);
	}

	public record Packed(int threshold, int length, long crc, byte[] bytes) {
	}

	private record Writing(Packable packet, ByteBuf written) {
	}

	private static final ThreadLocal<@Nullable Writing> WRITING = new ThreadLocal<>();

	private PackedChunks() {
	}

	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkSharedBroadcast") || Boolean.getBoolean("afterburner.checkSharedEntity");
	public static final AtomicLong HITS = new AtomicLong(), PACKED = new AtomicLong(), CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong();
	public static final java.util.concurrent.ConcurrentHashMap<String, AtomicLong> BY_CLASS = new java.util.concurrent.ConcurrentHashMap<>();

	static {
		if (CHECK) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> org.slf4j.LoggerFactory.getLogger("afterburner").info(
					"sharedBroadcast check final: {} reused bytes compared with the game's own packing, {} different; {} packed, {} reuses; by class {}",
					CHECKED.get(), DIFFERENT.get(), PACKED.get(), HITS.get(), BY_CLASS)));
		}
	}

	public static void pack(Packable packet, int threshold, ByteBuf uncompressed, ByteBuf out, Runnable compress, BiConsumer<ByteBuf, ByteBuf> reference) {
		int length = uncompressed.readableBytes();
		long crc = crc(uncompressed);
		Packed packed = packet.afterburner$packed();
		if (packed != null && packed.threshold() == threshold && packed.length() == length && packed.crc() == crc) {
			HITS.incrementAndGet();
			if (CHECK) check(packet, packed, uncompressed, reference);
			uncompressed.skipBytes(length);
			out.writeBytes(packed.bytes());
			return;
		}
		int start = out.writerIndex();
		compress.run();
		byte[] bytes = new byte[out.writerIndex() - start];
		out.getBytes(start, bytes);
		packet.afterburner$keepPacked(new Packed(threshold, length, crc, bytes));
		PACKED.incrementAndGet();
	}

	private static void check(Packable packet, Packed packed, ByteBuf uncompressed, BiConsumer<ByteBuf, ByteBuf> reference) {
		ByteBuf in = uncompressed.copy(uncompressed.readerIndex(), uncompressed.readableBytes());
		ByteBuf ref = io.netty.buffer.Unpooled.buffer();
		try {
			reference.accept(in, ref);
			byte[] expected = new byte[ref.readableBytes()];
			ref.getBytes(ref.readerIndex(), expected);
			long n = CHECKED.incrementAndGet();
			BY_CLASS.computeIfAbsent(packet.getClass().getSimpleName(), k -> new AtomicLong()).incrementAndGet();
			if (!java.util.Arrays.equals(expected, packed.bytes())) {
				if (DIFFERENT.incrementAndGet() == 1) {
					org.slf4j.LoggerFactory.getLogger("afterburner").warn("sharedBroadcast: reused bytes differ from the game's own ({} vs {} bytes, packet {})",
							packed.bytes().length, expected.length, packet.getClass().getName());
				}
			}
			if (n % 500 == 0) {
				org.slf4j.LoggerFactory.getLogger("afterburner").info("sharedBroadcast check: {} reused ({} packed, {} reuses), {} different",
						n, PACKED.get(), HITS.get(), DIFFERENT.get());
			}
		} finally {
			in.release();
			ref.release();
		}
	}

	public static void written(Object packet, ByteBuf out) {
		WRITING.set(packet instanceof Packable p && p.afterburner$shared() ? new Writing(p, out) : null);
	}

	public static @Nullable Packable writtenTo(ByteBuf input) {
		Writing writing = WRITING.get();
		if (writing == null) return null;
		WRITING.remove();
		return writing.written == input ? writing.packet : null;
	}

	public static long crc(ByteBuf input) {
		CRC32 crc = new CRC32();
		crc.update(input.nioBuffer(input.readerIndex(), input.readableBytes()));
		return crc.getValue();
	}
}
