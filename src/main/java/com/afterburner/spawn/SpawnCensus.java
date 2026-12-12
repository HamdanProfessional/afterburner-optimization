package com.afterburner.spawn;

import com.afterburner.Afterburner;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class SpawnCensus {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkSpawnCensus");
	private static final MobCategory[] CATEGORIES = MobCategory.values();
	private static final int N = CATEGORIES.length;
	public static final AtomicLong MINE_NANOS = new AtomicLong(), VANILLA_NANOS = new AtomicLong();
	private static final AtomicLong MAX_CHARGES = new AtomicLong(), MAX_PLAYERS = new AtomicLong(), MAX_MOBS = new AtomicLong(), CHARGED_TICKS = new AtomicLong();
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong(), FAST = new AtomicLong(), SLOW = new AtomicLong();
	private static boolean bypass;

	public interface Bulk {
		net.minecraft.server.level.ChunkMap afterburner$chunkMap();

		void afterburner$addMobs(ChunkPos pos, MobCategory category, int n);
	}

	public interface Counts {
		void afterburner$add(MobCategory category, int n);
	}

	public interface Holder {
		Int2ObjectLinkedOpenHashMap<Entity> afterburner$census();
	}

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.println("[afterburner] " + summary()), "afterburner-census-summary"));
	}

	private SpawnCensus() {
	}

	public static final class Recording extends LocalMobCapCalculator {
		final Map<Long, int[]> perChunk = new java.util.HashMap<>();

		public Recording(net.minecraft.server.level.ChunkMap chunkMap) {
			super(chunkMap);
		}

		@Override
		public void addMob(ChunkPos pos, MobCategory category) {
			perChunk.computeIfAbsent(pos.toLong(), k -> new int[N])[category.ordinal()]++;
			super.addMob(pos, category);
		}
	}

	public static boolean bypass() {
		return bypass;
	}

	public static NaturalSpawner.SpawnState fast(int spawnableChunks, ServerLevel level, NaturalSpawner.ChunkGetter getter, LocalMobCapCalculator calc,
			Make make, @Nullable Map<Long, int[]> record) {
		if (!SpawnCosts.noneAnywhere(level)) return null;
		Long2ObjectOpenHashMap<int[]> byChunk = new Long2ObjectOpenHashMap<>();
		long lastKey = 0;
		int[] last = null;
		for (Entity entity : ((Holder) level).afterburner$census().values()) {
			boolean mob = entity instanceof Mob;
			if (mob && (((Mob) entity).isPersistenceRequired() || ((Mob) entity).requiresCustomPersistence())) continue;
			long key = ChunkPos.asLong(entity.blockPosition());
			int[] counts;
			if (last != null && key == lastKey) {
				counts = last;
			} else {
				counts = byChunk.get(key);
				if (counts == null) byChunk.put(key, counts = new int[2 * N]);
				lastKey = key;
				last = counts;
			}
			int category = entity.getType().getCategory().ordinal();
			counts[category]++;
			if (mob) counts[N + category]++;
		}
		Object2IntOpenHashMap<MobCategory> mobCounts = new Object2IntOpenHashMap<>();
		for (Long2ObjectMap.Entry<int[]> group : byChunk.long2ObjectEntrySet()) {
			int[] counts = group.getValue();
			getter.query(group.getLongKey(), chunk -> {
				ChunkPos pos = chunk.getPos();
				for (int c = 0; c < N; c++) {
					if (counts[c] != 0) mobCounts.addTo(CATEGORIES[c], counts[c]);
					if (record != null && counts[N + c] != 0) record.computeIfAbsent(group.getLongKey(), k -> new int[N])[c] += counts[N + c];
					if (counts[N + c] != 0) ((Bulk) calc).afterburner$addMobs(pos, CATEGORIES[c], counts[N + c]);
				}
			});
		}
		FAST.incrementAndGet();
		return make.make(spawnableChunks, mobCounts, new PotentialCalculator(), calc);
	}

	public interface Make {
		NaturalSpawner.SpawnState make(int spawnableChunks, Object2IntOpenHashMap<MobCategory> counts, PotentialCalculator potential, LocalMobCapCalculator calc);
	}

	public static void slow() {
		SLOW.incrementAndGet();
	}

	public static long ticks() {
		return FAST.get() + SLOW.get();
	}

	public static NaturalSpawner.SpawnState timedVanilla(com.llamalad7.mixinextras.injector.wrapoperation.Operation<NaturalSpawner.SpawnState> original, int chunks,
			Iterable<Entity> all, NaturalSpawner.ChunkGetter getter, LocalMobCapCalculator other) {
		long t = System.nanoTime();
		NaturalSpawner.SpawnState state = vanilla(() -> original.call(chunks, all, getter, other));
		VANILLA_NANOS.addAndGet(System.nanoTime() - t);
		return state;
	}

	public static NaturalSpawner.SpawnState vanilla(java.util.function.Supplier<NaturalSpawner.SpawnState> run) {
		bypass = true;
		try {
			return run.get();
		} finally {
			bypass = false;
		}
	}

	public static void compare(NaturalSpawner.SpawnState mine, LocalMobCapCalculator myCalc, @Nullable Map<Long, int[]> myChunks,
			NaturalSpawner.SpawnState vanilla, Recording vanillaCalc) {
		CHECKED.incrementAndGet();
		try {
			List<Object> a = describe(mine, myCalc), b = describe(vanilla, vanillaCalc);
			int charges = ((List<?>) a.get(1)).size(), players = ((Map<?, ?>) a.get(2)).size(), mobs = 0;
			for (Object n : ((Map<?, ?>) a.get(0)).values()) mobs += (Integer) n;
			MAX_CHARGES.accumulateAndGet(charges, Math::max);
			MAX_PLAYERS.accumulateAndGet(players, Math::max);
			MAX_MOBS.accumulateAndGet(mobs, Math::max);
			if (charges > 0) CHARGED_TICKS.incrementAndGet();
			boolean same = a.equals(b) && (myChunks == null || sameChunks(myChunks, vanillaCalc.perChunk));
			if (!same && DIFFERENT.incrementAndGet() <= 10) {
				Afterburner.LOGGER.error("Spawn census check failed: census {} {} vanilla {} {}", a, myChunks == null ? "" : chunks(myChunks), b, chunks(vanillaCalc.perChunk));
			}
		} catch (ReflectiveOperationException e) {
			if (DIFFERENT.incrementAndGet() <= 10) Afterburner.LOGGER.error("Spawn census check could not read the state", e);
		}
	}

	private static boolean sameChunks(Map<Long, int[]> a, Map<Long, int[]> b) {
		if (a.size() != b.size()) return false;
		for (Map.Entry<Long, int[]> e : a.entrySet()) {
			if (!java.util.Arrays.equals(e.getValue(), b.get(e.getKey()))) return false;
		}
		return true;
	}

	private static String chunks(Map<Long, int[]> perChunk) {
		StringBuilder out = new StringBuilder("per chunk");
		perChunk.forEach((key, counts) -> out.append(' ').append(new ChunkPos(key)).append(java.util.Arrays.toString(counts)));
		return out.toString();
	}

	private static List<Object> describe(NaturalSpawner.SpawnState state, LocalMobCapCalculator calc) throws ReflectiveOperationException {
		Map<MobCategory, Integer> counts = new HashMap<>();
		state.getMobCategoryCounts().forEach(counts::put);
		counts.values().removeIf(v -> v == 0);
		List<String> charges = new ArrayList<>();
		Object potential = field(state, "spawnPotential");
		for (Object charge : (List<?>) field(potential, "charges")) charges.add(field(charge, "pos") + "/" + field(charge, "charge"));
		Map<String, Map<MobCategory, Integer>> perPlayer = new HashMap<>();
		for (Map.Entry<?, ?> e : ((Map<?, ?>) field(calc, "playerMobCounts")).entrySet()) {
			Map<MobCategory, Integer> own = new HashMap<>();
			((Map<?, ?>) field(e.getValue(), "counts")).forEach((k, v) -> own.put((MobCategory) k, (Integer) v));
			perPlayer.put(e.getKey().toString(), own);
		}
		return List.of(counts, charges, perPlayer);
	}

	private static Object field(Object owner, String name) throws ReflectiveOperationException {
		Class<?> type = owner.getClass();
		while (type != Object.class) {
			try {
				Field f = type.getDeclaredField(name);
				f.setAccessible(true);
				return f.get(owner);
			} catch (NoSuchFieldException e) {
				type = type.getSuperclass();
			}
		}
		Field f = owner.getClass().getDeclaredField(name);
		f.setAccessible(true);
		return f.get(owner);
	}

	public static String summary() {
		return "spawn census check: " + String.format("%,d", CHECKED.get()) + " compared, " + DIFFERENT.get() + " different, census walk " + MINE_NANOS.get() / 1_000_000 + " ms, vanilla walk " + VANILLA_NANOS.get() / 1_000_000 + " ms; most charges " + MAX_CHARGES.get() + " (in " + CHARGED_TICKS.get() + " ticks), most players with counts " + MAX_PLAYERS.get() + ", most mobs counted " + MAX_MOBS.get() + " (" + FAST.get() + " ticks grouped, " + SLOW.get() + " walked)";
	}

	public static void report() {
		long n = CHECKED.get();
		if (n % 1000 == 0) Afterburner.LOGGER.info("{}", summary());
	}
}
