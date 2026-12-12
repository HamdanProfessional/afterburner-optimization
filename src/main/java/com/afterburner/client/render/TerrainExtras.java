package com.afterburner.client.render;

import com.afterburner.Features;
import com.afterburner.client.mixin.render.BufferBuilderAccessor;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Map;

public final class TerrainExtras {
	public static final boolean ENABLED = Features.CHUNK_BATCHING.enabled();
	public static final int FLUID = 1 << 16;
	public static final int EMISSION_SHIFT = 17;
	private static final int[] NO_RUNS = new int[0];

	private static volatile int @Nullable [] ids;
	private static volatile boolean wide, separateAo, unshaded;
	private static volatile boolean used;
	private static volatile @Nullable Sprites sprites;
	private static @Nullable Collection<TextureAtlasSprite> atlasSprites;
	private static int atlasWidth, atlasHeight;

	private TerrainExtras() {
	}

	public static boolean active() {
		return ids != null;
	}

	public static boolean wide() {
		return wide;
	}

	public static boolean separateAo() {
		return separateAo;
	}

	public static boolean unshaded() {
		return unshaded;
	}

	public static boolean used() {
		return used;
	}

	public static void use(int @Nullable [] table) {
		use(table, false, false, false);
	}

	public static void use(int @Nullable [] table, boolean wide, boolean separateAo, boolean unshaded) {
		if (table == null) wide = separateAo = unshaded = false;
		if (!ENABLED || table == ids && wide == TerrainExtras.wide && separateAo == TerrainExtras.separateAo && unshaded == TerrainExtras.unshaded) return;
		if (table != null) used = true;
		TerrainExtras.wide = wide;
		TerrainExtras.separateAo = separateAo;
		TerrainExtras.unshaded = unshaded;
		ids = table;
		Minecraft.getInstance().levelExtractor.allChanged();
	}

	public static final class Recorder {
		private final int[] table;
		private final boolean emission;
		private final int[][] runs = new int[ChunkSectionLayer.values().length][];
		private final int[] size = new int[runs.length];
		private int current;
		private @Nullable BlockState lastState;
		private int lastValue;
		private @Nullable Map<ChunkSectionLayer, BufferBuilder> layers;
		private @Nullable BlockState fluidOf;

		private Recorder(int[] table, boolean emission) {
			this.table = table;
			this.emission = emission;
		}

		public static @Nullable Recorder start() {
			int[] table = ids;
			return table == null ? null : new Recorder(table, wide);
		}

		public void block(Map<ChunkSectionLayer, BufferBuilder> layers, BlockState state) {
			this.layers = layers;
			if (state != lastState) {
				lastState = state;
				int at = Block.BLOCK_STATE_REGISTRY.getId(state);
				lastValue = (at >= 0 && at < table.length ? table[at] : 0) | emission(state);
			}
			change(layers, lastValue);
		}

		public void fluid(BlockState block, FluidState fluid) {
			Map<ChunkSectionLayer, BufferBuilder> started = layers;
			if (started == null) return;
			fluid(started, fluid);
			fluidOf = block;
		}

		public void afterFluid() {
			BlockState block = fluidOf;
			if (block == null) return;
			fluidOf = null;
			block(layers, block);
		}

		public void fluid(Map<ChunkSectionLayer, BufferBuilder> layers, FluidState fluid) {
			BlockState state = fluid.createLegacyBlock();
			int at = Block.BLOCK_STATE_REGISTRY.getId(state);
			change(layers, (at >= 0 && at < table.length ? table[at] : 0) | FLUID | emission(state));
		}

		private int emission(BlockState state) {
			return emission ? state.getLightEmission() << EMISSION_SHIFT : 0;
		}

		private void change(Map<ChunkSectionLayer, BufferBuilder> layers, int value) {
			if (value == current) return;
			for (Map.Entry<ChunkSectionLayer, BufferBuilder> e : layers.entrySet()) {
				int layer = e.getKey().ordinal();
				int n = ((BufferBuilderAccessor) e.getValue()).afterburner$vertices();
				if (size[layer] == 0 && n > 0) add(layer, 0, current);
				add(layer, n, value);
			}
			current = value;
		}

		private void add(int layer, int start, int value) {
			int[] r = runs[layer];
			int s = size[layer];
			if (s > 0 && r[s - 1] == value) return;
			if (s > 0 && r[s - 2] == start) {
				r[s - 1] = value;
				if (s > 2 && r[s - 3] == value) size[layer] -= 2;
				return;
			}
			if (r == null) runs[layer] = r = new int[16];
			else if (s == r.length) runs[layer] = r = Arrays.copyOf(r, s * 2);
			r[s] = start;
			r[s + 1] = value;
			size[layer] = s + 2;
		}

		public int @Nullable [] @Nullable [] finish(Map<ChunkSectionLayer, MeshData> built) {
			int[][] out = new int[runs.length][];
			for (ChunkSectionLayer layer : built.keySet()) {
				int l = layer.ordinal();
				if (size[l] == 0) add(l, 0, current);
				out[l] = size[l] == 0 ? NO_RUNS : Arrays.copyOf(runs[l], size[l]);
			}
			return out;
		}
	}

