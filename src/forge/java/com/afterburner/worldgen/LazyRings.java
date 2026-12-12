package com.afterburner.worldgen;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.Platform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Supplier;

public final class LazyRings {
	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("afterburner");
	private static final int REACH = 16;
	private static final boolean ON = Features.LAZY_RINGS.enabled()
			&& (Platform.isClient() || Boolean.getBoolean("afterburner.lazyRingsOnServers")) && alone();
	private static volatile boolean broken;
	private static final AtomicBoolean TOLD = new AtomicBoolean();
	private static final ThreadLocal<Ring> BUILDING = new ThreadLocal<>();
	private static final boolean LOG = Boolean.getBoolean("afterburner.lazyRingsLog");

	private final Map<ConcentricRingsStructurePlacement, Ring> rings = new ConcurrentHashMap<>();
	private volatile boolean hurry;

	public interface Owner {
		LazyRings afterburner$lazyRings();
	}

	public static boolean broken() {
		return broken;
	}

	private static boolean active() {
		return ON && !broken && !MixinFailures.failed(Features.LAZY_RINGS);
	}

	public void begin(long seed, ConcentricRingsStructurePlacement placement) {
		BUILDING.set(active() && placement.count() > 0 ? new Ring(seed, placement) : null);
	}

	public CompletableFuture<List<ChunkPos>> end(ConcentricRingsStructurePlacement placement, CompletableFuture<List<ChunkPos>> places) {
		Ring ring = BUILDING.get();
		BUILDING.remove();
		if (ring == null) return places;
		if (places == null) {
			ring.flush();
			return null;
		}
		if (ring.queued != ring.size() || ring.wrapped != ring.size()) {
			LOGGER.info("[Afterburner] Stronghold search on demand is off for {}: {} searches queued for {} starts", placement, ring.queued, ring.size());
			ring.flush();
			return places;
		}
		ring.places = places;
		rings.put(placement, ring);
		if (LOG) LOGGER.info("[Afterburner] {} stronghold searches wait until needed", ring.size());
		if (hurry) ring.flush();
		return places;
	}

	public static Supplier<ChunkPos> search(Supplier<ChunkPos> search) {
		Ring ring = BUILDING.get();
		return ring == null ? search : ring.wrap(search);
	}

	public static Executor later(Executor workers) {
		Ring ring = BUILDING.get();
		if (ring == null) return workers;
		ring.workers = workers;
		return ring::queue;
	}

	public void hurry() {
		if (hurry) return;
		hurry = true;
		for (Ring ring : rings.values()) ring.flush();
	}

	public static Ring ring(ChunkGeneratorStructureState state, ConcentricRingsStructurePlacement placement) {
		if (!(state instanceof Owner owner) || !active()) return null;
		Ring ring = owner.afterburner$lazyRings().rings.get(placement);
		return ring == null || ring.places.isDone() ? null : ring;
	}

	public static Boolean isPlace(ChunkGeneratorStructureState state, ConcentricRingsStructurePlacement placement, int x, int z) {
		Ring ring = ring(state, placement);
		if (ring == null) return null;
		boolean hit = false;
		try {
			for (int i = 0; i < ring.size(); i++) {
				if (Math.abs(x - ring.xs[i]) <= REACH && Math.abs(z - ring.zs[i]) <= REACH) {
					ChunkPos place = ring.place(i);
					hit |= place.x() == x && place.z() == z;
				}
			}
		} catch (RuntimeException e) {
			return null;
		}
		return broken ? null : hit;
	}

	private static boolean alone() {
		try {
			for (String name : new String[] {ChunkGeneratorStructureState.class.getName(), ConcentricRingsStructurePlacement.class.getName()}) {
				for (IMixinInfo mixin : Mixins.getMixinsForClass(name)) {
					if (mixin.getConfig().getName().startsWith("afterburner")) continue;
					LOGGER.info("[Afterburner] Stronghold search on demand is off: {} changes the stronghold ring code", mixin.getClassName());
					return false;
				}
			}
		} catch (Throwable ignored) {
		}
		return true;
	}

