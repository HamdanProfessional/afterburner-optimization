package com.afterburner.network;

import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

public final class SectionStore implements SectionLink.Source, AutoCloseable {
	private static final byte[] MAGIC = {'A', 'B', 'S', 'C', 0, 0, 0, 1};
	private static final int HEADER = 8, RECORD = 21;
	private static final byte SECTION = 'S', DIRECTORY = 'D', PLACE = 'P';
	private static final int MAX_PLACES = 60000;
	private static final int MAX_ENTRIES = 600000;

	private record Entry(long offset, int packed, int size, byte type) {
	}

	private static final class Place {
		long directory, tick;
		boolean written;
	}

	private final Path file;
	private final long maxBytes;
	private FileChannel channel;
	private long end;
	private long tick;
	private final Map<Long, Entry> entries = new HashMap<>();
	private final Map<String, Map<Long, Place>> places = new HashMap<>();
	public int rejected, cutOff, compactions, busy;
	private final ReentrantLock lock = new ReentrantLock();
	private volatile boolean compacting;

	private boolean tryLock() {
		try {
			return lock.tryLock(5, java.util.concurrent.TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return false;
		}
	}

	public SectionStore(Path file, long maxBytes) throws IOException {
		this.file = file;
		this.maxBytes = Math.max(maxBytes, 1 << 20);
		try {
			open();
		} catch (IOException | RuntimeException e) {
			try {
				if (channel != null) channel.close();
			} catch (IOException ignored) {
			}
			throw e;
		}
	}

	private static long placeKey(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	private void open() throws IOException {
		Files.createDirectories(file.getParent());
		channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
		entries.clear();
		places.clear();
		long size = channel.size();
		boolean good = false;
		if (size >= HEADER) {
			ByteBuffer header = ByteBuffer.allocate(HEADER);
			channel.read(header, 0);
			good = Arrays.equals(header.array(), MAGIC);
		}
		if (!good) {
			channel.truncate(0);
			channel.write(ByteBuffer.wrap(MAGIC), 0);
			end = HEADER;
			return;
		}
		end = scan(size);
		while (placeCount() > MAX_PLACES) trimPlaces();
		if (end < size) {
			cutOff++;
			channel.truncate(end);
		}
	}

	private long scan(long size) throws IOException {
		long at = HEADER;
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 1 << 16))) {
			in.skipNBytes(HEADER);
			while (at < size) {
				if (entries.size() >= MAX_ENTRIES) return at;
				int type = in.read();
				if (type == SECTION || type == DIRECTORY) {
					long hash = in.readLong();
					int length = in.readInt(), packed = in.readInt(), check = in.readInt();
					if (length < 0 || length > maxRaw(type) || packed < 0 || packed > maxRaw(type) + 1024 || at + RECORD + packed > size) return at;
					byte[] data = in.readNBytes(packed);
					if (data.length != packed) return at;
					if (check(hash, length, packed, data) == check) entries.put(hash, new Entry(at, packed, length, (byte) type));
					else rejected++;
					at += RECORD + packed;
				} else if (type == PLACE) {
					int dimension = in.readUnsignedByte();
					byte[] name = in.readNBytes(dimension);
					int x = in.readInt(), z = in.readInt();
					long directory = in.readLong();
					int check = in.readInt();
					if (name.length != dimension) return at;
					if (placeCheck(name, x, z, directory) == check) {
						Place place = places.computeIfAbsent(new String(name, StandardCharsets.UTF_8), k -> new HashMap<>()).computeIfAbsent(placeKey(x, z), k -> new Place());
						place.directory = directory;
						place.tick = ++tick;
					} else {
						rejected++;
					}
					at += 1 + 1 + dimension + 4 + 4 + 8 + 4;
				} else {
					return at;
				}
			}
		} catch (EOFException e) {
			return at;
		}
		return at;
	}

	private static int maxRaw(int type) {
		return type == DIRECTORY ? 2 * SectionLink.MAX_PART + SectionLink.MAX_SECTIONS * 8 + 64 : SectionLink.MAX_SECTION;
	}

	private static int check(long hash, int length, int packed, byte[] data) {
		CRC32 crc = new CRC32();
		ByteBuffer header = ByteBuffer.allocate(16).putLong(hash).putInt(length).putInt(packed);
		crc.update(header.array());
		crc.update(data);
		return (int) crc.getValue();
	}

	private static int placeCheck(byte[] name, int x, int z, long directory) {
		CRC32 crc = new CRC32();
		crc.update(name);
		crc.update(ByteBuffer.allocate(16).putInt(x).putInt(z).putLong(directory).array());
		return (int) crc.getValue();
	}

	private static byte[] deflate(byte[] raw) {
		Deflater deflater = new Deflater(6);
		try {
			deflater.setInput(raw);
			deflater.finish();
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(raw.length / 2 + 16);
			byte[] buffer = new byte[4096];
			while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer));
			return out.toByteArray();
		} finally {
			deflater.end();
		}
	}

	private static byte @Nullable [] inflate(byte[] data, int size) {
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(data);
			byte[] raw = new byte[size];
			int n = 0;
			while (n < size && !inflater.finished()) {
				int got = inflater.inflate(raw, n, size - n);
				if (got == 0 && (inflater.needsInput() || inflater.needsDictionary())) return null;
				n += got;
			}
			if (n != size || inflater.inflate(new byte[1]) != 0 || !inflater.finished()) return null;
			return raw;
		} catch (DataFormatException e) {
			return null;
		} finally {
			inflater.end();
		}
	}

	private byte[] record(byte type, long hash, byte[] raw) {
		byte[] data = deflate(raw);
		ByteBuffer b = ByteBuffer.allocate(RECORD + data.length);
		b.put(type).putLong(hash).putInt(raw.length).putInt(data.length).putInt(check(hash, raw.length, data.length, data)).put(data);
		return b.array();
	}

	private boolean append(byte[] bytes) throws IOException {
		if (end + bytes.length > maxBytes) {
			compact();
			if (end + bytes.length > maxBytes) return false;
		}
		ByteBuffer buffer = ByteBuffer.wrap(bytes);
		long at = end;
		while (buffer.hasRemaining()) at += channel.write(buffer, at);
		end = at;
		return true;
	}

	public boolean has(long hash) {
		lock.lock();
		try {
			return entries.containsKey(hash);
		} finally {
			lock.unlock();
		}
	}

	public long put(byte[] raw, boolean directory) throws IOException {
		lock.lock();
		try {
			byte type = directory ? DIRECTORY : SECTION;
			if (raw.length > maxRaw(type)) return 0;
			long hash = LinkCodec.hash(raw);
			if (entries.containsKey(hash)) return hash;
			byte[] record = record(type, hash, raw);
			if (!append(record)) return 0;
			entries.put(hash, new Entry(end - record.length, record.length - RECORD, raw.length, type));
			return hash;
		} finally {
			lock.unlock();
		}
	}

	@Override
	public byte @Nullable [] get(long hash) {
		if (compacting || !tryLock()) {
			busy++;
			return null;
		}
		try {
			Entry entry = entries.get(hash);
			if (entry == null) return null;
			byte[] raw = read(entry, hash);
			if (raw == null) {
				entries.remove(hash);
				rejected++;
			}
			return raw;
		} finally {
			lock.unlock();
		}
	}

	private byte @Nullable [] read(Entry entry, long hash) {
		try {
			if (entry.offset + RECORD + entry.packed > end) return null;
			ByteBuffer b = ByteBuffer.allocate(RECORD + entry.packed);
			long at = entry.offset;
			while (b.hasRemaining()) {
				int n = channel.read(b, at);
				if (n < 0) return null;
				at += n;
			}
			b.flip();
			byte type = b.get();
			long storedHash = b.getLong();
			int size = b.getInt(), packed = b.getInt(), check = b.getInt();
			byte[] data = new byte[packed];
			if (type != entry.type || storedHash != hash || size != entry.size || packed != entry.packed) return null;
			b.get(data);
			if (check(hash, size, packed, data) != check) return null;
			byte[] raw = inflate(data, size);
			return raw != null && raw.length == size && LinkCodec.hash(raw) == hash ? raw : null;
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	public void setChunk(String dimension, int x, int z, long directory) throws IOException {
		lock.lock();
		try {
			byte[] name = dimension.getBytes(StandardCharsets.UTF_8);
			if (name.length > 255) name = Arrays.copyOf(name, 255);
			String key = new String(name, StandardCharsets.UTF_8);
			Place place = places.computeIfAbsent(key, k -> new HashMap<>()).computeIfAbsent(placeKey(x, z), k -> new Place());
			place.tick = ++tick;
			if (place.written && place.directory == directory) return;
			ByteBuffer b = ByteBuffer.allocate(1 + 1 + name.length + 16 + 4);
			b.put(PLACE).put((byte) name.length).put(name).putInt(x).putInt(z).putLong(directory).putInt(placeCheck(name, x, z, directory));
			place.directory = directory;
			place.written = append(b.array());
			if (placeCount() > MAX_PLACES) trimPlaces();
		} finally {
			lock.unlock();
		}
	}

	private int placeCount() {
		int n = 0;
		for (Map<Long, Place> p : places.values()) n += p.size();
		return n;
	}

	private void trimPlaces() {
		List<long[]> all = new ArrayList<>();
		List<String> names = new ArrayList<>(places.keySet());
		for (int d = 0; d < names.size(); d++) {
			for (Map.Entry<Long, Place> e : places.get(names.get(d)).entrySet()) all.add(new long[]{e.getValue().tick, d, e.getKey()});
		}
		all.sort((a, b) -> Long.compare(a[0], b[0]));
		for (long[] old : all.subList(0, all.size() / 10)) places.get(names.get((int) old[1])).remove(old[2]);
	}

	public byte[] manifest(String dimension, int most) {
		lock.lock();
		try {
			Map<Long, Place> map = places.getOrDefault(dimension, Map.of());
			List<Map.Entry<Long, Place>> list = new ArrayList<>();
			for (Map.Entry<Long, Place> e : map.entrySet()) {
				if (entries.containsKey(e.getValue().directory)) list.add(e);
			}
			list.sort((a, b) -> Long.compare(b.getValue().tick, a.getValue().tick));
			if (list.size() > most) list = list.subList(0, most);
			int[] xs = new int[list.size()], zs = new int[list.size()];
			long[] hashes = new long[list.size()];
			for (int i = 0; i < list.size(); i++) {
				long key = list.get(i).getKey();
				xs[i] = (int) (key >> 32);
				zs[i] = (int) key;
				hashes[i] = list.get(i).getValue().directory;
			}
			return SectionLink.manifest(xs, zs, hashes);
		} finally {
			lock.unlock();
		}
	}

	public long size() {
		lock.lock();
		try {
			return end;
		} finally {
			lock.unlock();
		}
	}

	public int pieces() {
		lock.lock();
		try {
			return entries.size();
		} finally {
			lock.unlock();
		}
	}

	private void compact() throws IOException {
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		compacting = true;
		try {
			doCompact(temporary);
			compactions++;
		} catch (IOException | RuntimeException e) {
			try {
				Files.deleteIfExists(temporary);
			} catch (IOException ignored) {
			}
			if (!channel.isOpen()) channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
			channel.truncate(0);
			channel.write(ByteBuffer.wrap(MAGIC), 0);
			end = HEADER;
			entries.clear();
			places.clear();
			if (e instanceof IOException io) throw io;
			throw (RuntimeException) e;
		} finally {
			compacting = false;
		}
	}

	private void doCompact(Path temporary) throws IOException {
		record Ranked(String dimension, long key, Place place) {
		}
		List<Ranked> ranked = new ArrayList<>();
		for (Map.Entry<String, Map<Long, Place>> d : places.entrySet()) {
			for (Map.Entry<Long, Place> p : d.getValue().entrySet()) ranked.add(new Ranked(d.getKey(), p.getKey(), p.getValue()));
		}
		ranked.sort((a, b) -> Long.compare(b.place.tick, a.place.tick));
		long budget = maxBytes / 10 * 7, used = HEADER;
		Set<Long> keep = new HashSet<>();
		List<Ranked> kept = new ArrayList<>();
		for (Ranked r : ranked) {
			Entry directory = entries.get(r.place.directory);
			if (directory == null) continue;
			byte[] raw = read(directory, r.place.directory);
			SectionLink.Directory parsed = raw == null ? null : SectionLink.readDirectory(raw);
			if (parsed == null) continue;
			long add = 1 + 1 + r.dimension.getBytes(StandardCharsets.UTF_8).length + 24;
			List<Long> need = new ArrayList<>();
			boolean addedDirectory = keep.add(r.place.directory);
			if (addedDirectory) {
				need.add(r.place.directory);
				add += RECORD + directory.packed;
			}
			boolean complete = true;
			for (long h : parsed.hashes()) {
				Entry e = entries.get(h);
				if (e == null) {
					complete = false;
					break;
				}
				if (!keep.contains(h) && !need.contains(h)) {
					need.add(h);
					add += RECORD + e.packed;
				}
			}
			if (!complete) {
				if (addedDirectory) keep.remove(r.place.directory);
				continue;
			}
			if (used + add > budget) {
				if (addedDirectory) keep.remove(r.place.directory);
				break;
			}
			used += add;
			keep.addAll(need);
			kept.add(r);
		}
		Map<Long, Entry> moved = new HashMap<>();
		long at = HEADER;
		try (FileChannel out = FileChannel.open(temporary, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
			out.write(ByteBuffer.wrap(MAGIC), 0);
			for (long hash : keep) {
				Entry e = entries.get(hash);
				ByteBuffer b = ByteBuffer.allocate(RECORD + e.packed);
				long from = e.offset;
				while (b.hasRemaining()) {
					int n = channel.read(b, from);
					if (n < 0) throw new IOException("short record");
					from += n;
				}
				b.flip();
				byte[] data = Arrays.copyOfRange(b.array(), RECORD, b.capacity());
				int size = b.getInt(1 + 8), packed = b.getInt(1 + 8 + 4), check = b.getInt(1 + 8 + 8);
				if (check(hash, size, packed, data) != check) continue;
				while (b.hasRemaining()) at += out.write(b, at);
				moved.put(hash, new Entry(at - (RECORD + e.packed), e.packed, e.size, e.type));
			}
			for (int i = kept.size() - 1; i >= 0; i--) {
				Ranked r = kept.get(i);
				if (!moved.containsKey(r.place.directory)) continue;
				byte[] name = r.dimension.getBytes(StandardCharsets.UTF_8);
				ByteBuffer b = ByteBuffer.allocate(1 + 1 + name.length + 16 + 4);
				int x = (int) (r.key >> 32), z = (int) r.key;
				b.put(PLACE).put((byte) name.length).put(name).putInt(x).putInt(z).putLong(r.place.directory).putInt(placeCheck(name, x, z, r.place.directory));
				b.flip();
				while (b.hasRemaining()) at += out.write(b, at);
			}
			out.force(false);
		}
		channel.close();
		Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
		channel = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE);
		end = at;
		entries.clear();
		entries.putAll(moved);
		for (Map<Long, Place> d : places.values()) d.values().removeIf(p -> !moved.containsKey(p.directory));
		places.values().removeIf(Map::isEmpty);
		for (Map<Long, Place> d : places.values()) {
			for (Place p : d.values()) p.written = true;
		}
	}

	@Override
	public void close() throws IOException {
		lock.lock();
		try {
			channel.close();
		} finally {
			lock.unlock();
		}
	}
}
