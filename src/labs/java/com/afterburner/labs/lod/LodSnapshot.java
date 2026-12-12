package com.afterburner.labs.lod;

import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

final class LodSnapshot {
	private static final DataLayer FULL_SKY = new DataLayer(15), DARK = new DataLayer(0);
	private static final Identifier PLAINS = Identifier.withDefaultNamespace("plains");

	final LodWorld world;
	final int cx, cz;
	private final @Nullable PalettedContainer<BlockState>[] blocks;
	private final @Nullable DataLayer[] sky;
	private final @Nullable DataLayer[] blockLight;
	private final Identifier[] biomes = new Identifier[16];
	final long bytes;

	@SuppressWarnings("unchecked")
	LodSnapshot(LodWorld world, ClientLevel level, LevelChunk chunk) {
		this.world = world;
		this.cx = chunk.getPos().x();
		this.cz = chunk.getPos().z();
		LevelChunkSection[] sections = chunk.getSections();
		int n = sections.length;
		blocks = new PalettedContainer[n];
		sky = new DataLayer[n];
		blockLight = new DataLayer[n];
		LevelLightEngine light = level.getLightEngine();
		int minSection = chunk.getMinSectionY();
		long size = 256;
		for (int i = 0; i < n; i++) {
			LevelChunkSection section = sections[i];
			if (section != null && !section.hasOnlyAir()) {
				blocks[i] = section.getStates().copy();
				size += blocks[i].bitsPerEntry() * 512L + 64;
			}
			SectionPos pos = SectionPos.of(cx, minSection + i, cz);
			if (world.skyLight) {
				DataLayer layer = light.getLayerListener(LightLayer.SKY).getDataLayerData(pos);
				if (layer != null) {
					if (layer.isDefinitelyFilledWith(15)) {
						sky[i] = FULL_SKY;
					} else if (layer.isDefinitelyFilledWith(0)) {
						sky[i] = DARK;
					} else {
						sky[i] = layer.copy();
						size += 2048;
					}
				}
			}
			DataLayer layer = light.getLayerListener(LightLayer.BLOCK).getDataLayerData(pos);
			if (layer != null && !layer.isDefinitelyFilledWith(0)) {
				blockLight[i] = layer.copy();
				size += 2048;
			}
		}
		for (int qz = 0; qz < 4; qz++) {
			for (int qx = 0; qx < 4; qx++) {
				int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, qx * 4 + 2, qz * 4 + 2);
				Holder<Biome> biome = chunk.getNoiseBiome(qx, y >> 2, qz);
				biomes[qz * 4 + qx] = biome.unwrapKey().map(k -> k.identifier()).orElse(PLAINS);
			}
		}
		bytes = size;
	}

	private static int[] vox = new int[0];
	private static int openFrom;
	private static boolean[] wet = new boolean[0];
	private static int[] uniform = new int[0];
	static boolean airShortcut = true;
	static boolean paletteSheets = !"false".equalsIgnoreCase(System.getProperty("afterburner.lod.paletteSheets"));
	private static byte @Nullable [] skyBytes, blockBytes;
	private static int skyOne, blockOne;
	private static final int[] indices = new int[4096];
	private static int[] paletteCells = new int[64];
	private static int at(int y, int c) {
		return (y >> 4) * 4096 + (c << 4) + (y & 15);
	}

	private static boolean isOpen(int v) {
		return v >= openFrom && v < 256;
	}

	private static final int[] lowestOpen = new int[256];
	private static final byte[] skyAbove = new byte[256];
	private static final int[] surfaces = new int[256];

	LodSheet toSheet() {
		int height = world.height;
		int sections = blocks.length;
		int voxels = sections * 4096;
		if (vox.length < voxels) vox = new int[voxels];
		openFrom = world.skyLight ? 16 : 0;
		if (uniform.length < sections) {
			uniform = new int[sections];
			wet = new boolean[sections];
		}
		boolean skyDim = world.skyLight;
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState last = null;
		int lastCell = 0;
		java.util.Arrays.fill(surfaces, 0);
		for (int s = 0; s < sections; s++) {
			PalettedContainer<BlockState> states = blocks[s];
			DataLayer skyLayer = skyDim ? sky[s] : null;
			DataLayer blockLayer = blockLight[s];
			boolean fullSky = skyLayer == FULL_SKY;
			if (skyDim && skyLayer == null) fullSky = skyFromAbove(s);
			uniform[s] = -1;
			wet[s] = false;
			if (airShortcut && states == null && blockLayer == null && (!skyDim || fullSky)) {
				int from = s * 4096, to = from + 4096;
				int cell = LodSheet.air(skyDim ? 15 : 0, 0);
				java.util.Arrays.fill(vox, from, to, cell);
				uniform[s] = cell;
				continue;
			}
			if (paletteSheets && states != null && walkPalette(s, states, skyLayer, blockLayer, skyDim, height)) continue;
			boolean water = false;
			for (int ly = 0; ly < 16; ly++) {
				int y = s * 16 + ly;
				if (y >= height) break;
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						int i = s * 4096 + ((z << 4 | x) << 4) + ly;
						BlockState state = states == null ? air : states.get(x, ly, z);
						if (state != last) {
							last = state;
							lastCell = world.cell(state);
						}
						if (lastCell == 0) {
							int skyLight = !skyDim ? 0 : skyLayer != null ? skyLayer.get(x, ly, z) : skyAbove[z * 16 + x];
							int block = blockLayer != null ? blockLayer.get(x, ly, z) : 0;
							int v = LodSheet.air(skyLight, block);
							vox[i] = v;
							if (v < openFrom) surfaces[z * 16 + x] = y + 1;
						} else {
							water |= (byte) lastCell == LodKinds.WATER;
							vox[i] = lastCell;
							surfaces[z * 16 + x] = y + 1;
						}
					}
				}
			}
			wet[s] = water;
		}
		LodSheet west = world.get(0, cx - 1, cz), east = world.get(0, cx + 1, cz);
		LodSheet north = world.get(0, cx, cz - 1), south = world.get(0, cx, cz + 1);
		findLowestOpen(height);
		LodSheet sheet = new LodSheet();
		int unlitColumns = 0;
		long[] runs = new long[64];
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int surface = surfaces[z * 16 + x];
				int closed = closedBelow(x, z, height, surface, west, east, north, south);
				int count = 0;
				int runWhat = -1, runTop = 0;
				int c = z * 16 + x;
				for (int y = 0; y < height; ) {
					int what, next;
					int u = (y & 15) == 0 ? uniform[y >> 4] : -1;
					if (u >= 0) {
						what = u;
						next = Math.min(height, y + 16);
					} else if ((y & 15) == 0 && y + 16 <= closed && !wet[y >> 4]) {
						what = LodSheet.HIDDEN << 8;
						next = y + 16;
					} else {
						int v = vox[at(y, c)];
						if (v < 256) {
							what = v < openFrom ? LodSheet.HIDDEN << 8 : v;
						} else {
							what = (byte) v != LodKinds.WATER && (y < closed || !touchesOpen(x, y, z, height, surface, west, east, north, south))
									? LodSheet.HIDDEN << 8 : v & ~0xFF;
						}
						next = y + 1;
					}
					if (what != runWhat) {
						if (runWhat >= 0) {
							if (count == runs.length) runs = java.util.Arrays.copyOf(runs, count * 2);
							runs[count++] = LodSheet.run(runWhat, y);
						}
						runWhat = what;
					}
					runTop = next;
					y = next;
				}
				if (count == runs.length) runs = java.util.Arrays.copyOf(runs, count * 2);
				runs[count++] = LodSheet.run(runWhat, runTop);
				sheet.columns[z * 16 + x] = java.util.Arrays.copyOf(runs, count);
				if (skyDim && LodSheet.state(runWhat) == LodSheet.HIDDEN) unlitColumns++;
				Identifier biome = biomes[(z >> 2) * 4 + (x >> 2)];
				sheet.biomes[z * 16 + x] = world.biomeId(biome);
			}
		}
		sheet.unlit = skyDim && unlitColumns >= 16;
		return sheet;
	}

	@SuppressWarnings("unchecked")
	private boolean walkPalette(int s, PalettedContainer<BlockState> states, @Nullable DataLayer skyLayer,
			@Nullable DataLayer blockLayer, boolean skyDim, int height) {
		if (!View.OK) return false;
		BitStorage storage;
		Palette<BlockState> palette;
		try {
			storage = (BitStorage) View.STORAGE.invokeExact(states);
			palette = (Palette<BlockState>) View.PALETTE.invokeExact(states);
		} catch (Throwable t) {
			return false;
		}
		int size = palette.getSize();
		if (size > 1024 || storage.getSize() != 4096) return false;
		skyBytes = skyDim && skyLayer != null && !skyLayer.isDefinitelyHomogenous() ? skyLayer.getData() : null;
		skyOne = skyDim && skyLayer != null && skyBytes == null ? skyLayer.get(0, 0, 0) : 0;
		blockBytes = blockLayer != null && !blockLayer.isDefinitelyHomogenous() ? blockLayer.getData() : null;
		blockOne = blockLayer != null && blockBytes == null ? blockLayer.get(0, 0, 0) : 0;
		int base = s * 4096;
		int layers = Math.min(height, s * 16 + 16) - s * 16;
		if (size == 1 || storage.getBits() == 0) {
			int cell = world.cell(palette.valueFor(0));
			byte kind = (byte) cell;
			if (kind != LodKinds.EMPTY) {
				wet[s] = kind == LodKinds.WATER;
				int to = base + 4096;
				java.util.Arrays.fill(vox, base, to, cell);
				java.util.Arrays.fill(surfaces, s * 16 + layers);
				return true;
			}
			for (int ly = 0; ly < layers; ly++) {
				int y = s * 16 + ly;
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						empty(base + ((z << 4 | x) << 4) + ly, x, y, z, ly, skyLayer != null, blockLayer != null, skyDim);
					}
				}
			}
			return true;
		}
		storage.unpack(indices);
		if (paletteCells.length < size) paletteCells = new int[Math.max(size, paletteCells.length * 2)];
		java.util.Arrays.fill(paletteCells, 0, size, -1);
		int[] pc = paletteCells;
		boolean water = false;
		for (int ly = 0; ly < layers; ly++) {
			int y = s * 16 + ly;
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					int i = base + ((z << 4 | x) << 4) + ly;
					int p = indices[(ly << 8) + (z << 4) + x];
					int cell = pc[p];
					if (cell < 0) {
						pc[p] = cell = world.cell(palette.valueFor(p));
						water |= (byte) cell == LodKinds.WATER;
					}
					if (cell == 0) {
						empty(i, x, y, z, ly, skyLayer != null, blockLayer != null, skyDim);
					} else {
						vox[i] = cell;
						surfaces[z * 16 + x] = y + 1;
					}
				}
			}
		}
		wet[s] = water;
		return true;
	}

	private static void empty(int i, int x, int y, int z, int ly, boolean hasSky, boolean hasBlock, boolean skyDim) {
		int n = ly << 8 | z << 4 | x;
		int skyLight = !skyDim ? 0 : hasSky ? (skyBytes != null ? skyBytes[n >> 1] >> ((n & 1) << 2) & 15 : skyOne) : skyAbove[z * 16 + x];
		int block = hasBlock ? (blockBytes != null ? blockBytes[n >> 1] >> ((n & 1) << 2) & 15 : blockOne) : 0;
		int v = LodSheet.air(skyLight, block);
		vox[i] = v;
		if (v < openFrom) surfaces[z * 16 + x] = y + 1;
	}

	private static final class View {
		static final boolean OK;
		static final java.lang.invoke.MethodHandle STORAGE, PALETTE;

		static {
			java.lang.invoke.MethodHandle storage = null, palette = null;
			try {
				java.lang.invoke.MethodHandles.Lookup lookup = java.lang.invoke.MethodHandles.privateLookupIn(PalettedContainer.class, java.lang.invoke.MethodHandles.lookup());
				Class<?> data = Class.forName("net.minecraft.world.level.chunk.PalettedContainer$Data", false, PalettedContainer.class.getClassLoader());
				java.lang.invoke.MethodHandle get = lookup.findGetter(PalettedContainer.class, "data", data);
				java.lang.invoke.MethodHandles.Lookup dataLookup = java.lang.invoke.MethodHandles.privateLookupIn(data, java.lang.invoke.MethodHandles.lookup());
				storage = java.lang.invoke.MethodHandles.filterArguments(
						dataLookup.findVirtual(data, "storage", java.lang.invoke.MethodType.methodType(BitStorage.class)), 0, get)
						.asType(java.lang.invoke.MethodType.methodType(BitStorage.class, PalettedContainer.class));
				palette = java.lang.invoke.MethodHandles.filterArguments(
						dataLookup.findVirtual(data, "palette", java.lang.invoke.MethodType.methodType(Palette.class)), 0, get)
						.asType(java.lang.invoke.MethodType.methodType(Palette.class, PalettedContainer.class));
			} catch (Throwable t) {
				storage = palette = null;
			}
			STORAGE = storage;
			PALETTE = palette;
			OK = storage != null;
		}
	}

	private static void findLowestOpen(int height) {
		for (int c = 0; c < 256; c++) {
			int y = 0;
			while (y < height && !isOpen(vox[at(y, c)])) y++;
			lowestOpen[c] = y;
		}
	}

	private static int closedBelow(int x, int z, int height, int surface,
			@Nullable LodSheet west, @Nullable LodSheet east, @Nullable LodSheet north, @Nullable LodSheet south) {
		int c = z * 16 + x;
		int closed = Math.min(height - 1, lowestOpen[c] - 1);
		closed = Math.min(closed, x > 0 ? lowestOpen[c - 1] : lowestOpenOutside(west, 15, z, surface));
		closed = Math.min(closed, x < 15 ? lowestOpen[c + 1] : lowestOpenOutside(east, 0, z, surface));
		closed = Math.min(closed, z > 0 ? lowestOpen[c - 16] : lowestOpenOutside(north, x, 15, surface));
		return Math.min(closed, z < 15 ? lowestOpen[c + 16] : lowestOpenOutside(south, x, 0, surface));
	}

	private static int lowestOpenOutside(@Nullable LodSheet neighbor, int x, int z, int surface) {
		long[] runs = neighbor == null ? null : neighbor.columns[z * 16 + x];
		if (runs == null) return Math.max(0, surface - 16);
		int bottom = 0;
		for (long r : runs) {
			int top = LodSheet.top(r);
			if (top > bottom && LodSheet.state(LodSheet.what(r)) == LodSheet.AIR) return bottom;
			bottom = Math.max(bottom, top);
		}
		return bottom;
	}

	private static boolean touchesOpen(int x, int y, int z, int height, int surface,
			@Nullable LodSheet west, @Nullable LodSheet east, @Nullable LodSheet north, @Nullable LodSheet south) {
		int c = z * 16 + x;
		if (y + 1 >= height || isOpen(vox[at(y + 1, c)])) return true;
		if (y > 0 && isOpen(vox[at(y - 1, c)])) return true;
		if (x > 0 ? isOpen(vox[at(y, c - 1)]) : outsideOpen(west, 15, z, y, surface)) return true;
		if (x < 15 ? isOpen(vox[at(y, c + 1)]) : outsideOpen(east, 0, z, y, surface)) return true;
		if (z > 0 ? isOpen(vox[at(y, c - 16)]) : outsideOpen(north, x, 15, y, surface)) return true;
		return z < 15 ? isOpen(vox[at(y, c + 16)]) : outsideOpen(south, x, 0, y, surface);
	}

	private static boolean outsideOpen(@Nullable LodSheet neighbor, int x, int z, int y, int surface) {
		if (neighbor == null) return y >= surface - 16;
		long[] runs = neighbor.columns[z * 16 + x];
		if (runs == null) return y >= surface - 16;
		for (long r : runs) {
			if (y < LodSheet.top(r)) {
				int what = LodSheet.what(r);
				return LodSheet.state(what) == LodSheet.AIR;
			}
		}
		return true;
	}

	private boolean skyFromAbove(int s) {
		DataLayer layer = null;
		for (int up = s + 1; up < sky.length && layer == null; up++) layer = sky[up];
		boolean full = true;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int light = layer == null ? 15 : layer.get(x, 0, z);
				skyAbove[z * 16 + x] = (byte) light;
				full &= light == 15;
			}
		}
		return full;
	}
}
