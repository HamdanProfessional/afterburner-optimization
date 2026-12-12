package com.afterburner.client.render;

import com.afterburner.Features;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public final class AnimatedSprites {
	public static final boolean ENABLED = Features.VISIBLE_ANIMATIONS.enabled();
	private static final int GRACE = 10;
	public static final SpriteContents[] UNKNOWN = new SpriteContents[0];

	public static long updates, redrawn, skipped;

	private static int tick;
	private static int allSeenAt = Integer.MIN_VALUE / 2;
	private static SpriteContents[] visible = new SpriteContents[0];
	private static boolean visibleUnknown;
	private static int listStamp;
	private static volatile @Nullable Lookup lookup;

	private AnimatedSprites() {
	}

	public static void beginTick() {
		tick++;
		updates++;
		collectVisible();
		if (visibleUnknown) allSeenAt = tick;
		for (SpriteContents contents : visible) seen(contents);
	}

	public static boolean skips(SpriteContents contents) {
		return tick - ((SeenSprite) contents).afterburner$seenAt() > GRACE && tick - allSeenAt > GRACE;
	}

	public static void seen(TextureAtlasSprite sprite) {
		seen(sprite.contents());
	}

	public static void seen(SpriteContents contents) {
		SeenSprite seen = (SeenSprite) contents;
		if (seen.afterburner$seenAt() != tick) seen.afterburner$see(tick);
	}

	private static void collectVisible() {
		int stamp = ++listStamp;
		boolean unknown = false;
		List<SpriteContents> found = new ArrayList<>();
		SpriteContents[] last = null;
		for (SectionRenderDispatcher.RenderSection section : Minecraft.getInstance().levelRenderer.getVisibleSections()) {
			SectionMesh mesh = section.getSectionMesh();
			if (!(mesh instanceof AnimatedMesh animated)) continue;
			SpriteContents[] used = animated.afterburner$animated();
			if (used == null || used == last) continue;
			last = used;
			if (used == UNKNOWN) {
				unknown = true;
				continue;
			}
			for (SpriteContents contents : used) {
				SeenSprite seen = (SeenSprite) contents;
				if (seen.afterburner$listed() != stamp) {
					seen.afterburner$list(stamp);
					found.add(contents);
				}
			}
		}
		visible = found.toArray(new SpriteContents[0]);
		visibleUnknown = unknown;
	}

	public static void seenQuads(List<BakedQuad> quads) {
		for (int i = 0, n = quads.size(); i < n; i++) seen(quads.get(i).sprite());
	}

	public static void seenParts(List<BlockModelPart> parts) {
		for (int i = 0, n = parts.size(); i < n; i++) {
			BlockModelPart part = parts.get(i);
			seenQuads(part.getQuads(null));
			for (Direction direction : Direction.values()) seenQuads(part.getQuads(direction));
		}
	}

	public static void atlasUploaded(Collection<TextureAtlasSprite> sprites, int width, int height) {
		List<TextureAtlasSprite> animated = new ArrayList<>();
		for (TextureAtlasSprite sprite : sprites) {
			if (sprite.contents().isAnimated()) animated.add(sprite);
		}
		lookup = animated.isEmpty() || width <= 0 || height <= 0 || animated.size() > Short.MAX_VALUE ? null : new Lookup(animated, width, height);
	}

	public static SpriteContents @Nullable [] scan(Collection<MeshData> meshes) {
		Lookup lookup = AnimatedSprites.lookup;
		if (lookup == null) return null;
		long[] found = null;
		for (MeshData mesh : meshes) {
			MeshData.DrawState state = mesh.drawState();
			VertexFormat format = state.format();
			if (!format.contains(VertexFormatElement.UV0) || state.mode() != VertexFormat.Mode.QUADS) return UNKNOWN;
			ByteBuffer vertices = mesh.vertexBuffer();
			int stride = format.getVertexSize(), quads = state.vertexCount() / 4;
			if (vertices.limit() < quads * 4 * stride) return UNKNOWN;
			for (int q = 0, a = format.getOffset(VertexFormatElement.UV0); q < quads; q++, a += 4 * stride) {
				int c = a + 2 * stride;
				int i = lookup.find((vertices.getFloat(a) + vertices.getFloat(c)) * 0.5F, (vertices.getFloat(a + 4) + vertices.getFloat(c + 4)) * 0.5F);
				if (i < 0) continue;
				if (found == null) found = new long[(lookup.sprites.length + 63) >> 6];
				found[i >> 6] |= 1L << i;
			}
		}
		if (found == null) return null;
		return lookup.shared.computeIfAbsent(new Bits(found), bits -> {
			List<SpriteContents> used = new ArrayList<>();
			for (int i = 0; i < lookup.sprites.length; i++) {
				if ((bits.bits[i >> 6] & 1L << i) != 0) used.add(lookup.sprites[i]);
			}
			return used.toArray(new SpriteContents[0]);
		});
	}

	private record Bits(long[] bits) {
		@Override
		public boolean equals(Object o) {
			return o instanceof Bits other && Arrays.equals(bits, other.bits);
		}

		@Override
		public int hashCode() {
			return Arrays.hashCode(bits);
		}
	}

	private static final class Lookup {
		final SpriteContents[] sprites;
		final float[] rects;
		final int width, height, shift, cellsX, cellsY;
		final short[] cells;
		final ConcurrentHashMap<Bits, SpriteContents[]> shared = new ConcurrentHashMap<>();

		Lookup(List<TextureAtlasSprite> animated, int width, int height) {
			this.width = width;
			this.height = height;
			int shift = 0;
			while ((long) ((width - 1 >> shift) + 1) * ((height - 1 >> shift) + 1) > 1 << 20) shift++;
			this.shift = shift;
			cellsX = (width - 1 >> shift) + 1;
			cellsY = (height - 1 >> shift) + 1;
			cells = new short[cellsX * cellsY];
			sprites = new SpriteContents[animated.size()];
			rects = new float[animated.size() * 4];
			for (int i = 0; i < sprites.length; i++) {
				TextureAtlasSprite sprite = animated.get(i);
				sprites[i] = sprite.contents();
				rects[i * 4] = sprite.getU0();
				rects[i * 4 + 1] = sprite.getV0();
				rects[i * 4 + 2] = sprite.getU1();
				rects[i * 4 + 3] = sprite.getV1();
				int x0 = Math.round(sprite.getU0() * width), x1 = Math.round(sprite.getU1() * width);
				int y0 = Math.round(sprite.getV0() * height), y1 = Math.round(sprite.getV1() * height);
				for (int cy = Math.max(0, y0 >> shift); cy <= Math.min(cellsY - 1, y1 - 1 >> shift); cy++) {
					for (int cx = Math.max(0, x0 >> shift); cx <= Math.min(cellsX - 1, x1 - 1 >> shift); cx++) {
						int cell = cy * cellsX + cx;
						cells[cell] = cells[cell] == 0 ? (short) (i + 1) : -1;
					}
				}
			}
		}

		int find(float u, float v) {
			if (!(u >= 0 && u < 1 && v >= 0 && v < 1)) return -1;
			int cx = Math.min(cellsX - 1, (int) (u * width) >> shift), cy = Math.min(cellsY - 1, (int) (v * height) >> shift);
			int c = cells[cy * cellsX + cx];
			if (c == 0) return -1;
			if (c > 0) return inside(c - 1, u, v) ? c - 1 : -1;
			for (int i = 0; i < sprites.length; i++) {
				if (inside(i, u, v)) return i;
			}
			return -1;
		}

		private boolean inside(int i, float u, float v) {
			return u >= rects[i * 4] && u < rects[i * 4 + 2] && v >= rects[i * 4 + 1] && v < rects[i * 4 + 3];
		}
	}
}
