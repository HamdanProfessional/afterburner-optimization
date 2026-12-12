package com.afterburner.client.network;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

final class ChunkCache {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final Pattern FILE = Pattern.compile("(-?\\d+)_(-?\\d+)_([0-9a-f]{16})\\.bin");
	static final int MANIFEST_SIZE = 2047;
	static final int MOST_BYTES = 256 * 1024;
	private static final int KEEP_FILES = 12000;
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "Afterburner chunk cache");
		thread.setDaemon(true);
		return thread;
	});

	private static final Map<Long, Long> HASHES = new HashMap<>();
	private static final Map<Long, Long> TIMES = new HashMap<>();
	private static Path folder;

	private ChunkCache() {
	}

	private static String clean(String name) {
		String clean = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
		return clean.isEmpty() || clean.chars().allMatch(c -> c == '.') ? "_" : clean;
	}

	private static long place(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	static void open(Minecraft minecraft, String server, String dimension, Runnable then) {
		Path next = minecraft.gameDirectory.toPath().resolve("afterburner").resolve("chunkcache").resolve(clean(server)).resolve(clean(dimension));
		IO.execute(() -> {
			synchronized (ChunkCache.class) {
				folder = next;
				HASHES.clear();
				TIMES.clear();
				if (Files.isDirectory(next)) {
					try (Stream<Path> files = Files.list(next)) {
						files.forEach(file -> {
							String name = file.getFileName().toString();
							if (name.endsWith(".tmp")) {
								try {
									Files.deleteIfExists(file);
								} catch (IOException ignored) {
								}
								return;
							}
							Matcher m = FILE.matcher(name);
							if (!m.matches()) return;
							long key;
							try {
								key = place(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
							} catch (NumberFormatException e) {
								return;
							}
							HASHES.put(key, Long.parseUnsignedLong(m.group(3), 16));
							try {
								TIMES.put(key, Files.getLastModifiedTime(file).toMillis());
							} catch (IOException e) {
								TIMES.put(key, 0L);
							}
						});
					} catch (IOException e) {
						LOGGER.warn("Could not read the chunk cache {}", next, e);
					}
				}
			}
			then.run();
		});
	}

	static synchronized byte[] manifest() {
		List<Long> places = new ArrayList<>(HASHES.keySet());
		places.sort(Comparator.comparing((Long p) -> TIMES.getOrDefault(p, 0L)).reversed());
		if (places.size() > MANIFEST_SIZE) places = places.subList(0, MANIFEST_SIZE);
		ByteBuffer buffer = ByteBuffer.allocate(4 + 16 * places.size());
		buffer.putInt(places.size());
		for (long p : places) {
			buffer.putInt((int) (p >> 32)).putInt((int) p).putLong(HASHES.get(p));
		}
		return buffer.array();
	}

	private static Path file(int x, int z, long hash) {
		return folder.resolve(x + "_" + z + "_" + String.format("%016x", hash) + ".bin");
	}

	static synchronized byte @Nullable [] read(int x, int z, long hash) {
		Long have = HASHES.get(place(x, z));
		if (folder == null || have == null || have != hash) return null;
		try {
			Path file = file(x, z, hash);
			if (Files.size(file) > MOST_BYTES) return null;
			byte[] blob = Files.readAllBytes(file);
			TIMES.put(place(x, z), System.currentTimeMillis());
			IO.execute(() -> {
				try {
					Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
				} catch (IOException ignored) {
				}
			});
			return blob;
		} catch (IOException e) {
			return null;
		}
	}

	static void store(int x, int z, long hash, byte[] blob) {
		IO.execute(() -> {
			synchronized (ChunkCache.class) {
				if (folder == null || blob.length > MOST_BYTES) return;
				try {
					Files.createDirectories(folder);
					Long old = HASHES.get(place(x, z));
					if (old != null && old == hash) return;
					Path file = file(x, z, hash);
					Path temporary = folder.resolve(file.getFileName() + ".tmp");
					Files.write(temporary, blob);
					Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
					if (old != null) Files.deleteIfExists(file(x, z, old));
					HASHES.put(place(x, z), hash);
					TIMES.put(place(x, z), System.currentTimeMillis());
					if (HASHES.size() > KEEP_FILES) prune();
				} catch (IOException e) {
					LOGGER.warn("Could not keep chunk {}, {}", x, z, e);
				}
			}
		});
	}

	private static void prune() {
		List<Long> places = new ArrayList<>(HASHES.keySet());
		places.sort(Comparator.comparing((Long p) -> TIMES.getOrDefault(p, 0L)));
		for (long p : places.subList(0, places.size() / 10)) {
			try {
				Files.deleteIfExists(file((int) (p >> 32), (int) p, HASHES.get(p)));
			} catch (IOException ignored) {
			}
			HASHES.remove(p);
			TIMES.remove(p);
		}
	}
}
