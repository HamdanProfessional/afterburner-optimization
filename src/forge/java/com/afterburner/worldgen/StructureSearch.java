package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.structure.StructureCheck;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class StructureSearch {
	private static volatile @Nullable Thread thread;
	private static final ExecutorService SEARCHES = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Afterburner structure search");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		thread = t;
		return t;
	});
	private static final Map<ServerLevel, StructureManager> MANAGERS = new WeakHashMap<>();

	private StructureSearch() {
	}

	private static volatile @Nullable Thread serverThread;

	public static boolean serverThread() {
		return Thread.currentThread() == serverThread;
	}

	public static boolean onSearchThread() {
		return Thread.currentThread() == thread;
	}

	public static <T> void run(ServerLevel level, Supplier<@Nullable T> search, Consumer<@Nullable T> done) {
		serverThread = Thread.currentThread();
		SEARCHES.execute(() -> {
			T result = null;
			try {
				result = search.get();
			} catch (RuntimeException e) {
				Afterburner.LOGGER.error("Afterburner's structure search failed", e);
			}
			T found = result;
			level.getServer().execute(() -> done.accept(found));
		});
	}

	public static StructureManager manager(ServerLevel level) {
		synchronized (MANAGERS) {
			return MANAGERS.computeIfAbsent(level, l -> {
				StructureCheck check = new StructureCheck(l.getChunkSource().chunkScanner(), l.registryAccess(), l.getServer().getStructureManager(),
						l.dimension(), l.getChunkSource().getGenerator(), l.getChunkSource().randomState(), l,
						l.getChunkSource().getGenerator().getBiomeSource(), l.getSeed(), l.getServer().getFixerUpper());
				return new StructureManager(l, l.getServer().getWorldData().worldGenOptions(), check);
			});
		}
	}
}