	public static final class Ring {
		private final int[] xs, zs;
		private final AtomicReferenceArray<Runnable> waiting;
		private final CompletableFuture<ChunkPos>[] found;
		private int queued, wrapped;
		private volatile Executor workers;
		private volatile CompletableFuture<List<ChunkPos>> places;

		@SuppressWarnings("unchecked")
		Ring(long seed, ConcentricRingsStructurePlacement placement) {
			int distance = placement.distance();
			int count = placement.count();
			int spread = placement.spread();
			xs = new int[count];
			zs = new int[count];
			waiting = new AtomicReferenceArray<>(count);
			found = new CompletableFuture[count];
			for (int i = 0; i < count; i++) found[i] = new CompletableFuture<>();
			RandomSource random = RandomSource.create();
			random.setSeed(seed);
			double angle = random.nextDouble() * Math.PI * 2.0;
			int positionInCircle = 0;
			int circle = 0;
			for (int i = 0; i < count; i++) {
				double dist = 4 * distance + distance * circle * 6 + (random.nextDouble() - 0.5) * (distance * 2.5);
				xs[i] = (int) Math.round(Math.cos(angle) * dist);
				zs[i] = (int) Math.round(Math.sin(angle) * dist);
				random.fork();
				angle += (Math.PI * 2) / spread;
				if (++positionInCircle == spread) {
					circle++;
					positionInCircle = 0;
					spread += 2 * spread / (circle + 1);
					spread = Math.min(spread, count - i);
					angle += random.nextDouble() * Math.PI * 2.0;
				}
			}
		}

		public int size() {
			return xs.length;
		}

		private Supplier<ChunkPos> wrap(Supplier<ChunkPos> search) {
			int i = wrapped++;
			if (i >= xs.length) return search;
			return () -> {
				ChunkPos place;
				try {
					place = search.get();
				} catch (RuntimeException | Error e) {
					found[i].completeExceptionally(e);
					throw e;
				}
				check(i, place);
				found[i].complete(place);
				return place;
			};
		}

		private void queue(Runnable search) {
			int i = queued++;
			if (i < xs.length) {
				waiting.set(i, search);
			} else {
				workers.execute(search);
			}
		}

		public ChunkPos place(int i) {
			Runnable search = waiting.getAndSet(i, null);
			if (search != null) {
				search.run();
				if (LOG) LOGGER.info("[Afterburner] Stronghold search {} of {} run on demand on {}", i, xs.length, Thread.currentThread().getName());
			}
			return found[i].join();
		}

		public double nearest(int i, BlockPos pos) {
			double dx = gap(pos.getX(), SectionPos.sectionToBlockCoord(xs[i] - REACH, 8), SectionPos.sectionToBlockCoord(xs[i] + REACH, 8));
			double dz = gap(pos.getZ(), SectionPos.sectionToBlockCoord(zs[i] - REACH, 8), SectionPos.sectionToBlockCoord(zs[i] + REACH, 8));
			double dy = 32 - pos.getY();
			return dx * dx + dy * dy + dz * dz;
		}

		private static double gap(int v, int lo, int hi) {
			return v < lo ? lo - v : v > hi ? v - hi : 0;
		}

		private void flush() {
			for (int i = 0; i < xs.length; i++) {
				Runnable search = waiting.getAndSet(i, null);
				if (search != null) workers.execute(search);
			}
		}

		private void check(int i, ChunkPos place) {
			int d = Math.max(Math.abs(place.x() - xs[i]), Math.abs(place.z() - zs[i]));
			if (d > REACH) {
				broken = true;
				if (TOLD.compareAndSet(false, true)) {
					LOGGER.warn("[Afterburner] A stronghold place isn't where its search started ({} is {} chunks from {}, {}): "
							+ "stronghold search on demand is off from now on, and chunks made before now may lack a stronghold", place, d, xs[i], zs[i]);
				}
			}
		}
	}
}
