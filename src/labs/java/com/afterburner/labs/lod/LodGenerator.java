package com.afterburner.labs.lod;

import com.afterburner.labs.worldgen.FarLand;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

final class LodGenerator {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final boolean ALLOWED = !"false".equals(System.getProperty("afterburner.farLand"));
	static final AtomicLong MADE = new AtomicLong(), MADE_NANOS = new AtomicLong();
	private static final int REST = Integer.getInteger("afterburner.farLandRest",
			Runtime.getRuntime().availableProcessors() <= 4 ? 1 : 0);

	static final class Job {
		final LodWorld world;
		final int level, nx, nz;
		final LodWorker.Request request;
		final int[] sheets;
		int next;
		volatile boolean done;

		Job(LodWorker.Request request, int[] sheets) {
			this.world = request.world;
			this.level = request.level;
			this.nx = request.nx;
			this.nz = request.nz;
			this.request = request;
			this.sheets = sheets;
		}
	}

	record Made(Job job, int sx, int sz, FarLand.@Nullable Sheet sheet) {
	}

	private final LodWorker worker;
	private final LodWorld world;
	private @Nullable ServerLevel level;
	private final Long2ObjectOpenHashMap<Job> jobs = new Long2ObjectOpenHashMap<>();
	private @Nullable Thread thread;
	private volatile boolean stopping, failed;
	private int errors;

	private LodGenerator(LodWorker worker, LodWorld world, ServerLevel level) {
		this.worker = worker;
		this.world = world;
		this.level = level;
	}

	static @Nullable LodGenerator create(LodWorker worker, LodWorld world, ClientLevel clientLevel) {
		if (!ALLOWED) return null;
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server == null) return null;
		ServerLevel level = server.getLevel(clientLevel.dimension());
		if (level == null || !FarLand.possible(level)) return null;
		return new LodGenerator(worker, world, level);
	}

	boolean usable() {
		return LodSettings.unseenLand() && !failed && !stopping;
	}

	void submit(LodWorker.Request request, int[] sheets) {
		Job job = new Job(request, sheets);
		request.job = job;
		synchronized (jobs) {
			Job old = jobs.put(LodWorld.key(job.level, job.nx, job.nz), job);
			if (old != null) worker.made(new Made(old, 0, 0, null));
			if (thread == null) {
				Thread t = new Thread(this::run, "Afterburner far land");
				t.setDaemon(true);
				t.setPriority(Thread.MIN_PRIORITY);
				thread = t;
				t.start();
			}
		}
		LockSupport.unpark(thread);
	}

	void stop() {
		stopping = true;
		Thread t;
		synchronized (jobs) {
			t = thread;
			if (t == null) level = null;
		}
		if (t == null) return;
		LockSupport.unpark(t);
		try {
			t.join(250);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void run() {
		try {
			work();
		} catch (Throwable t) {
			failed = true;
			LOGGER.error("[Afterburner] Making far land failed; it's off for this world", t);
		} finally {
			synchronized (jobs) {
				for (Job job : jobs.values()) worker.made(new Made(job, 0, 0, null));
				jobs.clear();
			}
		}
	}

	private void work() {
		FarLand.Sampler sampler = null;
		while (!stopping && !failed) {
			Job job = next();
			if (job == null) {
				LockSupport.parkNanos(50_000_000L);
				continue;
			}
			try {
				if (sampler == null) {
					sampler = setUp();
					if (sampler == null) {
						failed = true;
						break;
					}
				}
				int i = job.sheets[job.next++];
				int sx = job.nx * LodMesher.SHEETS + (i & 7), sz = job.nz * LodMesher.SHEETS + (i >> 3);
				int span = LodSheet.SIZE << job.level;
				long t0 = System.nanoTime();
				FarLand.Sheet sheet = sampler.sheet(job.level, sx * span, sz * span);
				long took = System.nanoTime() - t0;
				MADE_NANOS.addAndGet(took);
				MADE.incrementAndGet();
				worker.made(new Made(job, sx, sz, sheet));
				rest(took * REST);
			} catch (Throwable t) {
				if (errors++ < 10) LOGGER.error("[Afterburner] Making far land failed", t);
				if (errors >= 10) failed = true;
			}
			if (job.next >= job.sheets.length || failed) finish(job);
		}
	}

	private void rest(long nanos) {
		if (nanos <= 0) return;
		long until = System.nanoTime() + nanos;
		for (long left = nanos; !stopping && left > 0; left = until - System.nanoTime()) {
			LockSupport.parkNanos(left);
		}
	}

	private FarLand.@Nullable Sampler setUp() {
		ServerLevel l = level;
		level = null;
		if (l == null) return null;
		try {
			FarLand land = FarLand.of(l);
			if (land == null) return null;
			if (land.minY != world.minY || land.topY != world.minY + world.height) {
				LOGGER.info("[Afterburner] Not making far land: the generator's height ({} to {}) isn't the world's ({} to {})",
						land.minY, land.topY, world.minY, world.minY + world.height);
				return null;
			}
			return land.sampler();
		} catch (RuntimeException e) {
			LOGGER.error("[Afterburner] Couldn't set up making far land; it's off for this world", e);
			return null;
		}
	}

	private @Nullable Job next() {
		boolean on = LodSettings.unseenLand();
		List<Job> gone = null;
		Job best = null;
		synchronized (jobs) {
			for (Iterator<Job> it = jobs.values().iterator(); it.hasNext(); ) {
				Job job = it.next();
				boolean wanted = on && worker.requests.get(LodWorld.key(job.level, job.nx, job.nz)) == job.request;
				if (!wanted) {
					it.remove();
					if (gone == null) gone = new ArrayList<>();
					gone.add(job);
					continue;
				}
				if (best == null || job.request.priority < best.request.priority) best = job;
			}
		}
		if (gone != null) for (Job job : gone) worker.made(new Made(job, 0, 0, null));
		return best;
	}

	private void finish(Job job) {
		synchronized (jobs) {
			jobs.remove(LodWorld.key(job.level, job.nx, job.nz), job);
		}
		worker.made(new Made(job, 0, 0, null));
	}
}
