package com.afterburner.network;

import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SectionLink {
	static final int MAX_SECTIONS = 256, MAX_PART = 256 * 1024, MAX_SECTION = 64 * 1024;

	private SectionLink() {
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

	private static byte[] varintBytes(int value) {
		ByteArrayOutputStream out = new ByteArrayOutputStream(5);
		varint(out, value);
		return out.toByteArray();
	}

	private static final class Reader {
		final byte[] bytes;
		int at;

		Reader(byte[] bytes, int at) {
			this.bytes = bytes;
			this.at = at;
		}

		int varint() throws IOException {
			int value = 0;
			for (int shift = 0; ; shift += 7) {
				if (at >= bytes.length || shift > 28) throw new IOException("bad varint");
				int b = bytes[at++];
				value |= (b & 0x7F) << shift;
				if ((b & 0x80) == 0) return value;
			}
		}

		int integer() throws IOException {
			if (bytes.length - at < 4) throw new IOException("short");
			int v = (bytes[at] & 0xFF) << 24 | (bytes[at + 1] & 0xFF) << 16 | (bytes[at + 2] & 0xFF) << 8 | bytes[at + 3] & 0xFF;
			at += 4;
			return v;
		}

		long readLong() throws IOException {
			return (long) integer() << 32 | integer() & 0xFFFFFFFFL;
		}

		byte[] take(int length, int most) throws IOException {
			if (length < 0 || length > most || length > bytes.length - at) throw new IOException("bad length " + length);
			byte[] part = Arrays.copyOfRange(bytes, at, at + length);
			at += length;
			return part;
		}
	}

	public record Directory(byte[] head, long[] hashes, byte[] tail) {
		public byte[] bytes() {
			ByteArrayOutputStream out = new ByteArrayOutputStream(head.length + tail.length + hashes.length * 8 + 16);
			varint(out, head.length);
			out.writeBytes(head);
			varint(out, hashes.length);
			for (long h : hashes) {
				for (int s = 56; s >= 0; s -= 8) out.write((int) (h >>> s));
			}
			varint(out, tail.length);
			out.writeBytes(tail);
			return out.toByteArray();
		}

		public int x() {
			return (head[0] & 0xFF) << 24 | (head[1] & 0xFF) << 16 | (head[2] & 0xFF) << 8 | head[3] & 0xFF;
		}

		public int z() {
			return (head[4] & 0xFF) << 24 | (head[5] & 0xFF) << 16 | (head[6] & 0xFF) << 8 | head[7] & 0xFF;
		}
	}

	public static @Nullable Directory readDirectory(byte[] bytes) {
		try {
			Reader in = new Reader(bytes, 0);
			byte[] head = in.take(in.varint(), MAX_PART);
			if (head.length < 9) return null;
			int n = in.varint();
			if (n < 0 || n > MAX_SECTIONS) return null;
			long[] hashes = new long[n];
			for (int i = 0; i < n; i++) hashes[i] = in.readLong();
			byte[] tail = in.take(in.varint(), MAX_PART);
			return in.at == bytes.length ? new Directory(head, hashes, tail) : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	public static final class Parts {
		public final Directory directory;
		public final byte[][] sections;
		private byte[] bytes;
		private long hash;

		Parts(Directory directory, byte[][] sections) {
			this.directory = directory;
			this.sections = sections;
		}

		public byte[] directoryBytes() {
			if (bytes == null) {
				bytes = directory.bytes();
				hash = LinkCodec.hash(bytes);
			}
			return bytes;
		}

		public long directoryHash() {
			directoryBytes();
			return hash;
		}
	}

	public static @Nullable Parts parse(byte[] body) {
		int[] bounds = ChunkShape.sectionBounds(body);
		if (bounds == null || bounds.length - 1 > MAX_SECTIONS) return null;
		int n = bounds.length - 1;
		byte[] head = Arrays.copyOfRange(body, 0, bounds[0]);
		byte[] tail = Arrays.copyOfRange(body, bounds[n], body.length);
		if (head.length > MAX_PART || tail.length > MAX_PART) return null;
		byte[][] sections = new byte[n][];
		long[] hashes = new long[n];
		for (int i = 0; i < n; i++) {
			if (bounds[i + 1] - bounds[i] > MAX_SECTION) return null;
			sections[i] = Arrays.copyOfRange(body, bounds[i], bounds[i + 1]);
			hashes[i] = LinkCodec.hash(sections[i]);
		}
		return new Parts(new Directory(head, hashes, tail), sections);
	}

	public static byte @Nullable [] assemble(Directory directory, byte[][] sections) {
		if (sections.length != directory.hashes().length) return null;
		long total = 0;
		for (int i = 0; i < sections.length; i++) {
			if (sections[i] == null || sections[i].length > MAX_SECTION || LinkCodec.hash(sections[i]) != directory.hashes()[i]) return null;
			total += sections[i].length;
		}
		byte[] head = directory.head();
		if (total > LinkCodec.MOST) return null;
		byte[] length = varintBytes((int) total);
		if (head.length < length.length + 8
				|| !Arrays.equals(Arrays.copyOfRange(head, head.length - length.length, head.length), length)) return null;
		ByteArrayOutputStream out = new ByteArrayOutputStream((int) total + head.length + directory.tail().length);
		out.writeBytes(head);
		for (byte[] section : sections) out.writeBytes(section);
		out.writeBytes(directory.tail());
		return out.toByteArray();
	}

	public enum Kind {
		WHOLE,
		REFERENCE,
		DIRECTORY
	}

	public record Plan(Kind kind, long directoryHash, byte[] blob) {
	}

	public static Plan plan(byte[] body, @Nullable Parts parts, @Nullable Long kept, boolean whole, int @Nullable [] wanted, int flags) throws IOException {
		if (parts == null) return new Plan(Kind.WHOLE, 0, LinkCodec.pack(body, flags));
		long hash = parts.directoryHash();
		if (whole || wanted == null && kept == null) return new Plan(Kind.WHOLE, hash, LinkCodec.pack(body, flags));
		if (wanted == null && kept == hash) return new Plan(Kind.REFERENCE, hash, new byte[0]);
		return new Plan(Kind.DIRECTORY, hash, directoryMessage(parts, wanted == null ? new int[0] : wanted, flags));
	}

	static byte[] directoryMessage(Parts parts, int[] wanted, int flags) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
		byte[] directory = parts.directoryBytes();
		varint(out, directory.length);
		out.writeBytes(directory);
		int[] valid = Arrays.stream(wanted).filter(i -> i >= 0 && i < parts.sections.length).distinct().sorted().toArray();
		varint(out, valid.length);
		for (int i : valid) {
			varint(out, i);
			varint(out, parts.sections[i].length);
			out.writeBytes(parts.sections[i]);
		}
		return LinkCodec.packPlain(out.toByteArray(), flags);
	}

	public static final class Outcome {
		public byte @Nullable [] body;
		public @Nullable Parts parts;
		public int[] missing = new int[0];
		public boolean whole;
		public @Nullable Directory directory;
		public final List<byte[]> learned = new ArrayList<>();
		public int fromStore;
	}

	public interface Source {
		byte @Nullable [] get(long hash);
	}

	public static Outcome fromReference(Source store, long directoryHash) {
		Outcome outcome = new Outcome();
		byte[] bytes = store.get(directoryHash);
		Directory directory = bytes == null ? null : readDirectory(bytes);
		if (directory == null) {
			outcome.whole = true;
			return outcome;
		}
		return resolve(store, directory, new HashMap<>(), outcome);
	}

	public static Outcome fromMessage(Source store, byte[] blob) {
		Outcome outcome = new Outcome();
		try {
			Reader in = new Reader(LinkCodec.unpack(blob).bytes(), 0);
			byte[] bytes = in.take(in.varint(), MAX_PART * 2 + MAX_SECTIONS * 8 + 64);
			Directory directory = readDirectory(bytes);
			if (directory == null) {
				outcome.whole = true;
				return outcome;
			}
			outcome.directory = directory;
			outcome.learned.add(bytes);
			Map<Integer, byte[]> inline = new HashMap<>();
			int n = in.varint();
			if (n < 0 || n > directory.hashes().length) throw new IOException("too many sections");
			for (int k = 0; k < n; k++) {
				int index = in.varint();
				byte[] section = in.take(in.varint(), MAX_SECTION);
				if (index >= 0 && index < directory.hashes().length && LinkCodec.hash(section) == directory.hashes()[index]) {
					inline.put(index, section);
					outcome.learned.add(section);
				}
			}
			return resolve(store, directory, inline, outcome);
		} catch (IOException | RuntimeException e) {
			outcome.whole = true;
			return outcome;
		}
	}

	private static Outcome resolve(Source store, Directory directory, Map<Integer, byte[]> inline, Outcome outcome) {
		outcome.directory = directory;
		int n = directory.hashes().length;
		byte[][] sections = new byte[n][];
		int[] missing = new int[n];
		int count = 0;
		for (int i = 0; i < n; i++) {
			byte[] section = inline.get(i);
			if (section == null) {
				section = store.get(directory.hashes()[i]);
				if (section != null) outcome.fromStore++;
			}
			if (section == null) missing[count++] = i;
			sections[i] = section;
		}
		if (count > 0) {
			outcome.missing = Arrays.copyOf(missing, count);
			return outcome;
		}
		byte[] body = assemble(directory, sections);
		if (body == null) {
			outcome.whole = true;
			return outcome;
		}
		outcome.body = body;
		outcome.parts = new Parts(directory, sections);
		return outcome;
	}

	public static byte[] manifest(int[] xs, int[] zs, long[] hashes) {
		ByteBuffer buffer = ByteBuffer.allocate(4 + 16 * xs.length);
		buffer.putInt(xs.length);
		for (int i = 0; i < xs.length; i++) buffer.putInt(xs[i]).putInt(zs[i]).putLong(hashes[i]);
		return buffer.array();
	}
}
