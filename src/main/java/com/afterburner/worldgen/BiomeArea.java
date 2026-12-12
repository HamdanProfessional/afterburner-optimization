package com.afterburner.worldgen;

import com.afterburner.Afterburner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

public final class BiomeArea {
	public static final boolean CHECK = Boolean.getBoolean("afterburner.checkBiomeFilter");
	private static final AtomicLong CHECKED = new AtomicLong();
	private static final AtomicLong DIFFERENT = new AtomicLong();

	static {
		if (CHECK) Runtime.getRuntime().addShutdownHook(new Thread(() -> CheckReports.write(summary()), "afterburner-biome-filter-check"));
	}

	public interface Region {
		@Nullable BiomeArea afterburner$biomeArea();

		void afterburner$setBiomeArea(@Nullable BiomeArea area);
	}

	private record Answer(PlacedFeature feature, boolean all) {
	}

	private final ChunkGenerator generator;
	private final Holder<Biome>[] biomes;
	private final int firstCellX, lastCellX, firstCellZ, lastCellZ;
	private @Nullable Answer last;

	private BiomeArea(ChunkGenerator generator, Holder<Biome>[] biomes, ChunkPos center) {
		this.generator = generator;
		this.biomes = biomes;
		this.firstCellX = (center.x() - 1) << 2;
		this.lastCellX = ((center.x() + 1) << 2) + 3;
		this.firstCellZ = (center.z() - 1) << 2;
		this.lastCellZ = ((center.z() + 1) << 2) + 3;
	}

	@SuppressWarnings("unchecked")
	public static @Nullable BiomeArea of(ChunkGenerator generator, ChunkPos center, Set<Holder<Biome>> biomes) {
		return biomes.isEmpty() ? null : new BiomeArea(generator, biomes.toArray(new Holder[0]), center);
	}

	public static boolean passes(PlacementContext context, BlockPos origin) {
		if (!(context.getLevel() instanceof Region region)) return false;
		BiomeArea area = region.afterburner$biomeArea();
		if (area == null || area.generator != context.generator()) return false;
		int cellX = (origin.getX() - 2) >> 2;
		int cellZ = (origin.getZ() - 2) >> 2;
		if (cellX < area.firstCellX || cellX >= area.lastCellX || cellZ < area.firstCellZ || cellZ >= area.lastCellZ) return false;
		PlacedFeature feature = context.topFeature().orElse(null);
		return feature != null && area.allHave(feature);
	}

	private boolean allHave(PlacedFeature feature) {
		Answer last = this.last;
		if (last != null && last.feature() == feature) return last.all();
		boolean all = true;
		try {
			for (Holder<Biome> biome : this.biomes) {
				if (!this.generator.getBiomeGenerationSettings(biome).hasFeature(feature)) {
					all = false;
					break;
				}
			}
		} catch (RuntimeException e) {
			all = false;
		}
		this.last = new Answer(feature, all);
		return all;
	}

	public static void check(PlacementContext context, BlockPos origin) {
		if (!passes(context, origin)) return;
		PlacedFeature feature = context.topFeature().orElseThrow();
		boolean vanilla = context.generator().getBiomeGenerationSettings(context.getLevel().getBiome(origin)).hasFeature(feature);
		long n = CHECKED.incrementAndGet();
		if (!vanilla && DIFFERENT.incrementAndGet() <= 5) {
			Afterburner.LOGGER.warn("Biome filter check: a skipped check at {} would have failed ({})", origin, feature);
		}
		if ((n & 0xFFFFF) == 0) Afterburner.LOGGER.info("[Afterburner] {}", summary());
	}

	private static String summary() {
		return "Biome filter check: " + CHECKED.get() + " skipped checks compared, " + DIFFERENT.get() + " different (must be 0)";
	}
}
