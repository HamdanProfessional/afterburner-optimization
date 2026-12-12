package com.afterburner.chunk;

import net.minecraft.Util;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

public final class ParallelWorldgen {
	private static final Map<ServerLevel, ChunkLocks> LOCKS = new WeakHashMap<>();

	private static volatile boolean failed;

	private static final boolean WORKERS = Math.min(Runtime.getRuntime().availableProcessors() - 1, Integer.getInteger("max.bg.threads", 255)) > 1;

	private ParallelWorldgen() {
	}

	public static CompletableFuture<ChunkAccess> apply(ChunkStep step, ServerLevel level, ChunkAccess chunk,
			Supplier<CompletableFuture<ChunkAccess>> work) {
		if (failed || !WORKERS || !chunk.getPersistedStatus().isBefore(step.targetStatus())) {
			return work.get();
		}
		int write, read;
		if (step.blockStateWriteRadius() > 0) {
			write = step.blockStateWriteRadius();
			read = write + 1;
		} else if (step.targetStatus() == ChunkStatus.INITIALIZE_LIGHT) {
			write = 0;
			read = 0;
		} else {
			return work.get();
		}
		ChunkPos pos = chunk.getPos();
		return locks(level).run(pos, write, read, () -> {
			try {
				return work.get();
			} catch (RuntimeException e) {
				failed = true;
				com.afterburner.Afterburner.LOGGER.error("A world generation step failed in parallel; Afterburner goes back to one thread for the rest of this run", e);
				throw new IllegalStateException("Generating " + step.targetStatus().getName() + " for chunk " + pos.x
						+ ", " + pos.z + " failed (Afterburner runs this step in parallel; -Dafterburner.parallelWorldgen=false turns that off)", e);
			}
		});
	}

	private static ChunkLocks locks(ServerLevel level) {
		synchronized (LOCKS) {
			return LOCKS.computeIfAbsent(level, l -> new ChunkLocks(Util.backgroundExecutor()));
		}
	}
}
