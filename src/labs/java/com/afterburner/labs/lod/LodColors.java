package com.afterburner.labs.lod;

import com.afterburner.client.texture.FreeablePixels;
import com.afterburner.client.texture.SpritePixels;
import com.afterburner.labs.mixin.lod.SpriteContentsAccessor;
import com.afterburner.labs.mixin.lod.TextureAtlasAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class LodColors {
	record Textures(BlockStateModelSet models, Reference2IntOpenHashMap<TextureAtlasSprite> sprites, int water, int lava, BlockColors blockColors) {
	}

	private static volatile @Nullable Textures textures;
	private static @Nullable BlockStateModelSet seen;

	static boolean refresh(Minecraft mc) {
		BlockStateModelSet models = mc.getModelManager().getBlockStateModelSet();
		if (models == seen) return false;
		boolean reload = seen != null;
		seen = models;
		try {
			TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
			Map<Identifier, TextureAtlasSprite> byName = ((TextureAtlasAccessor) atlas).afterburner$texturesByName();
			Reference2IntOpenHashMap<TextureAtlasSprite> sprites = new Reference2IntOpenHashMap<>(byName.size() * 2);
			sprites.defaultReturnValue(0);
			for (TextureAtlasSprite sprite : byName.values()) sprites.put(sprite, average(sprite.contents()));
			int water = average(atlas.getSprite(Identifier.withDefaultNamespace("block/water_still")).contents());
			int lava = average(atlas.getSprite(Identifier.withDefaultNamespace("block/lava_still")).contents());
			textures = new Textures(models, sprites, water, lava, mc.getBlockColors());
		} catch (RuntimeException e) {
			textures = null;
		}
		return reload;
	}

	static @Nullable Textures textures() {
		return textures;
	}

	private static int average(SpriteContents contents) {
		try {
			if (contents instanceof FreeablePixels freeable) return freeable.afterburner$average();
			return SpritePixels.average(((SpriteContentsAccessor) contents).afterburner$originalImage(), contents.width(), contents.height());
		} catch (RuntimeException e) {
			return 0;
		}
	}

	private @Nullable Textures using;
	private @Nullable LodWorld forWorld;
	private int[] faceTable = new int[64 * 13];
	private boolean[] faceKnown = new boolean[64];
	private final Long2IntOpenHashMap tints = new Long2IntOpenHashMap();
	{
		tints.defaultReturnValue(-1);
	}
	private long lastKey = -1L;
	private int lastTint;
	private final SingleThreadedRandomSource random = new SingleThreadedRandomSource(42L);
	private final List<BlockStateModelPart> parts = new ArrayList<>();
	private final TintGetter getter = new TintGetter();

	boolean begin(LodWorld world) {
		Textures now = textures;
		if (now == null) return false;
		if (now != using || world != forWorld) {
			using = now;
			forWorld = world;
			java.util.Arrays.fill(faceKnown, false);
			tints.clear();
			lastKey = -1L;
		}
		return true;
	}

	int color(LodWorld world, int id, int biome, int face) {
		Textures t = using;
		byte kind = world.kind(id);
		if (kind == LodKinds.WATER) return tinted(0, t.water & 0xFFFFFF, tint(world, id, biome, -2));
		if (kind == LodKinds.LAVA) return t.lava & 0xFFFFFF;
		if (id >= faceKnown.length) {
			int n = Math.max(id + 1, faceKnown.length * 2);
			faceKnown = java.util.Arrays.copyOf(faceKnown, n);
			faceTable = java.util.Arrays.copyOf(faceTable, n * 13);
		}
		int o = id * 13;
		if (!faceKnown[id]) {
			faceKnown[id] = true;
			System.arraycopy(faces(world.state(id), t), 0, faceTable, o, 13);
		}
		int base = faceTable[o + face], part = faceTable[o + 6 + face];
		if (part == 0) return base;
		return tinted(base, part, tint(world, id, biome, faceTable[o + 12]));
	}

	private static int tinted(int base, int part, int tint) {
		int r = (base >> 16 & 255) + (part >> 16 & 255) * (tint >> 16 & 255) / 255;
		int g = (base >> 8 & 255) + (part >> 8 & 255) * (tint >> 8 & 255) / 255;
		int b = (base & 255) + (part & 255) * (tint & 255) / 255;
		return Math.min(r, 255) << 16 | Math.min(g, 255) << 8 | Math.min(b, 255);
	}

	private int tint(LodWorld world, int id, int biome, int layer) {
		long key = (long) id << 32 | biome & 0xFFFFFFFFL;
		if (key == lastKey) return lastTint;
		int tint = tints.get(key);
		if (tint >= 0) return remember(key, tint);
		tint = 0xFFFFFF;
		Biome b = world.biome(biome);
		if (b != null) {
			try {
				if (layer == -2) {
					tint = b.getWaterColor();
				} else if (layer >= 0) {
					BlockState state = world.state(id);
					BlockTintSource source = using.blockColors().getTintSource(state, layer);
					getter.biome = b;
					if (source != null) tint = source.colorInWorld(state, getter, BlockPos.ZERO);
				}
			} catch (RuntimeException e) {
				tint = 0xFFFFFF;
			}
		}
		tint &= 0xFFFFFF;
		tints.put(key, tint);
		return remember(key, tint);
	}

	private int remember(long key, int tint) {
		lastKey = key;
		lastTint = tint;
		return tint;
	}

	private int[] faces(BlockState state, Textures t) {
		int[] out = new int[13];
		out[12] = -1;
		parts.clear();
		try {
			random.setSeed(42L);
			t.models().get(state).collectParts(random, parts);
		} catch (RuntimeException e) {
			parts.clear();
		}
		float[] all = new float[7];
		float[][] sides = new float[6][7];
		for (BlockStateModelPart part : parts) {
			for (Direction d : Direction.values()) {
				for (BakedQuad q : part.getQuads(d)) add(sides[d.ordinal()], all, q, t, out);
			}
			for (BakedQuad q : part.getQuads(null)) add(sides[q.direction().ordinal()], all, q, t, out);
		}
		int fallback = 0;
		if (all[6] == 0) fallback = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
		for (int f = 0; f < 6; f++) {
			float[] s = sides[f][6] > 0 ? sides[f] : all;
			if (s[6] == 0) {
				out[f] = fallback;
				continue;
			}
			out[f] = rgb(s[0] / s[6], s[1] / s[6], s[2] / s[6]);
			out[6 + f] = rgb(s[3] / s[6], s[4] / s[6], s[5] / s[6]);
		}
		return out;
	}

	private static void add(float[] side, float[] all, BakedQuad q, Textures t, int[] out) {
		BakedQuad.MaterialInfo info = q.materialInfo();
		int c = t.sprites().getInt(info.sprite());
		float a = (c >>> 24) / 255.0F;
		if (a == 0) return;
		int at = info.tintIndex() >= 0 ? 3 : 0;
		if (info.tintIndex() >= 0 && out[12] < 0) out[12] = info.tintIndex();
		put(side, at, c, a);
		put(all, at, c, a);
	}

	private static void put(float[] s, int at, int c, float a) {
		s[at] += (c >> 16 & 255) * a;
		s[at + 1] += (c >> 8 & 255) * a;
		s[at + 2] += (c & 255) * a;
		s[6] += a;
	}

	private static int rgb(float r, float g, float b) {
		return Math.min(255, Math.round(r)) << 16 | Math.min(255, Math.round(g)) << 8 | Math.min(255, Math.round(b));
	}

	private static final class TintGetter implements BlockAndTintGetter {
		@Nullable Biome biome;

		@Override
		public CardinalLighting cardinalLighting() {
			return CardinalLighting.DEFAULT;
		}

		@Override
		public LevelLightEngine getLightEngine() {
			return LevelLightEngine.EMPTY;
		}

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver color) {
			return biome == null ? -1 : color.getColor(biome, pos.getX(), pos.getZ());
		}

		@Override
		public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return Blocks.AIR.defaultBlockState();
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return Fluids.EMPTY.defaultFluidState();
		}

		@Override
		public int getHeight() {
			return 0;
		}

		@Override
		public int getMinY() {
			return 0;
		}
	}
}
