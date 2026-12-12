package com.afterburner.client.network;

import com.afterburner.network.SectionLink;
import com.afterburner.network.SectionStore;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

final class SectionCache {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final int MANIFEST_SIZE = ChunkCache.MANIFEST_SIZE;
	private static final long MAX_BYTES = Math.clamp(Long.getLong("afterburner.chunkCacheMB", 64), 2, 4096) << 20;
	private static final int MOST_QUEUED = 512;
	private static final ThreadPoolExecutor IO = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(), r -> {
		Thread thread = new Thread(r, "Afterburner section cache");
		thread.setDaemon(true);
		return thread;
	});

	private static void write(SectionStore s, java.util.function.Consumer<SectionStore> task) {
		if (s == null || IO.getQueue().size() >= MOST_QUEUED) return;
		IO.execute(() -> task.accept(s));
	}
	private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread thread = new Thread(r, "Afterburner section cache timer");
		thread.setDaemon(true);
		return thread;
	});
	private static final SectionLink.Source NONE = hash -> null;

	private static volatile SectionStore store;
	private static String openedFor;

	private SectionCache() {
	}

	static void open(Minecraft minecraft, String server, Runnable then) {
		Path root = minecraft.gameDirectory.toPath().resolve("afterburner");
		IO.execute(() -> {
			if (store == null || !server.equals(openedFor)) {
				try {
					if (store != null) store.close();
				} catch (IOException ignored) {
				}
				store = null;
				openedFor = server;
				try {
					deleteTree(root.resolve("chunkcache").resolve(ChunkCache.clean(server)));
					SectionStore opened = new SectionStore(root.resolve("chunkcache2").resolve(ChunkCache.clean(server)).resolve("sections.pack"), MAX_BYTES);
					if (opened.rejected > 0) LOGGER.warn("The chunk cache for {} had {} damaged records, left out", server, opened.rejected);
					store = opened;
				} catch (IOException | RuntimeException e) {
					LOGGER.warn("Could not open the chunk cache for {}, going without it", server, e);
				}
			}
			then.run();
		});
	}

	static byte[] manifest(String dimension) {
		SectionStore s = store;
		return s == null ? new byte[4] : s.manifest(dimension, MANIFEST_SIZE);
	}

	static SectionLink.Source source() {
		SectionStore s = store;
		return s == null ? NONE : s;
	}

	static void learn(List<byte[]> pieces) {
		if (pieces.isEmpty()) return;
		write(store, s -> {
			try {
				for (int i = 0; i < pieces.size(); i++) s.put(pieces.get(i), i == 0);
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("Could not keep what the server sent in the chunk cache", e);
			}
		});
	}

	static void remember(String dimension, SectionLink.Parts parts) {
		if (parts == null) return;
		write(store, s -> {
			try {
				long directory = s.put(parts.directoryBytes(), true);
				if (directory == 0) return;
				for (int i = 0; i < parts.sections.length; i++) {
					if (!s.has(parts.directory.hashes()[i])) s.put(parts.sections[i], false);
				}
				s.setChunk(dimension, parts.directory.x(), parts.directory.z(), directory);
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("Could not keep a chunk in the chunk cache", e);
			}
		});
	}

	static void rememberWhole(String dimension, byte[] body) {
		write(store, s -> {
			SectionLink.Parts parts = SectionLink.parse(body);
			if (parts == null) return;
			try {
				long directory = s.put(parts.directoryBytes(), true);
				if (directory == 0) return;
				for (int i = 0; i < parts.sections.length; i++) {
					if (!s.has(parts.directory.hashes()[i])) s.put(parts.sections[i], false);
				}
				s.setChunk(dimension, parts.directory.x(), parts.directory.z(), directory);
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("Could not keep a chunk in the chunk cache", e);
			}
		});
	}

	static void later(long millis, Runnable run) {
		TIMER.schedule(run, millis, TimeUnit.MILLISECONDS);
	}

	private static void deleteTree(Path folder) {
		if (!Files.isDirectory(folder)) return;
		try (Stream<Path> files = Files.walk(folder)) {
			files.sorted(Comparator.reverseOrder()).forEach(file -> {
				try {
					Files.deleteIfExists(file);
				} catch (IOException ignored) {
				}
			});
		} catch (IOException ignored) {
		}
	}
}
