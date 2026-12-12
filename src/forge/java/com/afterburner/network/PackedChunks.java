package com.afterburner.network;

import io.netty.buffer.ByteBuf;
import org.jspecify.annotations.Nullable;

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
