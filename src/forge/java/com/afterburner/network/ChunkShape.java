package com.afterburner.network;

import java.io.ByteArrayOutputStream;

final class ChunkShape {
	private static final int BLOCKS = 4096, BIOMES = 64;

	private ChunkShape() {
	}

	private static final int HEADER = 2;

	private static java.util.TreeMap<String, byte[]> heightmaps(In in) {
		java.util.TreeMap<String, byte[]> maps = new java.util.TreeMap<>();
		int first = in.bytes[in.at++];
		if (first == 0) return maps;
		if (first != 10) return null;
		while (true) {
			int from = in.at;
			int type = in.bytes[in.at++];
			if (type == 0) return maps;
			if (type != 12) return null;
			int nameLength = (in.bytes[in.at] & 0xFF) << 8 | in.bytes[in.at + 1] & 0xFF;
			in.at += 2;
			String name = new String(in.bytes, in.at, nameLength, java.nio.charset.StandardCharsets.UTF_8);
			in.at += nameLength;
			int longs = (in.bytes[in.at] & 0xFF) << 24 | (in.bytes[in.at + 1] & 0xFF) << 16 | (in.bytes[in.at + 2] & 0xFF) << 8 | in.bytes[in.at + 3] & 0xFF;
			in.at += 4;
			if (longs < 0 || longs > 4096) return null;
			in.at += longs * 8;
			if (maps.put(name, java.util.Arrays.copyOfRange(in.bytes, from, in.at)) != null) return null;
		}
	}

	private static final class In {
		final byte[] bytes;
		int at;

		In(byte[] bytes, int at) {
			this.bytes = bytes;
			this.at = at;
		}

		int varint() {
			int value = 0;
			for (int shift = 0; ; shift += 7) {
				int b = bytes[at++];
				value |= (b & 0x7F) << shift;
				if ((b & 0x80) == 0) return value;
				if (shift > 28) throw new IllegalStateException("bad varint");
			}
		}
	}

	private static void varint(ByteArrayOutputStream out, int value) {
		for (; ; value >>>= 7) {
			if (value < 0x80) {
				out.write(value);
				return;
			}
			out.write(value & 0x7F | 0x80);
		}
	}

	private static void part(ByteArrayOutputStream out, ByteArrayOutputStream part) {
		varint(out, part.size());
		out.writeBytes(part.toByteArray());
	}

	private static int listWidth(int size) {
		return size == BLOCKS ? 8 : 3;
	}

	static byte[] canonical(byte[] body) {
		try {
			In in = new In(body, 8);
			java.util.TreeMap<String, byte[]> maps = heightmaps(in);
			if (maps == null) return body;
			ByteArrayOutputStream out = new ByteArrayOutputStream(body.length);
			out.write(body, 0, 8);
			if (body[8] == 10) {
				out.write(10);
				maps.forEach((name, bytes) -> out.writeBytes(bytes));
			}
			out.write(0);
			int length = in.varint(), start = in.at, end = start + length;
			byte[] sections = sortPalettes(body, start, end);
			varint(out, sections.length);
			out.writeBytes(sections);
			out.write(body, end, body.length - end);
			return out.toByteArray();
		} catch (RuntimeException e) {
			return body;
		}
	}

	private static byte[] sortPalettes(byte[] body, int start, int end) {
		In in = new In(body, start);
		ByteArrayOutputStream out = new ByteArrayOutputStream(end - start);
		while (in.at < end) {
			out.write(body, in.at, HEADER);
			in.at += HEADER;
			sortContainer(in, out, BLOCKS);
			sortContainer(in, out, BIOMES);
		}
		if (in.at != end) throw new IllegalStateException("sections do not end where they should");
		return out.toByteArray();
	}

	private static void sortContainer(In in, ByteArrayOutputStream out, int size) {
		int bits = in.bytes[in.at++];
		if (bits == 0) {
			out.write(0);
			int from = in.at;
			in.varint();
			if (in.varint() != 0) throw new IllegalStateException("one number with longs");
			out.write(in.bytes, from, in.at - from);
			return;
		}
		int perLong = 64 / bits, longs = (size + perLong - 1) / perLong;
		if (bits > listWidth(size)) {
			out.write(bits);
			if (in.varint() != longs) throw new IllegalStateException("longs do not fit the width");
			varint(out, longs);
			out.write(in.bytes, in.at, longs * 8);
			in.at += longs * 8;
			return;
		}
		int n = in.varint();
		int[] ids = new int[n];
		for (int i = 0; i < n; i++) ids[i] = in.varint();
		if (in.varint() != longs) throw new IllegalStateException("longs do not fit the width");
		int[] values = new int[size];
		long mask = (1L << bits) - 1;
		for (int k = 0, v = 0; k < longs; k++) {
			long word = 0;
			for (int j = 0; j < 8; j++) word = word << 8 | in.bytes[in.at++] & 0xFF;
			for (int j = 0; j < perLong && v < size; j++) values[v++] = ids[(int) (word >>> j * bits & mask)];
		}
		int[] used = java.util.Arrays.stream(values).distinct().sorted().toArray();
		if (used.length == 1) {
			out.write(0);
			varint(out, used[0]);
			varint(out, 0);
			return;
		}
		int width = 32 - Integer.numberOfLeadingZeros(used.length - 1);
		if (size == BLOCKS) width = Math.max(4, width);
		if (width > listWidth(size)) throw new IllegalStateException("palette too big");
		out.write(width);
		varint(out, used.length);
		for (int id : used) varint(out, id);
		int newPerLong = 64 / width, newLongs = (size + newPerLong - 1) / newPerLong;
		varint(out, newLongs);
		for (int k = 0, v = 0; k < newLongs; k++) {
			long word = 0;
			for (int j = 0; j < newPerLong && v < size; j++) word |= (long) java.util.Arrays.binarySearch(used, values[v++]) << j * width;
			for (int j = 7; j >= 0; j--) out.write((int) (word >>> j * 8));
		}
	}

