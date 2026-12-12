package com.afterburner.labs.worldgen;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DfRewriteRule;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.op.InterpolatedFunction;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class FarLand {
	public static final int VERSION = 6;
	public static final int AIR = 0, HIDDEN = 1;
	private static final int RULE_DEPTH = 48;
	private static final int BELOW = 24, ABOVE = 40, MORE = 48;
	private static final int START = 56;
	private static final int NEXT = 16;
	private static final int FIRST = 0, UP = 1, DOWN = 2;
	private static final int GAP_ABOVE = 40;
	private static final int GAP_SKY = 12;
	private static final int MAX_SEG = 8;
	public static final int TREE_LEVELS = 2;
	public static final int ICE_LEVELS = 4;
	private static final int TREE_REACH = 16;
	private static final int TREES_KEPT = 192;
	private static final boolean TREE_ARRAYS = !"false".equals(System.getProperty("afterburner.farLand.treeArrays"));

	public static final boolean TREE_TIMES = Boolean.getBoolean("afterburner.farLand.treeTimes");
	public static final boolean DIGEST = Boolean.getBoolean("afterburner.farLand.digest");
	public static final int T_GROW = 0, T_GATHER = 1, T_SNOW = 2, T_HALVE = 3, T_VOXELS = 7, T_OVERLAY = 8, T_CENSUS = 9, T_COUNT = 10;
	public static final int C_HIT = 0, C_MISS = 1, C_BLOCKS = 2, C_SHEETS = 3, C_LOOKUPS = 4, C_CHECKED = 5, C_DIFFER = 6, C_COUNT = 7;
	private static final boolean CENSUS_VOLUMES = !"false".equals(System.getProperty("afterburner.farLand.censusVolumes"));
	public static final boolean CHECK_CENSUS = Boolean.getBoolean("afterburner.farLand.checkCensus");
	private static final int CENSUS_TILE = 8, CENSUS_MAX_HEIGHT = 24;

	private static final int UNDER_DEPTH = 3;

	private final NoiseGeneratorSettings settings;
	private final RandomState random;
	private final WorldGenerationContext genContext;
	private final BiomeSource biomeSource;
	private final DensityFunction prelimFunction;
	private final boolean noSurface;
	private final DensitySampler fullDensity, coarseDensity, coarsePrelim;
	public final int minY, topY;
	private final int seaLevel;
	private final boolean skyLight;
	private final BlockState defaultBlock;
	private final @Nullable FarTrees trees;
	private final ServerLevel level;
	private final NoiseBasedChunkGenerator generator;

	private FarLand(ServerLevel level, NoiseBasedChunkGenerator generator) {
		this.level = level;
		this.generator = generator;
		settings = generator.generatorSettings().value();
		random = level.getChunkSource().randomState();
		genContext = new WorldGenerationContext(generator, level);
		biomeSource = generator.getBiomeSource();
		prelimFunction = settings.noiseRouter().chunkSurfaceLevel();
		noSurface = prelimFunction.domainAxes() == DensityFunction.NO_AXES;
		fullDensity = random.getSampler(settings.noiseRouter().finalDensity());
		coarseDensity = random.getSampler(STRIP.rewrite(settings.noiseRouter().finalDensity()));
		coarsePrelim = random.getSampler(STRIP.rewrite(prelimFunction));
		minY = Math.max(level.getMinY(), settings.noiseSettings().minY());
		topY = Math.min(level.getMinY() + level.getHeight(), settings.noiseSettings().minY() + settings.noiseSettings().height());
		seaLevel = settings.seaLevel();
		skyLight = level.dimensionType().hasSkyLight();
		defaultBlock = settings.defaultBlock();
		FarTrees t = FarTrees.of(level, generator, this, settings.defaultFluid(), seaLevel);
		trees = t != null && t.any() ? t : null;
	}

	public static @Nullable FarLand of(ServerLevel level) {
		if (!possible(level)) return null;
		return new FarLand(level, (NoiseBasedChunkGenerator) level.getChunkSource().getGenerator());
	}

	public static boolean possible(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator && !level.dimensionType().hasCeiling()
				&& level.dimensionType().hasSkyLight();
	}

	private static final DfRewriteRule STRIP = new DfRewriteRule() {
		@Override
		public DensityFunction rewrite(DensityFunction function) {
			function = DfRewriteRule.INLINE_REFERENCE.rewrite(function);
			if (function instanceof InterpolatedFunction interpolated) return rewrite(interpolated.input());
			return function.rewriteChildren(this);
		}
	};

	public Sampler sampler() {
		return new Sampler();
	}

	private static final class SheetBeard extends Beardifier {
		Beardifier current = Beardifier.EMPTY;

		SheetBeard() {
			super(List.of(), List.of(), null);
		}

		@Override
		public void sampleVolume(SamplerContext context, DensityBuffer out, DensityVolume volume) {
			current.sampleVolume(context, out, volume);
		}

		@Override
		public float sampleValue(SamplerContext context, int x, int y, int z) {
			return current.sampleValue(context, x, y, z);
		}
	}

	public @Nullable FarStructures structures() {
		return trees == null ? null : trees.structures();
	}

	public static final class Sheet {
		public final List<@Nullable BlockState> palette = new ArrayList<>(List.of(Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState()));
		public final long[][] columns = new long[256][];
		@SuppressWarnings("unchecked")
		public final Holder<Biome>[] biomes = new Holder[256];
		public final int[] ground = new int[256];
		public final float[] prelim = new float[256];
		private final Reference2IntOpenHashMap<BlockState> ids = new Reference2IntOpenHashMap<>();

		private Sheet() {
			ids.defaultReturnValue(-1);
		}

		int id(BlockState state) {
			int id = ids.getInt(state);
			if (id < 0) {
				id = palette.size();
				palette.add(state);
				ids.put(state, id);
			}
			return id;
		}
	}

	private record Kept(FarTrees.Grown grown, boolean exact) {
	}

	public final class Sampler implements FarTrees.Ground {
		private final SamplerContext context;
		private final SheetBeard beard = new SheetBeard();
		private int shapeLo, shapeHi;
		private final DensityBufferPool pool = new DensityBufferPool(20);
		private final DensitySampler.Bound full, coarse, prelim;
		private final BiomeResolver biomes;
		private final Climate.Sampler climate;
		private final MaterialRuleContext rules;
		private final RuleEvaluator rule;
		private final Long2ObjectOpenHashMap<Holder<Biome>> biomeMemo = new Long2ObjectOpenHashMap<>();
		private final Long2ObjectOpenHashMap<Holder<Biome>> blockBiomeMemo = new Long2ObjectOpenHashMap<>();
		private final BiomeManager zoom = new BiomeManager(this::noiseBiome, BiomeManager.obfuscateSeed(level.getSeed()));
		private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		private float[] prelimGrid = new float[0];
		private int grid, gridX, gridZ;
		private final int[] tops = new int[256], voxels = new int[256];
		private final int[] segTops = new int[256 * MAX_SEG], segBottoms = new int[256 * MAX_SEG], segCount = new int[256], floors = new int[256];
		private long[] runs = new long[16];
		private int runCount;
		private final BlockState[] materials = new BlockState[4096];
		public long groundNanos, surfaceNanos, samples;
		public long gapSamples, gapColumns;
		public boolean searchColumns = true;
		private final float[] prelims = new float[256];
		private final int[] need = new int[256];
		private final BlockState[] topStates = new BlockState[256], underStates = new BlockState[256];
		private final FarTrees.@Nullable Grower grower = trees == null ? null : trees.grower();
		private final Long2ObjectLinkedOpenHashMap<Kept> kept = new Long2ObjectLinkedOpenHashMap<>();
		private int treeX0, treeZ0, treeS = 1;
		private @Nullable Sheet treeSheet;
		private boolean building;
		private final Long2IntOpenHashMap pastSheet = new Long2IntOpenHashMap();
		private final LongArrayList treeKeys = new LongArrayList();
		private final Long2ObjectOpenHashMap<BlockState> treeVoxels = new Long2ObjectOpenHashMap<>();
		public boolean growTrees = true;
		public long treeNanos, treeChunks, treeVoxelCount;
		public final long[] stage = new long[T_COUNT], counts = new long[C_COUNT];
		public final java.util.zip.CRC32[] digest = {new java.util.zip.CRC32(), new java.util.zip.CRC32(), new java.util.zip.CRC32(),
				new java.util.zip.CRC32(), new java.util.zip.CRC32()};
		public final long[] digested = new long[5];

		public long censusNanos() {
			return grower == null ? 0 : grower.censusNanos;
		}

		public long builtChunks() {
			return grower == null ? 0 : grower.built;
		}

		private Sampler() {
			context = SamplerContext.builder().setUserFields(ContextMap.builder().set(Beardifier.CONTEXT_KEY, beard).build()).useBufferArena(pool)
					.enableCaches().build();
			full = fullDensity.bind(context);
			coarse = coarseDensity.bind(context);
			prelim = coarsePrelim.bind(context);
			DensitySamplerSet base = random.samplersWithContext(context);
			climate = random.createClimateSampler(context);
			biomes = biomeSource.createResolver(climate);
			DensitySampler.Bound known = new DensitySampler() {
				@Override
				public void sampleVolume(SamplerContext c, DensityBuffer out, DensityVolume volume) {
					DensitySampler.sampleVolumeNaive(c, out, volume, this);
				}

				@Override
				public float sampleValue(SamplerContext c, int x, int y, int z) {
					return prelimAt(x, z);
				}
			}.bind(context);
			DensitySamplerSet set = function -> function == prelimFunction ? known : base.get(function);
			rules = new MaterialRuleContext(random.surfaceSystem(), random, new DensityVolume(1, 1, 1, 0, 0, 0), set,
					p -> biome(p.getX(), p.getY(), p.getZ()), genContext, null);
			rule = settings.materialRule().value().compile(rules);
		}

		public Sheet sheet(int level, int x0, int z0) {
			Sheet sheet = new Sheet();
			long t0 = System.nanoTime();
			int s = 1 << level;
			FarStructures structures = structures();
			FarStructures.Shaping shaping = structures != null && FarStructures.BEARD && level <= TREE_LEVELS
					? structures.shaping(x0 - 16, z0 - 16, x0 + (16 << level) + 15, z0 + (16 << level) + 15) : FarStructures.Shaping.NONE;
			beard.current = shaping.beardifier();
			shapeLo = shaping.lo();
			shapeHi = shaping.hi();
			biomeMemo.clear();
			blockBiomeMemo.clear();
			readPrelim(x0, z0, 16 << level);
			for (int c = 0; c < 256; c++) prelims[c] = prelimAt(x0 + (c & 15) * s, z0 + (c >> 4) * s);
			boolean exactly = level <= 1 || shapeLo <= shapeHi;
			if (searchColumns) {
				if (exactly) groundBand(x0, z0, s);
				else groundSearch(x0, z0, s);
			} else {
				float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
				for (float p : prelimGrid) {
					lowest = Math.min(lowest, p);
					highest = Math.max(highest, p);
				}
				if (shapeLo <= shapeHi) {
					lowest = Math.min(lowest, shapeLo);
					highest = Math.max(highest, shapeHi);
				}
				int lo = Mth.clamp(Mth.floor(lowest) - BELOW & ~7, minY, topY - 8), hi = Mth.clamp(Mth.ceil(highest) + ABOVE + 7 & ~7, lo + 8, topY);
				for (int round = 0; ; round++) {
					int found = exactly ? groundExact(x0, z0, s, lo, hi) : groundCoarse(x0, z0, s, lo, hi);
					boolean up = (found & 1) != 0 && hi < topY, down = (found & 2) != 0 && lo > minY;
					if (!up && !down || round == 4) break;
					if (up) hi = Math.min(topY, hi + MORE);
					if (down) lo = Math.max(minY, lo - MORE);
				}
			}
			for (int c = 0; c < 256; c++) gapScan(c, x0 + (c & 15) * s, z0 + (c >> 4) * s);
			long t1 = System.nanoTime();
			groundNanos += t1 - t0;
			for (int c = 0; c < 256; c++) {
				sheet.prelim[c] = prelims[c];
				sheet.ground[c] = tops[c];
				voxels[c] = Math.ceilDiv(tops[c] - minY, s);
				int last = c * MAX_SEG + segCount[c] - 1;
				floors[c] = segBottoms[last] <= minY ? Math.ceilDiv(segTops[last] - minY, s) : 0;
			}
			int height = (topY - minY + s - 1) >> level;
			int air = (skyLight ? 15 : 0) << 4, gapAir = (skyLight ? GAP_SKY : 0) << 4;
			int waterTop = Math.ceilDiv(seaLevel - minY, s);
			BlockState water = settings.defaultFluid();
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					int c = z * 16 + x;
					int bx = x0 + x * s, bz = z0 + z * s;
					int top = tops[c], n = voxels[c];
					boolean submerged = waterTop > n && !water.isAir();
					boolean floating = segCount[c] > 1 || segBottoms[c * MAX_SEG] > minY;
					runCount = 0;
					topStates[c] = null;
					if (n > 0 && floating) {
						Holder<Biome> biome = biome(bx, top - 1, bz);
						sheet.biomes[c] = biome;
						rules.updateXZ(bx, bz, gradient(x, z, 1, s), gradient(x, z, 16, s));
						int k = c * MAX_SEG, end = 0, under = Integer.MIN_VALUE;
						for (int i = segCount[c] - 1; i >= 0; i--) {
							int t = segTops[k + i], b = segBottoms[k + i];
							int vt = Math.ceilDiv(t - minY, s), vb = b <= minY ? 0 : Math.floorDiv(b - minY, s);
							if (vt <= end) continue;
							if (vb > end) {
								int wet = under != Integer.MIN_VALUE && under < seaLevel && !water.isAir() ? Math.min(waterTop, vb) : end;
								if (wet > end) add(sheet.id(water) << 8, wet);
								if (vb > Math.max(end, wet)) add(gapAir, vb);
								end = vb;
							}
							if (b <= minY && t < seaLevel && !water.isAir()) {
								add(HIDDEN << 8, vt);
							} else {
								int low = b <= minY ? low(c, x, z, vt) : end;
								materials(bx, bz, s, t, vt, low, Math.max(b, minY), t < seaLevel ? seaLevel : Integer.MIN_VALUE);
								if (i == 0) topStates(c, vt, low);
								boolean snowy = i == 0 && snowy(biome, bx, bz, t, vt, low);
								int snowEnd = snowy ? Math.min(height, Math.ceilDiv(t + 1 - minY, s)) : vt;
								addGround(sheet, vt, low, snowy ? snowEnd - 1 : -1);
								if (snowEnd > vt) addMerging(sheet.id(Blocks.SNOW.defaultBlockState()) << 8, snowEnd);
								vt = snowEnd;
							}
							end = vt;
							under = t;
						}
						if (under < seaLevel && waterTop > end && !water.isAir()) {
							add(sheet.id(water) << 8, waterTop);
							end = waterTop;
						}
						if (end < height) add(air, height);
					} else if (submerged) {
						Holder<Biome> biome = biome(bx, seaLevel - 1, bz);
						sheet.biomes[c] = biome;
						if (n > 0) add(HIDDEN << 8, n);
						boolean ice = water.is(Blocks.WATER) && biome.value().coldEnoughToSnow(pos.set(bx, seaLevel - 1, bz), seaLevel);
						if (ice) {
							if (waterTop - 1 > n) add(sheet.id(water) << 8, waterTop - 1);
							add(sheet.id(Blocks.ICE.defaultBlockState()) << 8, waterTop);
						} else {
							add(sheet.id(water) << 8, waterTop);
						}
						if (waterTop < height) add(air, height);
					} else if (n <= 0) {
						sheet.biomes[c] = biome(bx, Math.max(top, minY), bz);
						add(air, height);
					} else {
						Holder<Biome> biome = biome(bx, top - 1, bz);
						sheet.biomes[c] = biome;
						int low = low(c, x, z, n);
						rules.updateXZ(bx, bz, gradient(x, z, 1, s), gradient(x, z, 16, s));
						materials(bx, bz, s, top, n, low, minY, top < seaLevel ? seaLevel : Integer.MIN_VALUE);
						topStates(c, n, low);
						boolean snowy = snowy(biome, bx, bz, top, n, low);
						int end = snowy ? Math.min(height, Math.ceilDiv(top + 1 - minY, s)) : n;
						addGround(sheet, n, low, snowy ? end - 1 : -1);
						if (end > n) addMerging(sheet.id(Blocks.SNOW.defaultBlockState()) << 8, end);
						if (end < height) add(air, height);
					}
					sheet.columns[c] = Arrays.copyOf(runs, runCount);
				}
			}
			long t2 = System.nanoTime();
			surfaceNanos += t2 - t1;
			if (grower != null && growTrees && level <= ICE_LEVELS) {
				plantTrees(sheet, level, x0, z0, s);
				treeNanos += System.nanoTime() - t2;
			}
			pool.garbageCollect();
			if (DIGEST) digest(sheet, level);
			return sheet;
		}

		private void digest(Sheet sheet, int level) {
			java.util.zip.CRC32 crc = digest[level];
			int[] names = new int[sheet.palette.size()];
			for (int i = 0; i < names.length; i++) names[i] = String.valueOf(sheet.palette.get(i)).hashCode();
			java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(8);
			for (int c = 0; c < 256; c++) {
				for (long r : sheet.columns[c]) {
					int what = (int) (r >>> 16);
					int id = what >>> 8;
					b.clear();
					b.putInt(id < names.length ? names[id] : id).putInt((what & 0xFF) << 16 | (int) (r & 0xFFFF));
					crc.update(b.array(), 0, 8);
				}
				b.clear();
				b.putInt(sheet.ground[c]).putInt(sheet.biomes[c] == null ? 0 : String.valueOf(sheet.biomes[c].unwrapKey().orElse(null)).hashCode());
				crc.update(b.array(), 0, 8);
			}
			digested[level]++;
		}

		private void topStates(int c, int n, int low) {
			topStates[c] = materials[n - 1 - low];
			underStates[c] = n - 2 >= low ? materials[n - 2 - low] : defaultBlock;
		}

		private void plantTrees(Sheet sheet, int level, int x0, int z0, int s) {
			treeX0 = x0;
			treeZ0 = z0;
			treeS = s;
			treeSheet = sheet;
			pastSheet.clear();
			pastSheet.defaultReturnValue(Integer.MIN_VALUE);
			int span = 16 << level;
			int height = (topY - minY + s - 1) >> level;
			Long2ObjectOpenHashMap<BlockState> blocks = new Long2ObjectOpenHashMap<>();
			final boolean arrays = TREE_ARRAYS && level > 0;
			int gathered = 0, columns = 0;
			if (arrays) {
				if (columnTop.length < span * span) columnTop = new int[span * span];
				Arrays.fill(columnTop, 0, span * span, -1);
			}
			final boolean timed = TREE_TIMES;
			long tg = 0, tm = 0, grow = 0, gather = 0;
			if (timed) tg = System.nanoTime();
			if (CENSUS_VOLUMES && level >= 2 && biomeSource instanceof MultiNoiseBiomeSource) {
				long c0 = timed ? System.nanoTime() : 0;
				prefetchCensus(level, x0, z0, span);
				if (timed) {
					tg = System.nanoTime();
					stage[T_CENSUS] += tg - c0;
				}
			}
			for (int cz = (z0 - TREE_REACH) >> 4; cz <= (z0 + span + TREE_REACH - 1) >> 4; cz++) {
				for (int cx = (x0 - TREE_REACH) >> 4; cx <= (x0 + span + TREE_REACH - 1) >> 4; cx++) {
					boolean inside = cx << 4 >= x0 && (cx << 4) + 16 <= x0 + span && cz << 4 >= z0 && (cz << 4) + 16 <= z0 + span;
					long key = treeKey(level, cx, cz);
					Kept k = kept.getAndMoveToFirst(key);
					if (k == null || inside && !k.exact()) {
						long g0 = timed ? System.nanoTime() : 0;
						k = new Kept(grower.grow(cx, cz, this, level == 0, inside, level <= TREE_LEVELS), inside);
						if (timed) grow += System.nanoTime() - g0;
						treeChunks++;
						counts[C_MISS]++;
						kept.putAndMoveToFirst(key, k);
						if (kept.size() > TREES_KEPT) kept.removeLast();
					} else {
						counts[C_HIT]++;
					}
					long[] positions = k.grown().positions();
					BlockState[] states = k.grown().states();
					for (int i = 0; i < positions.length; i++) {
						int x = BlockPos.getX(positions[i]) - x0, y = BlockPos.getY(positions[i]) - minY, z = BlockPos.getZ(positions[i]) - z0;
						if (x < 0 || z < 0 || x >= span || z >= span || y < 0 || !FarTrees.shows(states[i])) continue;
						if (arrays) {
							if (gathered == gatherKeys.length) {
								gatherKeys = Arrays.copyOf(gatherKeys, gathered * 2);
								gatherStates = Arrays.copyOf(gatherStates, gathered * 2);
							}
							gatherKeys[gathered] = morton(x, y, z) << SEQ_BITS | gathered;
							gatherStates[gathered++] = states[i];
							int column = z * span + x, top = columnTop[column];
							if (top < 0) {
								if (columns == columnList.length) columnList = Arrays.copyOf(columnList, columns * 2);
								columnList[columns++] = column;
							}
							if (top < y) columnTop[column] = y;
						} else {
							blocks.put(pack(x, y, z), states[i]);
						}
					}
				}
			}
			if (timed) {
				long now = System.nanoTime();
				stage[T_GROW] += grow;
				stage[T_GATHER] += now - tg - grow;
				counts[C_BLOCKS] += arrays ? gathered : blocks.size();
				counts[C_SHEETS]++;
				tm = now;
			}
			if (arrays ? gathered == 0 : blocks.isEmpty()) return;
			treeVoxels.clear();
			if (arrays) {
				for (int i = 0; i < columns; i++) {
					int column = columnList[i], x = column & (span - 1), z = column >> (4 + level), y = columnTop[column] + 1;
					int c = Math.min(z / treeS, 15) * 16 + Math.min(x / treeS, 15);
					Holder<Biome> biome = sheet0Biome(c);
					if (biome != null && minY + y < topY && biome.value().coldEnoughToSnow(pos.set(x0 + x, minY + y, z0 + z), seaLevel)) {
						if (gathered == gatherKeys.length) {
							gatherKeys = Arrays.copyOf(gatherKeys, gathered * 2);
							gatherStates = Arrays.copyOf(gatherStates, gathered * 2);
						}
						gatherKeys[gathered] = morton(x, y, z) << SEQ_BITS | gathered;
						gatherStates[gathered++] = Blocks.SNOW.defaultBlockState();
					}
				}
				if (timed) {
					long now = System.nanoTime();
					stage[T_SNOW] += now - tm;
					tm = now;
				}
				Arrays.sort(gatherKeys, 0, gathered);
				if (stepKeys[0].length < gathered) {
					for (int i = 0; i < 2; i++) {
						stepKeys[i] = new long[gathered + (gathered >> 1)];
						stepStates[i] = new BlockState[gathered + (gathered >> 1)];
					}
				}
				long[] inKeys = stepKeys[0];
				BlockState[] inStates = stepStates[0];
				for (int i = 0; i < gathered; i++) {
					inKeys[i] = gatherKeys[i] >>> SEQ_BITS;
					inStates[i] = gatherStates[(int) (gatherKeys[i] & SEQ_MASK)];
				}
				int n = gathered, which = 0;
				for (int k = 1; k <= level; k++) {
					which ^= 1;
					n = halveSorted(inKeys, inStates, n, stepKeys[which], stepStates[which]);
					inKeys = stepKeys[which];
					inStates = stepStates[which];
					if (timed) {
						long now = System.nanoTime();
						stage[T_HALVE + k - 1] += now - tm;
						tm = now;
					}
				}
				for (int i = 0; i < n; i++) {
					long m = inKeys[i];
					int c = unmortonZ(m) * 16 + unmortonX(m), v = unmortonY(m);
					if (v >= voxels[c] && v < height) treeVoxels.put(voxel(c, v), inStates[i]);
				}
			} else if (level == 0) {
				for (Long2ObjectOpenHashMap.Entry<BlockState> e : blocks.long2ObjectEntrySet()) {
					long p = e.getLongKey();
					int c = unpackZ(p) * 16 + unpackX(p), v = unpackY(p), n = voxels[c];
					if (v >= n || v == n - 1 && topStates[c] != null && what(sheet.columns[c], v) >>> 8 != HIDDEN) {
						treeVoxels.put(voxel(c, v), e.getValue());
					}
				}
			} else {
				addSnowTops(blocks, x0, z0);
				if (timed) {
					long now = System.nanoTime();
					stage[T_SNOW] += now - tm;
					tm = now;
				}
				Long2ObjectOpenHashMap<BlockState> cur = blocks;
				for (int k = 1; k <= level; k++) {
					cur = halve(cur);
					if (timed) {
						long now = System.nanoTime();
						stage[T_HALVE + k - 1] += now - tm;
						tm = now;
					}
				}
				for (Long2ObjectOpenHashMap.Entry<BlockState> e : cur.long2ObjectEntrySet()) {
					long p = e.getLongKey();
					int c = unpackZ(p) * 16 + unpackX(p), v = unpackY(p);
					if (v >= voxels[c] && v < height) treeVoxels.put(voxel(c, v), e.getValue());
				}
			}
			treeVoxelCount += treeVoxels.size();
			if (timed) {
				long now = System.nanoTime();
				stage[T_VOXELS] += now - tm;
				tm = now;
			}
			if (treeVoxels.isEmpty()) return;
			treeKeys.clear();
			treeKeys.addAll(treeVoxels.keySet());
			long[] keys = treeKeys.elements();
			int count = treeKeys.size();
			LongArrays.quickSort(keys, 0, count);
			int snowWhat = sheet.id(Blocks.SNOW.defaultBlockState()) << 8, air = (skyLight ? 15 : 0) << 4;
			int[] vs = new int[height + 2], whats = new int[height + 2];
			for (int i = 0; i < count; ) {
				int c = (int) (keys[i] >>> 32), end = i, m = 0;
				while (end < count && (int) (keys[end] >>> 32) == c) end++;
				int n = voxels[c], topTree = (int) keys[end - 1];
				long[] old = sheet.columns[c];
				boolean above = topTree >= n, groundSnow = above && n < height && what(old, n) == snowWhat, cleared = false;
				for (; i < end; i++) {
					int v = (int) keys[i];
					if (groundSnow && !cleared && v >= n) {
						if (v > n) {
							vs[m] = n;
							whats[m++] = air;
						}
						cleared = true;
					}
					vs[m] = v;
					whats[m++] = sheet.id(treeVoxels.get(keys[i])) << 8;
				}
				if (level == 0 && above && topTree + 1 < height && (groundSnow || snowsAt(c, topTree + 1))) {
					vs[m] = topTree + 1;
					whats[m++] = snowWhat;
				}
				sheet.columns[c] = overlay(old, vs, whats, m);
			}
			if (timed) stage[T_OVERLAY] += System.nanoTime() - tm;
		}

		private void prefetchCensus(int level, int x0, int z0, int span) {
			int cx0 = (x0 - TREE_REACH) >> 4, cx1 = (x0 + span + TREE_REACH - 1) >> 4, cz0 = (z0 - TREE_REACH) >> 4, cz1 = (z0 + span + TREE_REACH - 1) >> 4;
			int qx0 = cx0 * 4 - 1, qz0 = cz0 * 4 - 1, qw = (cx1 - cx0 + 1) * 4 + 2, qd = (cz1 - cz0 + 1) * 4 + 2;
			boolean[] wanted = null;
			for (int cz = cz0; cz <= cz1; cz++) {
				for (int cx = cx0; cx <= cx1; cx++) {
					Kept k = kept.get(treeKey(level, cx, cz));
					boolean inside = cx << 4 >= x0 && (cx << 4) + 16 <= x0 + span && cz << 4 >= z0 && (cz << 4) + 16 <= z0 + span;
					if (k != null && !(inside && !k.exact())) continue;
					if (wanted == null) wanted = new boolean[qw * qd];
					for (int qz = cz * 4 - 1; qz <= cz * 4 + 4; qz++) {
						int row = (qz - qz0) * qw - qx0;
						for (int qx = cx * 4 - 1; qx <= cx * 4 + 4; qx++) wanted[row + qx] = true;
					}
				}
			}
			if (wanted == null) return;
			int minQ = minY >> 2, maxQ = (topY - 1) >> 2;
			int[] ys = censusYs;
			for (int tz = 0; tz < qd; tz += CENSUS_TILE) {
				for (int tx = 0; tx < qw; tx += CENSUS_TILE) {
					int nx = Math.min(CENSUS_TILE, qw - tx), nz = Math.min(CENSUS_TILE, qd - tz);
					int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, columns = 0;
					for (int j = 0; j < nz; j++) {
						for (int i = 0; i < nx; i++) {
							if (!wanted[(tz + j) * qw + tx + i]) continue;
							int qy = FarTrees.censusQuartY(this, qx0 + tx + i, qz0 + tz + j);
							ys[j * CENSUS_TILE + i] = qy;
							lo = Math.min(lo, Math.max(minQ, Math.min(qy, maxQ)));
							hi = Math.max(hi, Math.max(minQ, Math.min(qy + 1, maxQ)));
							columns++;
						}
					}
					if (columns == 0 || hi - lo + 1 > CENSUS_MAX_HEIGHT) continue;
					BiomeResolver tile = biomeSource.createResolverForChunk(climate, qx0 + tx, lo, qz0 + tz, nx, hi - lo + 1, nz);
					for (int j = 0; j < nz; j++) {
						for (int i = 0; i < nx; i++) {
							if (!wanted[(tz + j) * qw + tx + i]) continue;
							int qx = qx0 + tx + i, qz = qz0 + tz + j, qy = ys[j * CENSUS_TILE + i];
							for (int dy = 0; dy <= 1; dy++) {
								int y = Math.clamp(qy + dy, minQ, maxQ);
								long key = BlockPos.asLong(qx, y, qz);
								Holder<Biome> have = biomeMemo.get(key);
								if (have != null && !CHECK_CENSUS) continue;
								Holder<Biome> made = tile.getNoiseBiome(qx, y, qz);

								if (CHECK_CENSUS) {
									Holder<Biome> spot = biomes.getNoiseBiome(qx, y, qz);
									counts[C_CHECKED]++;
									if (spot != made) counts[C_DIFFER]++;
									made = spot;
								}
								if (have == null) biomeMemo.put(key, made);
							}
						}
					}
				}
			}
		}

		private final int[] censusYs = new int[CENSUS_TILE * CENSUS_TILE];

		private static final int SEQ_BITS = 27;
		private static final long SEQ_MASK = (1L << SEQ_BITS) - 1;
		private long[] gatherKeys = new long[4096];
		private BlockState[] gatherStates = new BlockState[4096];
		private int[] columnTop = new int[0], columnList = new int[1024];
		private final long[][] stepKeys = {new long[0], new long[0]};
		private final BlockState[][] stepStates = {new BlockState[0], new BlockState[0]};

		private static int halveSorted(long[] keys, BlockState[] states, int n, long[] outKeys, BlockState[] outStates) {
			BlockState[] children = new BlockState[8];
			int out = 0;
			for (int i = 0; i < n; ) {
				long parent = keys[i] >>> 3;
				Arrays.fill(children, null);
				int solid = 0;
				for (; i < n && keys[i] >>> 3 == parent; i++) {
					int slot = (int) (keys[i] & 7);
					if (children[slot] == null) solid++;
					children[slot] = states[i];
				}
				if (solid < 4) continue;
				BlockState state = mostCommon(children, 4);
				outKeys[out] = parent;
				outStates[out++] = state != null ? state : mostCommon(children, 0);
			}
			return out;
		}

		private static long morton(int x, int y, int z) {
			return spread(x) | spread(z) << 1 | spread(y) << 2;
		}

		private static long spread(long v) {
			v &= 0xFFF;
			v = (v | v << 32) & 0x1f00000000ffffL;
			v = (v | v << 16) & 0x1f0000ff0000ffL;
			v = (v | v << 8) & 0x100f00f00f00f00fL;
			v = (v | v << 4) & 0x10c30c30c30c30c3L;
			v = (v | v << 2) & 0x1249249249249249L;
			return v;
		}

		private static long compact(long m) {
			m &= 0x1249249249249249L;
			m = (m ^ m >> 2) & 0x10c30c30c30c30c3L;
			m = (m ^ m >> 4) & 0x100f00f00f00f00fL;
			m = (m ^ m >> 8) & 0x1f0000ff0000ffL;
			m = (m ^ m >> 16) & 0x1f00000000ffffL;
			m = (m ^ m >> 32) & 0x1fffffL;
			return m & 0xFFF;
		}

		private static int unmortonX(long m) {
			return (int) compact(m);
		}

		private static int unmortonZ(long m) {
			return (int) compact(m >> 1);
		}

		private static int unmortonY(long m) {
			return (int) compact(m >> 2);
		}

		private void addSnowTops(Long2ObjectOpenHashMap<BlockState> blocks, int x0, int z0) {
			Long2IntOpenHashMap highest = new Long2IntOpenHashMap();
			highest.defaultReturnValue(-1);
			for (long p : blocks.keySet()) {
				long column = pack(unpackX(p), 0, unpackZ(p));
				highest.put(column, Math.max(highest.get(column), unpackY(p)));
			}
			BlockState snow = Blocks.SNOW.defaultBlockState();
			for (Long2IntMap.Entry e : highest.long2IntEntrySet()) {
				long column = e.getLongKey();
				int x = unpackX(column), z = unpackZ(column), y = e.getIntValue() + 1;
				int c = Math.min(z / treeS, 15) * 16 + Math.min(x / treeS, 15);
				Holder<Biome> biome = sheet0Biome(c);
				if (biome != null && minY + y < topY && biome.value().coldEnoughToSnow(pos.set(x0 + x, minY + y, z0 + z), seaLevel)) {
					blocks.put(pack(x, y, z), snow);
				}
			}
		}

		private boolean snowsAt(int c, int v) {
			Holder<Biome> biome = sheet0Biome(c);
			return biome != null && biome.value().coldEnoughToSnow(pos.set(treeX0 + (c & 15) * treeS, minY + v * treeS, treeZ0 + (c >> 4) * treeS), seaLevel);
		}

		private @Nullable Holder<Biome> sheet0Biome(int c) {
			return treeSheet == null ? null : treeSheet.biomes[c];
		}

		private Long2ObjectOpenHashMap<BlockState> halve(Long2ObjectOpenHashMap<BlockState> below) {
			Long2ObjectOpenHashMap<BlockState[]> parents = new Long2ObjectOpenHashMap<>();
			for (Long2ObjectOpenHashMap.Entry<BlockState> e : below.long2ObjectEntrySet()) {
				long p = e.getLongKey();
				int x = unpackX(p), y = unpackY(p), z = unpackZ(p);
				BlockState[] children = parents.computeIfAbsent(pack(x >> 1, y >> 1, z >> 1), k -> new BlockState[8]);
				children[(y & 1) * 4 + (z & 1) * 2 + (x & 1)] = e.getValue();
			}
			Long2ObjectOpenHashMap<BlockState> out = new Long2ObjectOpenHashMap<>();
			for (Long2ObjectOpenHashMap.Entry<BlockState[]> e : parents.long2ObjectEntrySet()) {
				BlockState[] children = e.getValue();
				int solid = 0;
				for (BlockState b : children) if (b != null) solid++;
				if (solid < 4) continue;
				BlockState state = mostCommon(children, 4);
				out.put(e.getLongKey(), state != null ? state : mostCommon(children, 0));
			}
			return out;
		}

		private static @Nullable BlockState mostCommon(BlockState[] children, int from) {
			BlockState best = null;
			int bestCount = 0;
			for (int i = from; i < from + 4; i++) {
				if (children[i] == null) continue;
				int n = 0;
				for (int j = from; j < from + 4; j++) if (children[j] == children[i]) n++;
				if (n > bestCount) {
					best = children[i];
					bestCount = n;
				}
			}
			return best;
		}

		private static int what(long[] runs, int v) {
			for (long r : runs) if (v < (int) (r & 0xFFFF)) return (int) (r >>> 16);
			return -1;
		}

		private long[] overlay(long[] old, int[] vs, int[] whats, int n) {
			runCount = 0;
			int bottom = 0, k = 0;
			for (long r : old) {
				int top = (int) (r & 0xFFFF), what = (int) (r >>> 16), y = bottom;
				for (; k < n && vs[k] < top; k++) {
					if (vs[k] < y) continue;
					if (vs[k] > y) addMerging(what, vs[k]);
					addMerging(whats[k], vs[k] + 1);
					y = vs[k] + 1;
				}
				if (y < top) addMerging(what, top);
				bottom = top;
			}
			return Arrays.copyOf(runs, runCount);
		}

		private static long treeKey(int level, int cx, int cz) {
			return ((long) cx & 0xFFFFFFFL) << 32 | ((long) cz & 0xFFFFFFFL) << 4 | level;
		}

		private static long pack(int x, int y, int z) {
			return (long) y << 20 | (long) z << 10 | x;
		}

		private static int unpackX(long p) {
			return (int) (p & 1023);
		}

		private static int unpackZ(long p) {
			return (int) (p >> 10 & 1023);
		}

		private static int unpackY(long p) {
			return (int) (p >> 20);
		}

		private static long voxel(int c, int v) {
			return (long) c << 32 | v;
		}

		@Override
		public int top(int x, int z) {
			int s = treeS;
			if (building && (x < treeX0 || z < treeZ0 || x >= treeX0 + 16 * s || z >= treeZ0 + 16 * s)) {
				long column = BlockPos.asLong(x, 0, z);
				int top = pastSheet.get(column);
				if (top == Integer.MIN_VALUE) {
					top = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random);
					pastSheet.put(column, top);
				}
				return top;
			}
			if (s == 1) return tops[Mth.clamp(z - treeZ0, 0, 15) * 16 + Mth.clamp(x - treeX0, 0, 15)];
			float fx = Mth.clamp((x - treeX0) / (float) s, 0.0F, 15.0F), fz = Mth.clamp((z - treeZ0) / (float) s, 0.0F, 15.0F);
			int i = Math.min((int) fx, 14), j = Math.min((int) fz, 14);
			int a = tops[j * 16 + i], b = tops[j * 16 + i + 1], c = tops[j * 16 + i + 16], d = tops[j * 16 + i + 17];
			if (Math.max(Math.max(a, b), Math.max(c, d)) - Math.min(Math.min(a, b), Math.min(c, d)) > 4 * s) {
				return tops[Math.round(fz) * 16 + Math.round(fx)];
			}
			float tx = fx - i, tz = fz - j;
			return Math.round(Mth.lerp(tz, Mth.lerp(tx, a, b), Mth.lerp(tx, c, d)));
		}

		private int nearest(int x, int z) {
			int i = Mth.clamp(Math.round((x - treeX0) / (float) treeS), 0, 15), j = Mth.clamp(Math.round((z - treeZ0) / (float) treeS), 0, 15);
			return j * 16 + i;
		}

		@Override
		public BlockState surface(int x, int z) {
			int c = nearest(x, z);
			BlockState state = topStates[c];
			if (state != null) return state;
			int top = tops[c], n = voxels[c];
			if (top >= seaLevel || top <= minY || seaLevel - top > 5 || n <= 0) return defaultBlock;
			int cx = c & 15, cz = c >> 4, bx = treeX0 + cx * treeS, bz = treeZ0 + cz * treeS;
			rules.updateXZ(bx, bz, gradient(cx, cz, 1, treeS), gradient(cx, cz, 16, treeS));
			materials(bx, bz, treeS, top, n, n - 1, minY, seaLevel);
			topStates[c] = materials[0];
			underStates[c] = defaultBlock;
			return materials[0];
		}

		@Override
		public BlockState under(int x, int z, int depth) {
			BlockState state = underStates[nearest(x, z)];
			return state != null && depth <= UNDER_DEPTH ? state : defaultBlock;
		}

		@Override
		public void building(boolean on) {
			building = on;
		}

		@Override
		public Holder<Biome> noiseBiome(int quartX, int quartY, int quartZ) {
			int qy = Mth.clamp(quartY, minY >> 2, (topY - 1) >> 2);
			long key = BlockPos.asLong(quartX, qy, quartZ);
			Holder<Biome> biome = biomeMemo.get(key);
			if (biome == null) {
				biome = biomes.getNoiseBiome(quartX, qy, quartZ);
				biomeMemo.put(key, biome);
			}
			return biome;
		}

		private int low(int c, int x, int z, int n) {
			int low = n - 1;
			low = Math.min(low, x > 0 ? floors[c - 1] : n - 4);
			low = Math.min(low, x < 15 ? floors[c + 1] : n - 4);
			low = Math.min(low, z > 0 ? floors[c - 16] : n - 4);
			low = Math.min(low, z < 15 ? floors[c + 16] : n - 4);
			return Math.max(low, Math.max(0, n - materials.length));
		}

		private int gradient(int x, int z, int step, int s) {
			int i = step == 1 ? x : z, row = step == 1 ? z * 16 : x;
			return (tops[row + Math.min(i + 1, 15) * step] - tops[row + Math.max(i - 1, 0) * step]) / s;
		}

		private boolean snowy(Holder<Biome> biome, int bx, int bz, int top, int n, int low) {
			return top >= seaLevel && top < topY && biome.value().coldEnoughToSnow(pos.set(bx, top, bz), seaLevel)
					&& snowCanLie(materials[n - 1 - low]);
		}

		private void materials(int bx, int bz, int s, int top, int n, int low, int base, int waterHeight) {
			for (int v = n - 1; v >= low; v--) {
				int y = Math.min(minY + (v + 1) * s - 1, top - 1);
				int depth = top - y, below = y - base + 1;
				BlockState state = null;
				if (depth <= RULE_DEPTH || base > minY && below <= 8) {
					rules.updateY(depth, below, waterHeight, y);
					state = rule.tryApply(bx, y, bz);
				}
				materials[v - low] = state != null ? state : defaultBlock;
			}
		}

		private void addGround(Sheet sheet, int n, int low, int snow) {
			if (low > (runCount == 0 ? 0 : (int) runs[runCount - 1] & 0xFFFF)) add(HIDDEN << 8, low);
			int snowWhat = snow >= 0 ? sheet.id(Blocks.SNOW.defaultBlockState()) << 8 : 0;
			for (int v = low; v < n; v++) addMerging(v == snow ? snowWhat : sheet.id(materials[v - low]) << 8, v + 1);
		}

		private boolean snowCanLie(BlockState state) {
			return !state.is(Blocks.ICE) && !state.is(Blocks.PACKED_ICE) && !state.is(Blocks.BLUE_ICE) && !state.is(Blocks.SNOW_BLOCK)
					&& !state.is(Blocks.POWDER_SNOW) && state.getFluidState().isEmpty();
		}

		private void add(int what, int top) {
			if (runCount == runs.length) runs = Arrays.copyOf(runs, runCount * 2);
			runs[runCount++] = (long) what << 16 | top;
		}

		private void addMerging(int what, int top) {
			if (runCount > 0 && (int) (runs[runCount - 1] >>> 16) == what) {
				runs[runCount - 1] = (long) what << 16 | top;
			} else {
				add(what, top);
			}
		}

		private void readPrelim(int x0, int z0, int span) {
			grid = (span >> 4) + 1;
			gridX = x0;
			gridZ = z0;
			if (prelimGrid.length != grid * grid) prelimGrid = new float[grid * grid];
			DensityVolume volume = new DensityVolume(grid, 1, grid, x0, 0, z0, 16, 1, 16);
			try (ScopedDensityBuffer buffer = prelim.sampleVolume(volume)) {
				for (int i = 0; i < prelimGrid.length; i++) prelimGrid[i] = buffer.get(i);
			}
		}

		private float prelimAt(int x, int z) {
			int rx = x - gridX, rz = z - gridZ, span = (grid - 1) * 16;
			if (rx < 0 || rz < 0 || rx > span || rz > span) return random.getSampler(prelimFunction).sampleValue(context, x, 0, z);
			int gx = Math.min(rx >> 4, grid - 2), gz = Math.min(rz >> 4, grid - 2);
			float fx = (rx - gx * 16) / 16.0F, fz = (rz - gz * 16) / 16.0F;
			float a = Mth.lerp(fx, prelimGrid[gz * grid + gx], prelimGrid[gz * grid + gx + 1]);
			float b = Mth.lerp(fx, prelimGrid[(gz + 1) * grid + gx], prelimGrid[(gz + 1) * grid + gx + 1]);
			return Mth.lerp(fz, a, b);
		}

		private int groundExact(int x0, int z0, int s, int lo, int hi) {
			int h = hi - lo, found = 0;
			DensityVolume volume = new DensityVolume(16, h, 16, x0, lo, z0, s, 1, s);
			samples += 256L * h;
			try (ScopedDensityBuffer buffer = full.sampleVolume(volume)) {
				for (int c = 0; c < 256; c++) {
					int base = c * h, y = h - 1;
					while (y >= 0 && buffer.get(base + y) <= 0.0F) y--;
					if (y == h - 1) found |= 1;
					if (y < 0) {
						found |= 2;
						tops[c] = lo == minY ? minY : lo;
					} else {
						tops[c] = lo + y + 1;
					}
				}
			}
			return found;
		}

		private void groundSearch(int x0, int z0, int s) {
			for (int c = 0; c < 256; c++) {
				int guess;
				if (noSurface) guess = topY;
				else if (c == 0 || s >= 16) guess = Mth.floor(prelims[c]) + START;
				else guess = Math.max((c & 15) > 0 ? tops[c - 1] : Integer.MIN_VALUE, c >= 16 ? tops[c - 16] : Integer.MIN_VALUE) + NEXT;
				tops[c] = searchColumn(x0 + (c & 15) * s, z0 + (c >> 4) * s, guess);
			}
		}

		private int searchColumn(int bx, int bz, int guess) {
			int y = Mth.clamp(guess & ~7, minY, topY);
			float d = coarse.sampleValue(bx, y, bz);
			samples++;
			if (d > 0.0F) {
				while (true) {
					int up = y + 8;
					if (up > topY) return Math.min(topY, y + 1);
					float e = coarse.sampleValue(bx, up, bz);
					samples++;
					if (e <= 0.0F) {
						if (up + 8 <= topY) {
							float f = coarse.sampleValue(bx, up + 8, bz);
							samples++;
							if (f > 0.0F) {
								y = up + 8;
								d = f;
								continue;
							}
						}
						return Math.min(topY, crossing(y, d, e));
					}
					y = up;
					d = e;
				}
			}
			while (true) {
				int down = y - 8;
				if (down < minY) return minY;
				float e = coarse.sampleValue(bx, down, bz);
				samples++;
				if (e > 0.0F) return Math.min(topY, crossing(down, e, d));
				y = down;
				d = e;
			}
		}

		private void groundBand(int x0, int z0, int s) {
			int n = (16 * s >> 2) + 1, lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, previous = 0, rowFirst = 0;
			for (int j = 0; j < n; j++) {
				for (int i = 0; i < n; i++) {
					int bx = x0 + 4 * i, bz = z0 + 4 * j;
					int guess = noSurface ? topY : i == 0 && j == 0 ? Mth.floor(prelims[0]) + START : previous + NEXT;
					int top = searchColumn(bx, bz, guess);
					if (i == 0) rowFirst = top;
					previous = i == n - 1 ? rowFirst : top;
					lowest = Math.min(lowest, top);
					highest = Math.max(highest, top);
				}
			}
			if (shapeLo <= shapeHi) {
				lowest = Math.min(lowest, shapeLo);
				highest = Math.max(highest, shapeHi);
			}
			int lo = Mth.clamp(lowest - 8 & ~7, minY, topY - 8), hi = Mth.clamp(highest + 8 + 7 & ~7, lo + 8, topY);
			int want = exact(x0, z0, s, lo, hi, FIRST);
			for (int round = 0; round < 4 && (want & UP) != 0 && hi < topY; round++) {
				int next = Math.min(topY, hi + MORE);
				want = want & DOWN | exact(x0, z0, s, hi, next, UP);
				hi = next;
			}
			for (int round = 0; round < 4 && (want & DOWN) != 0 && lo > minY; round++) {
				int next = Math.max(minY, lo - MORE);
				want = exact(x0, z0, s, next, lo, DOWN);
				lo = next;
			}
		}

		private int exact(int x0, int z0, int s, int lo, int hi, int mode) {
			int h = hi - lo, left = 0;
			DensityVolume volume = new DensityVolume(16, h, 16, x0, lo, z0, s, 1, s);
			samples += 256L * h;
			try (ScopedDensityBuffer buffer = full.sampleVolume(volume)) {
				for (int c = 0; c < 256; c++) {
					if (mode != FIRST && (need[c] & mode) == 0) continue;
					int base = c * h, y = h - 1;
					while (y >= 0 && buffer.get(base + y) <= 0.0F) y--;
					int flags = 0;
					if (y == h - 1 && mode != DOWN) {
						tops[c] = hi;
						flags = UP;
					} else if (y >= 0) {
						tops[c] = lo + y + 1;
					} else {
						tops[c] = lo;
						if (mode != UP && lo > minY) flags = DOWN;
					}
					need[c] = flags;
					left |= flags;
				}
			}
			return left;
		}

		private static int crossing(int y, float a, float b) {
			return Mth.clamp(Mth.ceil(y + 8.0F * a / (a - b)), y + 1, y + 8);
		}

		private void gapScan(int c, int bx, int bz) {
			int k = c * MAX_SEG, m = 0, top = tops[c];
			int limit = noSurface ? minY : Math.max(minY, Mth.floor(prelims[c]) - 8);
			int knownY = Integer.MIN_VALUE;
			float known = 0.0F;
			while (true) {
				segTops[k + m] = top;
				segBottoms[k + m] = minY;
				m++;
				if (m == MAX_SEG || !noSurface && top <= prelims[c] + GAP_ABOVE) break;
				int y = top - 1 & ~7;
				if (y - 8 < limit) break;
				float above = 1.0F, d = y == knownY ? known : sample(bx, y, bz), e = 0.0F;
				boolean first = true, found = false;
				while (y - 8 >= limit) {
					e = sample(bx, y - 8, bz);
					if (d <= 0.0F && e <= 0.0F) {
						found = true;
						break;
					}
					above = d;
					d = e;
					y -= 8;
					first = false;
				}
				if (!found) break;
				segBottoms[k + m - 1] = first ? Math.min(top - 1, y + 1) : crossing(y, d, above);
				if (m == 1) gapColumns++;
				int lower = Integer.MIN_VALUE;
				for (int ay = y - 8; ay - 8 >= minY; ay -= 8) {
					float f = sample(bx, ay - 8, bz);
					if (f > 0.0F) {
						lower = crossing(ay - 8, f, e);
						knownY = ay - 8;
						known = f;
						break;
					}
					e = f;
				}
				if (lower == Integer.MIN_VALUE) break;
				top = lower;
			}
			segCount[c] = m;
		}

		private float sample(int bx, int y, int bz) {
			samples++;
			gapSamples++;
			return coarse.sampleValue(bx, y, bz);
		}

		private int groundCoarse(int x0, int z0, int s, int lo, int hi) {
			int n = (hi - lo) / 8 + 1, found = 0;
			DensityVolume volume = new DensityVolume(16, n, 16, x0, lo, z0, s, 8, s);
			samples += 256L * n;
			try (ScopedDensityBuffer buffer = coarse.sampleVolume(volume)) {
				for (int c = 0; c < 256; c++) {
					int base = c * n, k = n - 1;
					while (k >= 0 && buffer.get(base + k) <= 0.0F) k--;
					if (k == n - 1) found |= 1;
					if (k < 0) {
						found |= 2;
						tops[c] = lo == minY ? minY : lo;
					} else if (k == n - 1) {
						tops[c] = Math.min(topY, lo + 8 * k + 1);
					} else {
						float a = buffer.get(base + k), b = buffer.get(base + k + 1);
						int y = lo + 8 * k;
						tops[c] = Mth.clamp(Mth.ceil(y + 8.0F * a / (a - b)), y + 1, y + 8);
					}
				}
			}
			return found;
		}

		private Holder<Biome> biome(int x, int y, int z) {
			long key = BlockPos.asLong(x, y, z);
			Holder<Biome> biome = blockBiomeMemo.get(key);
			if (biome == null) {
				biome = zoom.getBiome(new BlockPos(x, y, z));
				blockBiomeMemo.put(key, biome);
			}
			return biome;
		}
	}
}
