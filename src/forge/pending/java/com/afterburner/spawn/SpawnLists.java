package com.afterburner.spawn;

import com.afterburner.Afterburner;
import com.afterburner.mixin.spawn.AttributeSamplerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeLayer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class SpawnLists {
	public static final boolean CHECK = SpawnLookups.CHECK;
	private static final AtomicLong CHECKED = new AtomicLong(), DIFFERENT = new AtomicLong(), SHORTCUT = new AtomicLong(), FALLBACK = new AtomicLong();
	private static final Map<EnvironmentAttributeSystem, @Nullable SpawnLists> BY_WORLD = new WeakHashMap<>();
	private static final ClassValue<Boolean> STANDARD_GENERATOR = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			try {
				Method m = type.getMethod("getMobsAt", net.minecraft.world.level.Level.class, StructureManager.class, MobCategory.class, BlockPos.class);
				return m.getDeclaringClass() == ChunkGenerator.class;
			} catch (ReflectiveOperationException e) {
				return false;
			}
		}
	};

	private final MobSpawnSettings base;
	private final EnvironmentAttribute<MobSpawnSettings> attribute = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
	private final Map<Biome, WeightedList<MobSpawnSettings.SpawnerData>[]> lists = new IdentityHashMap<>();

	static {
		if (CHECK) {
			Runtime.getRuntime().addShutdownHook(new Thread(() -> {
				try {
					java.nio.file.Files.writeString(java.nio.file.Path.of("afterburner-spawncheck.txt"), summary() + "\n");
				} catch (java.io.IOException ignored) {
				}
			}));
		}
	}

	private SpawnLists(MobSpawnSettings base) {
		this.base = base;
	}

	private static synchronized @Nullable SpawnLists of(ServerLevel level) {
		EnvironmentAttributeSystem system = level.environmentAttributes();
		if (BY_WORLD.containsKey(system)) return BY_WORLD.get(system);
		SpawnLists found = work(level, (SpawnCosts.Known) system);
		BY_WORLD.put(system, found);
		return found;
	}

	private static @Nullable SpawnLists work(ServerLevel level, SpawnCosts.Known system) {
		EnvironmentAttribute<MobSpawnSettings> attribute = EnvironmentAttributes.NATURAL_MOB_SPAWNS;
		Object sampler = system.afterburner$samplers().get(attribute);
		if (sampler == null) return null;
		AttributeSamplerAccessor values = (AttributeSamplerAccessor) sampler;
		List<?> layers = values.afterburner$layers();
		boolean fromBiomes = level.registryAccess().lookupOrThrow(Registries.BIOME).listElements()
				.anyMatch(biome -> biome.value().getAttributes().contains(attribute));
		if (layers.size() != (fromBiomes ? 1 : 0) || fromBiomes && !(layers.getFirst() instanceof EnvironmentAttributeLayer.Positional<?>)) return null;
		if (!attribute.isFullResolutionBiomes()) return null;
		return new SpawnLists((MobSpawnSettings) values.afterburner$baseValue());
	}

	public static @Nullable WeightedList<MobSpawnSettings.SpawnerData> mobsAt(ServerLevel level, StructureManager structures, ChunkGenerator generator,
			MobCategory category, BlockPos pos) {
		SpawnLists lists = of(level);
		if (lists == null || !STANDARD_GENERATOR.get(generator.getClass())) return fallback();
		if (NaturalSpawner.isInNetherFortressBounds(pos, level, category, structures)) return fallback();
		if (!structures.getAllStructuresAt(pos).isEmpty()) return fallback();
		Biome biome = level.getBiomeManager().getBiome(pos).value();
		SHORTCUT.incrementAndGet();
		return lists.listOf(biome, category);
	}

	private static @Nullable WeightedList<MobSpawnSettings.SpawnerData> fallback() {
		if (CHECK) FALLBACK.incrementAndGet();
		return null;
	}

	@SuppressWarnings("unchecked")
	private WeightedList<MobSpawnSettings.SpawnerData> listOf(Biome biome, MobCategory category) {
		WeightedList<MobSpawnSettings.SpawnerData>[] perCategory = lists.get(biome);
		if (perCategory == null) lists.put(biome, perCategory = new WeightedList[MobCategory.values().length]);
		WeightedList<MobSpawnSettings.SpawnerData> list = perCategory[category.ordinal()];
		if (list == null) {
			list = attribute.sanitizeValue(biome.getAttributes().applyModifier(attribute, base)).getMobsToSpawn(category);
			perCategory[category.ordinal()] = list;
		}
		return list;
	}

	public static void check(WeightedList<MobSpawnSettings.SpawnerData> shortcut, WeightedList<MobSpawnSettings.SpawnerData> vanilla, BlockPos pos, MobCategory category) {
		CHECKED.incrementAndGet();
		if (!shortcut.equals(vanilla) && DIFFERENT.incrementAndGet() <= 20) {
			Afterburner.LOGGER.error("Spawn list check failed at {} for {}: shortcut {} vanilla {}", pos, category, shortcut.unwrap(), vanilla.unwrap());
		}
	}

	public static final boolean PROBE = Boolean.getBoolean("afterburner.probeSpawns");
	private static boolean probed;

	public static void probe(net.minecraft.server.MinecraftServer server) {
		if (probed || server.getTickCount() % 20 != 0) return;
		ServerLevel level = server.overworld();
		if (!level.hasChunk(3, 3) || !level.hasChunk(0, 0)) return;
		probed = true;
		try {
			Method m = NaturalSpawner.class.getDeclaredMethod("mobsAt", ServerLevel.class, StructureManager.class, ChunkGenerator.class, MobCategory.class, BlockPos.class);
			m.setAccessible(true);
			StructureManager sm = level.structureManager();
			ChunkGenerator gen = level.getChunkSource().getGenerator();
			MobCategory[] cats = MobCategory.values();
			for (int round = 0; round < 6; round++) {
				java.util.Random r = new java.util.Random(42);
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
				int calls = 200_000;
				long sum = 0;
				long t0 = System.nanoTime();
				for (int i = 0; i < calls; i++) {
					pos.set(r.nextInt(64), -40 + r.nextInt(200), r.nextInt(64));
					Object list = m.invoke(null, level, sm, gen, cats[i % cats.length], pos);
					sum += list.hashCode();
				}
				long ns = System.nanoTime() - t0;
				Afterburner.LOGGER.info("spawn probe round {}: {} ns per ask ({} asks, checksum {})", round, ns / calls, calls, sum);
			}
		} catch (ReflectiveOperationException e) {
			Afterburner.LOGGER.error("spawn probe failed", e);
		}
	}

	public static String summary() {
		return "spawn list check: " + String.format("%,d", CHECKED.get()) + " compared (" + String.format("%,d", SHORTCUT.get()) + " shortcuts, "
				+ String.format("%,d", FALLBACK.get()) + " left to vanilla), " + DIFFERENT.get() + " different";
	}
}
