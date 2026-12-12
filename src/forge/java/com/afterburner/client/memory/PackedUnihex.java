package com.afterburner.client.memory;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.nio.IntBuffer;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.providers.UnihexProvider;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

public final class PackedUnihex {
	private static final int PAGE_BITS = 8;
	private static final int PAGE_MASK = (1 << PAGE_BITS) - 1;
	private static final long PRESENT = 1L << 63;

	private final long[][] pages = new long[(Character.MAX_CODE_POINT + 1) >> PAGE_BITS][];
	private final byte[] pool;
	private int used;

	public PackedUnihex(int poolBytes) {
		pool = new byte[poolBytes];
	}

	public static int bytesFor(UnihexProvider.LineData rows) {
		return 16 * rowBytes(rows);
	}

	private static int rowBytes(UnihexProvider.LineData rows) {
		return Math.max(1, Math.min(4, (rows.bitWidth() + 7) >> 3));
	}

	public void add(int codepoint, UnihexProvider.LineData rows, int left, int right) {
		int bytes = rowBytes(rows);
		int offset = used;
		for (int i = 0; i < 16; i++) {
			int line = rows.line(i);
			for (int k = 0; k < bytes; k++) pool[used++] = (byte) (line >>> (24 - 8 * k));
		}
		long[] page = pages[codepoint >> PAGE_BITS];
		if (page == null) pages[codepoint >> PAGE_BITS] = page = new long[1 << PAGE_BITS];
		page[codepoint & PAGE_MASK] = PRESENT | (long) (right & 0xFF) << 48 | (long) (left & 0xFF) << 40 | (long) bytes << 32 | (offset & 0xFFFFFFFFL);
	}

	public @Nullable UnbakedGlyph glyph(int codepoint) {
		if (codepoint < 0 || codepoint > Character.MAX_CODE_POINT) return null;
		long[] page = pages[codepoint >> PAGE_BITS];
		if (page == null) return null;
		long entry = page[codepoint & PAGE_MASK];
		if (entry == 0) return null;
		return new Glyph(pool, (int) entry, (int) (entry >>> 32) & 7, (byte) (entry >>> 40), (byte) (entry >>> 48));
	}

	public boolean same(int codepoint, UnihexProvider.LineData rows, int left, int right) {
		if (!(glyph(codepoint) instanceof Glyph g) || g.left != left || g.right != right) return false;
		for (int i = 0; i < 16; i++) if (g.line(i) != rows.line(i)) return false;
		return g.getAdvance() == (right - left + 1) / 2 + 1;
	}

	public IntSet codepoints() {
		IntSet out = new IntOpenHashSet();
		for (int p = 0; p < pages.length; p++) {
			long[] page = pages[p];
			if (page == null) continue;
			for (int i = 0; i < page.length; i++) if (page[i] != 0) out.add(p << PAGE_BITS | i);
		}
		return out;
	}

	private record Glyph(byte[] pool, int offset, int rowBytes, int left, int right) implements UnbakedGlyph, GlyphInfo {
		int width() {
			return right - left + 1;
		}

		int line(int index) {
			int p = offset + index * rowBytes, v = 0;
			for (int k = 0; k < rowBytes; k++) v |= (pool[p + k] & 0xFF) << (24 - 8 * k);
			return v;
		}

		@Override
		public GlyphInfo info() {
			return this;
		}

		@Override
		public float getAdvance() {
			return width() / 2 + 1;
		}

		@Override
		public float getShadowOffset() {
			return 0.5F;
		}

		@Override
		public float getBoldOffset() {
			return 0.5F;
		}

		@Override
		public BakedGlyph bake(UnbakedGlyph.Stitcher stitcher) {
			return stitcher.stitch(this, new GlyphBitmap() {
				@Override
				public float getOversample() {
					return 2.0F;
				}

				@Override
				public int getPixelWidth() {
					return width();
				}

				@Override
				public int getPixelHeight() {
					return 16;
				}

				@Override
				public void upload(int x, int y, GpuTexture texture) {
					IntBuffer pixels = MemoryUtil.memAllocInt(width() * 16);
					int startBit = 31 - left, endBit = 31 - right;
					for (int row = 0; row < 16; row++) {
						int line = line(row);
						for (int bit = startBit; bit >= endBit; bit--) pixels.put(bit < 32 && bit >= 0 && (line >> bit & 1) != 0 ? -1 : 0);
					}
					pixels.rewind();
					RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, MemoryUtil.memByteBuffer(pixels), NativeImage.Format.RGBA, 0, 0, x, y, width(), 16);
					MemoryUtil.memFree(pixels);
				}

				@Override
				public boolean isColored() {
					return true;
				}
			});
		}
	}
}