	public static int[] moveRuns(int[] runs, int[] moved) {
		int quads = moved.length;
		int[] values = new int[quads];
		int run = 0, value = 0;
		for (int q = 0; q < quads; q++) {
			while (run < runs.length && runs[run] <= q * 4) {
				value = runs[run + 1];
				run += 2;
			}
			values[moved[q]] = value;
		}
		int[] out = new int[16];
		int n = 0;
		for (int q = 0; q < quads; q++) {
			if (n > 0 && out[n - 1] == values[q]) continue;
			if (n == out.length) out = Arrays.copyOf(out, n * 2);
			out[n] = q * 4;
			out[n + 1] = values[q];
			n += 2;
		}
		return Arrays.copyOf(out, n);
	}

	public interface Holder {
		int @Nullable [] @Nullable [] afterburner$blockRuns();

		void afterburner$setBlockRuns(int @Nullable [] @Nullable [] runs);
	}

	public static synchronized void atlasUploaded(Collection<TextureAtlasSprite> all, int width, int height) {
		atlasSprites = all;
		atlasWidth = width;
		atlasHeight = height;
		sprites = null;
	}

	public static boolean spriteCenter(float u, float v, float[] out) {
		Sprites s = sprites;
		if (s == null) s = makeSprites();
		if (s == null) return false;
		int i = s.find(u, v);
		if (i < 0) return false;
		out[0] = (s.rects[i * 4] + s.rects[i * 4 + 2]) * 0.5F;
		out[1] = (s.rects[i * 4 + 1] + s.rects[i * 4 + 3]) * 0.5F;
		return true;
	}

	private static synchronized @Nullable Sprites makeSprites() {
		if (sprites == null && atlasSprites != null && atlasWidth > 0 && atlasHeight > 0) sprites = new Sprites(atlasSprites, atlasWidth, atlasHeight);
		return sprites;
	}

	private static final class Sprites {
		final float[] rects;
		final int width, height, shift, cellsX, cellsY;
		final int[] start, items;

		Sprites(Collection<TextureAtlasSprite> all, int width, int height) {
			this.width = width;
			this.height = height;
			int shift = 0;
			while ((long) ((width - 1 >> shift) + 1) * ((height - 1 >> shift) + 1) > 1 << 18) shift++;
			this.shift = shift;
			cellsX = (width - 1 >> shift) + 1;
			cellsY = (height - 1 >> shift) + 1;
			TextureAtlasSprite[] list = all.toArray(new TextureAtlasSprite[0]);
			rects = new float[list.length * 4];
			int[] cellRange = new int[list.length * 4];
			int[] count = new int[cellsX * cellsY + 1];
			for (int i = 0; i < list.length; i++) {
				TextureAtlasSprite sprite = list[i];
				rects[i * 4] = sprite.getU0();
				rects[i * 4 + 1] = sprite.getV0();
				rects[i * 4 + 2] = sprite.getU1();
				rects[i * 4 + 3] = sprite.getV1();
				int x0 = Math.max(0, Math.round(sprite.getU0() * width) >> shift), x1 = Math.min(cellsX - 1, Math.round(sprite.getU1() * width) - 1 >> shift);
				int y0 = Math.max(0, Math.round(sprite.getV0() * height) >> shift), y1 = Math.min(cellsY - 1, Math.round(sprite.getV1() * height) - 1 >> shift);
				cellRange[i * 4] = x0;
				cellRange[i * 4 + 1] = y0;
				cellRange[i * 4 + 2] = x1;
				cellRange[i * 4 + 3] = y1;
				for (int cy = y0; cy <= y1; cy++) {
					for (int cx = x0; cx <= x1; cx++) count[cy * cellsX + cx + 1]++;
				}
			}
			for (int c = 1; c < count.length; c++) count[c] += count[c - 1];
			start = count.clone();
			items = new int[count[count.length - 1]];
			int[] fill = Arrays.copyOf(count, count.length - 1);
			for (int i = 0; i < list.length; i++) {
				for (int cy = cellRange[i * 4 + 1]; cy <= cellRange[i * 4 + 3]; cy++) {
					for (int cx = cellRange[i * 4]; cx <= cellRange[i * 4 + 2]; cx++) items[fill[cy * cellsX + cx]++] = i;
				}
			}
		}

		int find(float u, float v) {
			if (!(u >= 0 && u < 1 && v >= 0 && v < 1)) return -1;
			int cx = Math.min(cellsX - 1, (int) (u * width) >> shift), cy = Math.min(cellsY - 1, (int) (v * height) >> shift);
			int c = cy * cellsX + cx;
			for (int k = start[c]; k < start[c + 1]; k++) {
				int i = items[k];
				if (u >= rects[i * 4] && u < rects[i * 4 + 2] && v >= rects[i * 4 + 1] && v < rects[i * 4 + 3]) return i;
			}
			return -1;
		}
	}
}