	static byte[] split(byte[] body) {
		try {
			In in = new In(body, 8);
			if (heightmaps(in) == null) return null;
			int length = in.varint();
			int start = in.at, end = start + length;
			ByteArrayOutputStream prefix = new ByteArrayOutputStream(), heads = new ByteArrayOutputStream();
			ByteArrayOutputStream blocks = new ByteArrayOutputStream(), biomes = new ByteArrayOutputStream();
			prefix.write(body, 0, start);
			while (in.at < end) {
				heads.write(body, in.at, HEADER);
				in.at += HEADER;
				container(in, heads, blocks, BLOCKS);
				container(in, heads, biomes, BIOMES);
			}
			if (in.at != end) return null;
			ByteArrayOutputStream out = new ByteArrayOutputStream(body.length);
			part(out, prefix);
			part(out, heads);
			part(out, blocks);
			part(out, biomes);
			out.write(body, end, body.length - end);
			byte[] split = out.toByteArray();
			return java.util.Arrays.equals(join(split), body) ? split : null;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static void container(In in, ByteArrayOutputStream heads, ByteArrayOutputStream numbers, int size) {
		int bits = in.bytes[in.at];
		heads.write(in.bytes, in.at++, 1);
		if (bits == 0) {
			int from = in.at;
			in.varint();
			if (in.varint() != 0) throw new IllegalStateException("one number with longs");
			heads.write(in.bytes, from, in.at - from);
			return;
		}
		if (bits <= listWidth(size)) {
			int from = in.at;
			for (int n = in.varint(); n > 0; n--) in.varint();
			heads.write(in.bytes, from, in.at - from);
		}
		int perLong = 64 / bits, longs = (size + perLong - 1) / perLong;
		if (in.varint() != longs) throw new IllegalStateException("longs do not fit the width");
		long mask = (1L << bits) - 1;
		int[] values = new int[size];
		for (int k = 0, v = 0; k < longs; k++) {
			long word = 0;
			for (int j = 0; j < 8; j++) word = word << 8 | in.bytes[in.at++] & 0xFF;
			for (int j = 0; j < perLong && v < size; j++) values[v++] = (int) (word >>> j * bits & mask);
		}
		write(numbers, values, size, bits);
	}

	private static void write(ByteArrayOutputStream out, int[] values, int size, int bits) {
		for (int k = 0; k < size; k++) {
			int v = values[size == BLOCKS ? index(k) : k];
			out.write(v);
			if (bits > 8) out.write(v >> 8);
		}
	}

	private static int index(int k) {
		return (k & 15) << 8 | (k >> 4 & 15) << 4 | k >> 8;
	}

	static byte[] join(byte[] split) {
		In in = new In(split, 0);
		int prefixLength = in.varint(), prefixAt = in.at;
		in.at += prefixLength;
		int headsLength = in.varint(), headsAt = in.at;
		in.at += headsLength;
		int blocksLength = in.varint(), blocksAt = in.at;
		in.at += blocksLength;
		int biomesLength = in.varint(), biomesAt = in.at;
		in.at += biomesLength;
		int restAt = in.at;
		ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(split.length * 4, 1 << 20));
		out.write(split, prefixAt, prefixLength);
		In heads = new In(split, headsAt), blocks = new In(split, blocksAt), biomes = new In(split, biomesAt);
		while (heads.at < headsAt + headsLength) {
			if (out.size() > LinkCodec.MOST) throw new IllegalStateException("chunk too big");
			out.write(split, heads.at, HEADER);
			heads.at += HEADER;
			container(heads, blocks, out, BLOCKS);
			container(heads, biomes, out, BIOMES);
		}
		out.write(split, restAt, split.length - restAt);
		return out.toByteArray();
	}

	private static void container(In heads, In numbers, ByteArrayOutputStream out, int size) {
		int bits = heads.bytes[heads.at];
		out.write(heads.bytes, heads.at++, 1);
		if (bits == 0) {
			int from = heads.at;
			heads.varint();
			heads.varint();
			out.write(heads.bytes, from, heads.at - from);
			return;
		}
		if (bits <= listWidth(size)) {
			int from = heads.at;
			for (int n = heads.varint(); n > 0; n--) heads.varint();
			out.write(heads.bytes, from, heads.at - from);
		}
		int[] values = new int[size];
		for (int k = 0; k < size; k++) {
			int v = numbers.bytes[numbers.at++] & 0xFF;
			if (bits > 8) v |= (numbers.bytes[numbers.at++] & 0xFF) << 8;
			values[size == BLOCKS ? index(k) : k] = v;
		}
		int perLong = 64 / bits, longs = (size + perLong - 1) / perLong;
		varint(out, longs);
		for (int k = 0, v = 0; k < longs; k++) {
			long word = 0;
			for (int j = 0; j < perLong && v < size; j++) word |= (long) values[v++] << j * bits;
			for (int j = 7; j >= 0; j--) out.write((int) (word >>> j * 8));
		}
	}
}
