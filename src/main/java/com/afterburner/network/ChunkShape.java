package com.afterburner.network;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

final class ChunkShape {
	private static final int BLOCKS = 4096, BIOMES = 64;
	private static final int TAG_END = 0, TAG_LONG_ARRAY = 12, TAG_COMPOUND = 10;

	private ChunkShape() {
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

		int unsignedShort() {
			int value = (bytes[at] & 0xFF) << 8 | bytes[at + 1] & 0xFF;
			at += 2;
			return value;
		}

		int integer() {
			int value = (bytes[at] & 0xFF) << 24 | (bytes[at + 1] & 0xFF) << 16 | (bytes[at + 2] & 0xFF) << 8 | bytes[at + 3] & 0xFF;
			at += 4;
			return value;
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

	private record Entry(String name, byte[] bytes) {
	}

	private static java.util.List<Entry> heightmaps(In in) {
		if (in.bytes[in.at++] != TAG_COMPOUND) throw new IllegalStateException("heightmaps are not a compound");
		java.util.List<Entry> entries = new java.util.ArrayList<>();
		while (true) {
			int from = in.at;
			int type = in.bytes[in.at++];
			if (type == TAG_END) return entries;
			if (type != TAG_LONG_ARRAY) throw new IllegalStateException("heightmap is not a long array");
			int nameLength = in.unsignedShort();
			String name = new String(in.bytes, in.at, nameLength, StandardCharsets.UTF_8);
			in.at += nameLength;
			int longs = in.integer();
			if (longs < 0 || longs > 1 << 16) throw new IllegalStateException("bad heightmap");
			in.at += longs * 8;
			entries.add(new Entry(name, java.util.Arrays.copyOfRange(in.bytes, from, in.at)));
		}
	}

	static byte[] canonical(byte[] body) {
		try {
			In in = new In(body, 8);
			java.util.List<Entry> entries = heightmaps(in);
			entries.sort(java.util.Comparator.comparing(Entry::name));
			ByteArrayOutputStream out = new ByteArrayOutputStream(body.length);
			out.write(body, 0, 8);
			out.write(TAG_COMPOUND);
			for (Entry entry : entries) out.writeBytes(entry.bytes());
			out.write(TAG_END);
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
			out.write(body, in.at, 2);
			in.at += 2;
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
			out.write(in.bytes, from, in.at - from);
			if (in.varint() != 0) throw new IllegalStateException("a single number with longs");
			out.write(0);
			return;
		}
		int perLong = 64 / bits, longs = (size + perLong - 1) / perLong;
		if (bits > listWidth(size)) {
			out.write(bits);
			if (in.varint() != longs) throw new IllegalStateException("wrong number of longs");
			varint(out, longs);
			out.write(in.bytes, in.at, longs * 8);
			in.at += longs * 8;
			return;
		}
		int n = in.varint();
		int[] ids = new int[n];
		for (int i = 0; i < n; i++) ids[i] = in.varint();
		if (in.varint() != longs) throw new IllegalStateException("wrong number of longs");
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
			out.write(0);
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

	static int[] sectionBounds(byte[] body) {
		try {
			In in = new In(body, 8);
			for (int maps = in.varint(); maps > 0; maps--) {
				in.varint();
				int longs = in.varint();
				if (longs < 0 || longs > (body.length - in.at) / 8) return null;
				in.at += longs * 8;
			}
			int length = in.varint();
			if (length < 0 || length > body.length - in.at) return null;
			int start = in.at, end = start + length;
			if (start < 8) return null;
			int[] bounds = new int[64];
			int count = 0;
			bounds[count++] = start;
			while (in.at < end) {
				in.at += 4;
				skip(in, BLOCKS);
				skip(in, BIOMES);
				if (in.at > end) return null;
				if (count == bounds.length) bounds = java.util.Arrays.copyOf(bounds, count * 2);
				bounds[count++] = in.at;
			}
			if (in.at != end) return null;
			return java.util.Arrays.copyOf(bounds, count);
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static void skip(In in, int size) {
		int bits = in.bytes[in.at++];
		if (bits == 0) {
			in.varint();
			return;
		}
		if (bits < 0 || bits > 32) throw new IllegalStateException("bad bit width");
		if (bits <= listWidth(size)) {
			for (int n = in.varint(); n > 0; n--) in.varint();
		}
		int perLong = 64 / bits;
		in.at += (size + perLong - 1) / perLong * 8;
	}

	static byte[] withoutHeightmaps(byte[] body) {
		try {
			In in = new In(body, 8);
			int count = in.varint();
			if (count == 0) return body;
			for (int i = 0; i < count; i++) {
				in.varint();
				int longs = in.varint();
				in.at += longs * 8;
			}
			if (in.at > body.length) return body;
			ByteArrayOutputStream out = new ByteArrayOutputStream(body.length);
			out.write(body, 0, 8);
			varint(out, 0);
			out.write(body, in.at, body.length - in.at);
			return out.toByteArray();
		} catch (RuntimeException e) {
			return body;
		}
	}

	static byte[] split(byte[] body) {
		try {
			In in = new In(body, 8);
			heightmaps(in);
			int length = in.varint();
			int start = in.at, end = start + length;
			ByteArrayOutputStream prefix = new ByteArrayOutputStream(), heads = new ByteArrayOutputStream();
			ByteArrayOutputStream blocks = new ByteArrayOutputStream(), biomes = new ByteArrayOutputStream();
			prefix.write(body, 0, start);
			while (in.at < end) {
				heads.write(body, in.at, 2);
				in.at += 2;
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
			heads.write(in.bytes, from, in.at - from);
			if (in.varint() != 0) throw new IllegalStateException("a single number with longs");
			return;
		}
		if (bits <= listWidth(size)) {
			int from = in.at;
			for (int n = in.varint(); n > 0; n--) in.varint();
			heads.write(in.bytes, from, in.at - from);
		}
		int perLong = 64 / bits, longs = (size + perLong - 1) / perLong;
		if (in.varint() != longs) throw new IllegalStateException("wrong number of longs");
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
			out.write(split, heads.at, 2);
			heads.at += 2;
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
			out.write(heads.bytes, from, heads.at - from);
			out.write(0);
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
