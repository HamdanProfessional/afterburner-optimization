package com.afterburner.network;

import org.tukaani.xz.ArrayCache;
import org.tukaani.xz.BasicArrayCache;
import org.tukaani.xz.FinishableOutputStream;
import org.tukaani.xz.FinishableWrapperOutputStream;
import org.tukaani.xz.LZMA2Options;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public final class LinkCodec {
	public static final int VERSION = 2;
	public static final int FLAG_NO_LIGHT = 1;
	public static final int FLAG_VERIFY = 2;

	public static final int FLAG_CACHE = 4;
	public static final int FLAG_SECTIONS = 16;
	public static final int FLAG_NO_HEIGHTMAPS = 32;
	private static final int FLAG_SHAPED = 8;

	static final int MOST = 1 << 22;
	private static final int WINDOW = 1 << 17;
	private static final int PRESET = Math.clamp(Integer.getInteger("afterburner.chunkLinkPreset", 5), 0, 9);
	private static final ArrayCache CACHE = BasicArrayCache.getInstance();

	private LinkCodec() {
	}

	public record Unpacked(int flags, byte[] bytes) {
	}

	public static long hash(byte[] bytes) {
		try {
			byte[] sha = java.security.MessageDigest.getInstance("SHA-1").digest(bytes);
			long hash = 0;
			for (int i = 0; i < 8; i++) hash = hash << 8 | sha[i] & 0xFF;
			return hash;
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	public static byte[] pack(byte[] bytes, int flags) throws IOException {
		LZMA2Options options = new LZMA2Options(PRESET);
		options.setDictSize(WINDOW);
		options.setPb(0);
		byte[] shaped = ChunkShape.split(bytes);
		if (shaped != null) {
			bytes = shaped;
			flags |= FLAG_SHAPED;
		}
		return compress(bytes, flags, options);
	}

	public static byte[] packPlain(byte[] bytes, int flags) throws IOException {
		LZMA2Options options = new LZMA2Options(PRESET);
		options.setDictSize(WINDOW);
		options.setPb(0);
		return compress(bytes, flags & ~FLAG_SHAPED, options);
	}

	private static byte[] compress(byte[] bytes, int flags, LZMA2Options options) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length / 4 + 16);
		out.write(flags);
		for (int rest = bytes.length; ; rest >>>= 7) {
			if (rest < 0x80) {
				out.write(rest);
				break;
			}
			out.write(rest & 0x7F | 0x80);
		}
		try (FinishableOutputStream lzma = options.getOutputStream(new FinishableWrapperOutputStream(out), CACHE)) {
			lzma.write(bytes);
			lzma.finish();
		}
		return out.toByteArray();
	}

	public static Unpacked unpack(byte[] blob) throws IOException {
		int at = 0, flags = blob[at++] & 0xFF, length = 0;
		for (int shift = 0; ; shift += 7) {
			int b = blob[at++];
			length |= (b & 0x7F) << shift;
			if ((b & 0x80) == 0) break;
			if (shift > 28) throw new IOException("bad length");
		}
		if (length < 0 || length > MOST) throw new IOException("bad length " + length);
		LZMA2Options options = new LZMA2Options(PRESET);
		options.setDictSize(WINDOW);
		options.setPb(0);
		try (InputStream in = options.getInputStream(new ByteArrayInputStream(blob, at, blob.length - at), CACHE)) {
			byte[] bytes = in.readNBytes(length);
			if (bytes.length != length) throw new IOException("short chunk: " + bytes.length + " of " + length);
			if ((flags & FLAG_SHAPED) != 0) bytes = ChunkShape.join(bytes);
			return new Unpacked(flags & ~FLAG_SHAPED, bytes);
		}
	}
}
