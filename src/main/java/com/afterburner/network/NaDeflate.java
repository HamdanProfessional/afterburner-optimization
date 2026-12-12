package com.afterburner.network;

import io.netty.buffer.ByteBuf;

import java.nio.ByteBuffer;
import java.util.zip.Deflater;

public final class NaDeflate {
	private NaDeflate() {
	}

	public static void vanilla(Deflater deflater, ByteBuf uncompressed, ByteBuf out) {
		int length = uncompressed.readableBytes();
		byte[] input = new byte[length];
		uncompressed.readBytes(input);
		writeVarInt(out, length);
		deflater.setInput(input, 0, length);
		deflater.finish();
		byte[] buf = new byte[8192];
		while (!deflater.finished()) {
			int written = deflater.deflate(buf);
			out.writeBytes(buf, 0, written);
		}
		deflater.reset();
	}

	public static void noCopy(Deflater deflater, ByteBuf uncompressed, ByteBuf out) {
		int length = uncompressed.readableBytes();
		writeVarInt(out, length);
		ByteBuffer in = uncompressed.nioBuffer(uncompressed.readerIndex(), length);
		deflater.setInput(in);
		deflater.finish();
		while (!deflater.finished()) {
			out.ensureWritable(8192);
			ByteBuffer dst = out.nioBuffer(out.writerIndex(), out.writableBytes());
			out.writerIndex(out.writerIndex() + deflater.deflate(dst));
		}
		deflater.reset();
		uncompressed.skipBytes(length);
	}

	private static void writeVarInt(ByteBuf out, int value) {
		while ((value & -128) != 0) {
			out.writeByte(value & 127 | 128);
			value >>>= 7;
		}
		out.writeByte(value);
	}
}
