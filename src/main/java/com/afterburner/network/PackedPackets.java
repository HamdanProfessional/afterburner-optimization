package com.afterburner.network;

import com.afterburner.Checks;
import com.afterburner.DevCounters;
import com.afterburner.Features;
import io.netty.buffer.ByteBuf;
import io.netty.util.concurrent.FastThreadLocal;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;

public final class PackedPackets {
	public interface Packable {
		boolean ab$shared();

		void ab$markShared();

		Packed ab$packed();

		void ab$setPacked(Packed packed);
	}

	public static final class Packed {
		final int threshold, level, size;
		final long crc;
		final byte[] bytes;

		Packed(int threshold, int level, int size, long crc, byte[] bytes) {
			this.threshold = threshold;
			this.level = level;
			this.size = size;
			this.crc = crc;
			this.bytes = bytes;
		}
	}

	public static final int LEVEL = Features.FAST_COMPRESSION.enabled() ? Math.max(1, Math.min(9, Integer.getInteger("afterburner.compressionLevel", 4)))
			: Deflater.DEFAULT_COMPRESSION;
	private static final FastThreadLocal<Packable> CURRENT = new FastThreadLocal<>();

	private PackedPackets() {
	}

	public static void share(Packet<?> packet) {
		if (packet instanceof Packable) ((Packable) packet).ab$markShared();
	}

	public static void encoding(Packet<?> packet) {
		CURRENT.set(packet instanceof Packable && ((Packable) packet).ab$shared() ? (Packable) packet : null);
	}

	public static boolean pack(ByteBuf in, ByteBuf out, int threshold, Deflater deflater, byte[] chunk) {
		Packable packet = CURRENT.get();
		if (packet == null) return false;
		CURRENT.set(null);
		int size = in.readableBytes();
		if (size < threshold) return false;
		byte[] input;
		int offset;
		if (in.hasArray()) {
			input = in.array();
			offset = in.arrayOffset() + in.readerIndex();
		} else {
			input = new byte[size];
			offset = 0;
			in.getBytes(in.readerIndex(), input);
		}
		CRC32 crc32 = new CRC32();
		crc32.update(input, offset, size);
		long crc = crc32.getValue();
		Packed kept = packet.ab$packed();
		if (kept != null && kept.threshold == threshold && kept.level == LEVEL && kept.size == size && kept.crc == crc) {
			if (Checks.SHARED_PACKING.on) {
				byte[] fresh = deflate(input, offset, size, deflater, chunk);
				Checks.SHARED_PACKING.count(Arrays.equals(fresh, kept.bytes), packet.getClass().getSimpleName() + " of " + size + " bytes");
			}
			out.writeBytes(kept.bytes);
			in.skipBytes(size);
			if (DevCounters.ON) DevCounters.PACKED_REUSED.increment();
			return true;
		}
		byte[] bytes = deflate(input, offset, size, deflater, chunk);
		packet.ab$setPacked(new Packed(threshold, LEVEL, size, crc, bytes));
		out.writeBytes(bytes);
		in.skipBytes(size);
		if (DevCounters.ON) DevCounters.PACKED_FIRST.increment();
		return true;
	}

	private static byte[] deflate(byte[] input, int offset, int size, Deflater deflater, byte[] chunk) {
		ByteBuf buf = io.netty.buffer.Unpooled.buffer(size / 2 + 16);
		new PacketBuffer(buf).writeVarInt(size);
		deflater.setInput(input, offset, size);
		deflater.finish();
		while (!deflater.finished()) {
			int n = deflater.deflate(chunk);
			buf.writeBytes(chunk, 0, n);
		}
		deflater.reset();
		byte[] bytes = new byte[buf.readableBytes()];
		buf.readBytes(bytes);
		return bytes;
	}
}
