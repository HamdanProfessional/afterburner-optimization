package com.afterburner.client.texture;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.mixin.render.SpriteImagesAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.FrameBufferAttachment;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class CompressedAtlas {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	private static final int DXT5 = 0x83F3;
	private static final int TEXTURE_2D = 3553;
	private static final int PIXEL_UNPACK_BUFFER = 35052;
	private static final int RGBA8 = 32856;
	private static final int RGBA = 6408;
	private static final int UNSIGNED_BYTE = 5121;

	public static final int MIN_SPRITE = Integer.getInteger("afterburner.compressedAtlasMinSprite", 128);
	private static final long MAX_COMPOSITE = 24L << 20;
	private static final @Nullable String DUMP = System.getProperty("afterburner.dumpCompressedAtlas");
	private static final int DUMP_CROP = Integer.getInteger("afterburner.dumpCompressedAtlasCrop", 2048);

	private static boolean reportedSupport;
	private static @Nullable AtlasPlan pending;
	private static boolean armed, allocFailed;
	private static final List<int[]> allocated = new ArrayList<>();
	private static @Nullable Active active;

	private CompressedAtlas() {
	}

	private static final class Active {
		final Object owner;
		final AtlasPlan plan;
		final int textureId;
		final List<Anim> anims = new ArrayList<>();
		final int[][] composite;
		boolean broken;
		int checks;

		Active(Object owner, AtlasPlan plan, int textureId) {
			this.owner = owner;
			this.plan = plan;
			this.textureId = textureId;
			this.composite = new int[plan.levels()][];
		}
	}

	private static final class Anim {
		final Entry entry;
		final SpriteContents.AnimationState state;
		final AtlasFrames frames;
		final int[] unique;
		final ByteBuffer[] blocks;
		final int[][][] quads;

		Anim(Entry entry, SpriteContents.AnimationState state, AtlasFrames frames, int[] unique, int levels) {
			this.entry = entry;
			this.state = state;
			this.frames = frames;
			this.unique = unique;
			this.blocks = new ByteBuffer[levels];
			this.quads = new int[levels][][];
		}

		int slot(int frame) {
			for (int i = 0; i < unique.length; i++) {
				if (unique[i] == frame) return i;
			}
			return -1;
		}
	}

	private record Entry(AtlasPlan.Sprite place, SpriteContents contents, NativeImage[] images, int rowSize) {
	}

	public static void begin(SpriteLoader.Preparations preparations) {
		reset();
		if (MixinFailures.failed(Features.COMPRESSED_ATLAS) || !Features.COMPRESSED_ATLAS.active()) return;
		String reason = decide(preparations);
		if (reason != null && !reason.isEmpty()) LOGGER.info("Compressed block atlas: not used, {}", reason);
	}

	private static @Nullable String decide(SpriteLoader.Preparations prep) {
		String support = support();
		if (support != null) return support;
		int width = prep.width(), height = prep.height(), mip = prep.mipLevel();
		List<AtlasPlan.Sprite> places = new ArrayList<>();
		for (TextureAtlasSprite sprite : prep.regions().values()) {
			int paddingU = Math.round(sprite.getU0() * width) - sprite.getX();
			int paddingV = Math.round(sprite.getV0() * height) - sprite.getY();
			if (paddingU != paddingV) return "a sprite's padding differs across and down";
			SpriteContents contents = sprite.contents();
			NativeImage[] images = ((SpriteImagesAccessor) (Object) contents).afterburner$images();
			if (images.length != mip + 1) return "a sprite has " + images.length + " mip levels, not " + (mip + 1);
			for (NativeImage image : images) {
				if (image.format() != NativeImage.Format.RGBA) return "a sprite is not RGBA";
			}
			places.add(new AtlasPlan.Sprite(sprite.getX(), sprite.getY(), contents.width(), contents.height(), paddingU));
		}
		AtlasPlan.Result result = AtlasPlan.make(width, height, mip, places, MIN_SPRITE, MAX_COMPOSITE);
		if (result.plan() == null) return result.reason();
		pending = result.plan();
		LOGGER.info("Compressed block atlas: {}x{} atlas with {} sprites, median size at least {}; levels {}", width, height, places.size(), MIN_SPRITE,
				java.util.Arrays.toString(result.plan().modes));
		return null;
	}

	private static @Nullable String support() {
		String missing = null;
		try {
			if (!GL.getCapabilities().GL_EXT_texture_compression_s3tc) missing = "the graphics driver has no GL_EXT_texture_compression_s3tc";
		} catch (IllegalStateException | NullPointerException e) {
			missing = "the game is not drawing with OpenGL";
		}
		if (missing != null && reportedSupport) return "";
		reportedSupport |= missing != null;
		return missing;
	}

	private static void reset() {
		pending = null;
		armed = false;
		allocFailed = false;
		allocated.clear();
		active = null;
	}

	public static void textureAboutToBeMade() {
		armed = pending != null;
		allocFailed = false;
		allocated.clear();
	}

	public static boolean allocating(int target, int internalFormat, @Nullable ByteBuffer pixels) {
		return armed && !allocFailed && pixels == null && target == TEXTURE_2D && internalFormat == RGBA8;
	}

	public static boolean allocate(int level, int width, int height) {
		GlStateManager.clearGlErrors();
		int size = Bc3.levelBytes(width, height);
		GL33C.glCompressedTexImage2D(TEXTURE_2D, level, DXT5, width, height, 0, size, 0L);
		int error = GlStateManager._getError();
		if (error != 0) {
			ByteBuffer zeros = MemoryUtil.memCalloc(size);
			try {
				GL33C.glCompressedTexImage2D(TEXTURE_2D, level, DXT5, width, height, 0, zeros);
				error = GlStateManager._getError();
			} finally {
				MemoryUtil.memFree(zeros);
			}
		}
		if (error != 0) {
			LOGGER.warn("Compressed block atlas: the graphics driver refused compressed level {} ({}x{}, GL error {}), using the usual atlas", level, width, height, error);
			allocFailed = true;
			return false;
		}
		allocated.add(new int[]{level, width, height});
		return true;
	}

	public static List<int[]> takeAllocated() {
		List<int[]> levels = new ArrayList<>(allocated);
		allocated.clear();
		return levels;
	}

	public static void textureMade(int levels) {
		armed = false;
		if (pending != null && (allocFailed || allocated.size() != levels)) {
			if (!allocFailed && allocated.isEmpty()) LOGGER.info("Compressed block atlas: not used, the game's graphics backend did not make the texture through OpenGL");
			pending = null;
		}
	}

	public static boolean pending() {
		return pending != null;
	}

	public static boolean fill(Object owner, GpuTexture texture, List<TextureAtlasSprite> sprites,
			List<SpriteContents.AnimationState> states, int width, int height, int mipLevel) {
		AtlasPlan plan = pending;
		pending = null;
		if (plan == null) return false;
		long start = System.nanoTime();
		int textureId = -1;
		try {
			if (!(texture instanceof FrameBufferAttachment attachment)) throw new IllegalStateException("unexpected texture class " + texture.getClass());
			textureId = attachment.glId();
			if (plan.width != width || plan.height != height || plan.mipLevel != mipLevel) throw new IllegalStateException("the atlas changed size");
			Active made = new Active(owner, plan, textureId);
			List<Entry> entries = collect(sprites, states, made, width, height);
			ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors()), runnable -> {
				Thread thread = new Thread(runnable, "Afterburner texture encoder");
				thread.setDaemon(true);
				return thread;
			});
			try {
				for (int level = 0; level < plan.levels(); level++) buildLevel(pool, made, entries, level);
			} finally {
				pool.shutdownNow();
			}
			for (Anim anim : made.anims) anim.frames.afterburner$releaseFrames();
			active = made;
			LOGGER.info("Compressed block atlas: {}x{} atlas made in {} ms, {} animated textures", width, height, (System.nanoTime() - start) / 1_000_000L, made.anims.size());
			return true;
		} catch (Throwable problem) {
			LOGGER.warn("Compressed block atlas: could not be made, using the usual atlas", problem);
			revert(textureId, width, height, plan.levels());
			return false;
		}
	}

	public static void revert(int textureId, int width, int height, int levels) {
		active = null;
		pending = null;
		if (textureId < 0) return;
		GlStateManager.clearGlErrors();
		GlStateManager._bindTexture(textureId);
		for (int level = 0; level < levels; level++) {
			GlStateManager._texImage2D(TEXTURE_2D, level, RGBA8, width >> level, height >> level, 0, RGBA, UNSIGNED_BYTE, null);
		}
		GlStateManager.clearGlErrors();
	}

	private static List<Entry> collect(List<TextureAtlasSprite> sprites, List<SpriteContents.AnimationState> states, Active made, int width, int height) {
		List<Entry> entries = new ArrayList<>(sprites.size());
		int animated = 0;
		for (TextureAtlasSprite sprite : sprites) {
			SpriteContents contents = sprite.contents();
			int padding = Math.round(sprite.getU0() * width) - sprite.getX();
			AtlasPlan.Sprite place = new AtlasPlan.Sprite(sprite.getX(), sprite.getY(), contents.width(), contents.height(), padding);
			NativeImage[] images = ((SpriteImagesAccessor) (Object) contents).afterburner$images();
			int rowSize = 1;
			if (sprite.isAnimated()) {
				if (animated >= states.size()) throw new IllegalStateException("an animated sprite has no animation");
				SpriteContents.AnimationState state = states.get(animated++);
				AtlasFrames frames = (AtlasFrames) (Object) state;
				if (frames.afterburner$interpolates()) throw new IllegalStateException("an animated texture fades between frames");
				rowSize = frames.afterburner$rowSize();
				IntList unique = frames.afterburner$uniqueFrames();
				Entry entry = new Entry(place, contents, images, rowSize);
				made.anims.add(new Anim(entry, state, frames, unique.toIntArray(), made.plan.levels()));
				entries.add(entry);
			} else {
				entries.add(new Entry(place, contents, images, rowSize));
			}
		}
		if (animated != states.size()) throw new IllegalStateException("the animations do not match the animated sprites");
		return entries;
	}

	private static AtlasTiles.Source source(Entry entry, int level, int frame) {
		NativeImage image = entry.images[level];
		int sw = Math.max(1, entry.place.width() >> level), sh = Math.max(1, entry.place.height() >> level);
		int ox = ((frame % entry.rowSize) * entry.place.width()) >> level;
		int oy = ((frame / entry.rowSize) * entry.place.height()) >> level;
		if (ox + sw > image.getWidth() || oy + sh > image.getHeight()) throw new IllegalStateException("frame " + frame + " is outside the picture of " + entry.contents.name());
		return new AtlasTiles.Source() {
			@Override
			public int width() {
				return sw;
			}

			@Override
			public int height() {
				return sh;
			}

			@Override
			public int argb(int x, int y) {
				return image.getPixel(ox + x, oy + y);
			}
		};
	}

	private static void buildLevel(ExecutorService pool, Active made, List<Entry> entries, int level) throws Exception {
		AtlasPlan plan = made.plan;
		int lw = plan.levelWidth(level), lh = plan.levelHeight(level);
		int bytes = Bc3.levelBytes(lw, lh);
		int blocksAcross = (lw + 3) >> 2;
		ByteBuffer buffer = MemoryUtil.memCalloc(bytes);
		try {
			List<Future<?>> jobs = new ArrayList<>();
			if (plan.modes[level] == AtlasPlan.Mode.SPRITE) {
				for (Entry entry : entries) {
					Anim anim = animOf(made, entry);
					jobs.add(pool.submit(() -> encodeSprite(buffer, blocksAcross, entry, anim, level)));
				}
				join(jobs);
			} else {
				int[] image = new int[lw * lh];
				for (Entry entry : entries) {
					Anim anim = animOf(made, entry);
					jobs.add(pool.submit(() -> drawSprite(image, lw, lh, entry, anim, level)));
				}
				join(jobs);
				jobs.clear();
				int blockRows = (lh + 3) >> 2;
				int chunk = Math.max(1, Math.min(32, blockRows / 16));
				for (int by = 0; by < blockRows; by += chunk) {
					int from = by, to = Math.min(blockRows, by + chunk);
					jobs.add(pool.submit((Callable<Void>) () -> {
						byte[] part = new byte[(to - from) * blocksAcross * 16];
						Bc3.encodeRows(image, lw, lh, from, to, part);
						buffer.put(from * blocksAcross * 16, part);
						return null;
					}));
				}
				join(jobs);
				if (!made.anims.isEmpty()) made.composite[level] = image;
			}
			if (level == 0 && DUMP != null) dump(buffer, blocksAcross, entries, made);
			upload(made.textureId, level, lw, lh, buffer);
		} finally {
			MemoryUtil.memFree(buffer);
		}
	}

	private static @Nullable Anim animOf(Active made, Entry entry) {
		for (Anim anim : made.anims) {
			if (anim.entry == entry) return anim;
		}
		return null;
	}

	private static void join(List<Future<?>> jobs) throws Exception {
		for (Future<?> job : jobs) job.get();
	}

	private static void encodeSprite(ByteBuffer buffer, int blocksAcross, Entry entry, @Nullable Anim anim, int level) {
		AtlasPlan.Sprite place = entry.place;
		int tw = AtlasPlan.tileWidth(place, level), th = AtlasPlan.tileHeight(place, level);
		int tileBytes = (tw / 4) * (th / 4) * 16;
		int[] frames = anim == null ? new int[]{0} : anim.unique;
		int showing = anim == null ? 0 : anim.frames.afterburner$frameIndex();
		if (anim != null) anim.blocks[level] = ByteBuffer.allocateDirect(tileBytes * frames.length);
		int[] tile = new int[tw * th];
		for (int slot = 0; slot < frames.length; slot++) {
			java.util.Arrays.fill(tile, 0);
			AtlasTiles.drawQuad(tile, tw, th, 0, 0, place, level, source(entry, level, frames[slot]));
			byte[] encoded = Bc3.encode(tile, tw, th);
			if (anim != null) anim.blocks[level].put(slot * tileBytes, encoded);
			if (frames[slot] == showing) {
				int rowBytes = (tw / 4) * 16;
				for (int row = 0; row < th / 4; row++) {
					buffer.put((((place.y() >> level) / 4 + row) * blocksAcross + (place.x() >> level) / 4) * 16, encoded, row * rowBytes, rowBytes);
				}
			}
		}
	}

	private static void drawSprite(int[] image, int lw, int lh, Entry entry, @Nullable Anim anim, int level) {
		AtlasPlan.Sprite place = entry.place;
		int x = place.x() >> level, y = place.y() >> level;
		if (anim == null) {
			AtlasTiles.drawQuad(image, lw, lh, x, y, place, level, source(entry, level, 0));
			return;
		}
		int qw = place.quadWidth(level), qh = place.quadHeight(level);
		int showing = anim.frames.afterburner$frameIndex();
		anim.quads[level] = new int[anim.unique.length][];
		for (int slot = 0; slot < anim.unique.length; slot++) {
			int[] quad = new int[qw * qh];
			AtlasTiles.drawQuad(quad, qw, qh, 0, 0, place, level, source(entry, level, anim.unique[slot]));
			anim.quads[level][slot] = quad;
			if (anim.unique[slot] == showing) blit(quad, qw, qh, image, lw, lh, x, y);
		}
	}

	private static void blit(int[] quad, int qw, int qh, int[] image, int lw, int lh, int x, int y) {
		for (int j = 0; j < qh && y + j < lh; j++) {
			System.arraycopy(quad, j * qw, image, (y + j) * lw + x, Math.min(qw, lw - x));
		}
	}

	private static void upload(int textureId, int level, int lw, int lh, ByteBuffer blocks) {
		GlStateManager.clearGlErrors();
		GlStateManager._bindTexture(textureId);
		GlStateManager._glBindBuffer(PIXEL_UNPACK_BUFFER, 0);
		blocks.clear();
		GL33C.glCompressedTexSubImage2D(TEXTURE_2D, level, 0, 0, lw, lh, DXT5, blocks);
		int error = GlStateManager._getError();
		if (error != 0) throw new IllegalStateException("GL error " + error + " uploading level " + level);
	}

	public static boolean animate(Object owner) {
		Active made = active;
		if (made == null || made.owner != owner) return false;
		if (made.broken) return true;
		boolean any = false;
		try {
			for (Anim anim : made.anims) {
				if (!anim.state.needsToDraw()) continue;
				showFrame(made, anim);
				any = true;
			}
			if (any && made.checks < 8) {
				made.checks++;
				int error = GlStateManager._getError();
				if (error != 0) throw new IllegalStateException("GL error " + error);
			}
		} catch (Throwable problem) {
			made.broken = true;
			LOGGER.warn("Compressed block atlas: an animation upload failed, the animated textures stop moving", problem);
		}
		return true;
	}

	private static void showFrame(Active made, Anim anim) {
		int slot = anim.slot(anim.frames.afterburner$frameIndex());
		if (slot < 0) return;
		AtlasPlan plan = made.plan;
		AtlasPlan.Sprite place = anim.entry.place;
		GlStateManager._bindTexture(made.textureId);
		GlStateManager._glBindBuffer(PIXEL_UNPACK_BUFFER, 0);
		for (int level = 0; level < plan.levels(); level++) {
			int x = place.x() >> level, y = place.y() >> level;
			if (plan.modes[level] == AtlasPlan.Mode.SPRITE) {
				int tw = AtlasPlan.tileWidth(place, level), th = AtlasPlan.tileHeight(place, level);
				int tileBytes = (tw / 4) * (th / 4) * 16;
				ByteBuffer data = anim.blocks[level].slice(slot * tileBytes, tileBytes);
				GL33C.glCompressedTexSubImage2D(TEXTURE_2D, level, x, y, tw, th, DXT5, data);
			} else {
				int lw = plan.levelWidth(level), lh = plan.levelHeight(level);
				int[] image = made.composite[level];
				int qw = place.quadWidth(level), qh = place.quadHeight(level);
				blit(anim.quads[level][slot], qw, qh, image, lw, lh, x, y);
				int x0 = x & ~3, y0 = y & ~3;
				int x1 = Math.min(lw, (x + qw + 3) & ~3), y1 = Math.min(lh, (y + qh + 3) & ~3);
				int w = x1 - x0, h = y1 - y0;
				int[] part = new int[w * h];
				for (int row = 0; row < h; row++) System.arraycopy(image, (y0 + row) * lw + x0, part, row * w, w);
				byte[] encoded = Bc3.encode(part, w, h);
				ByteBuffer data = MemoryUtil.memAlloc(encoded.length);
				try {
					data.put(encoded).flip();
					GL33C.glCompressedTexSubImage2D(TEXTURE_2D, level, x0, y0, w, h, DXT5, data);
				} finally {
					MemoryUtil.memFree(data);
				}
			}
		}
	}

	private static void dump(ByteBuffer blocks, int blocksAcross, List<Entry> entries, Active made) {
		try {
			AtlasPlan plan = made.plan;
			int crop = Math.min(DUMP_CROP, Math.min(plan.width, plan.height)) & ~3;
			int cropBlocks = crop / 4;
			byte[] part = new byte[cropBlocks * cropBlocks * 16];
			for (int row = 0; row < cropBlocks; row++) blocks.get(row * blocksAcross * 16, part, row * cropBlocks * 16, cropBlocks * 16);
			int[] decoded = new int[crop * crop];
			Bc3.decode(part, crop, crop, decoded);
			int[] original = new int[crop * crop];
			for (Entry entry : entries) {
				Anim anim = animOf(made, entry);
				int frame = anim == null ? 0 : anim.frames.afterburner$frameIndex();
				AtlasTiles.drawQuad(original, crop, crop, entry.place.x(), entry.place.y(), entry.place, 0, source(entry, 0, frame));
			}
			Path dir = Path.of(DUMP);
			Files.createDirectories(dir);
			writePng(dir.resolve("atlas_level0_sprites.png"), original, crop);
			writePng(dir.resolve("atlas_level0_compressed.png"), decoded, crop);
			double rgbError = 0, alphaError = 0;
			long colours = 0;
			for (int i = 0; i < original.length; i++) {
				int a = original[i], b = decoded[i];
				alphaError += Math.pow((a >>> 24) - (b >>> 24), 2);
				if ((a >>> 24) == 0) continue;
				for (int shift = 0; shift < 24; shift += 8) rgbError += Math.pow(((a >> shift) & 255) - ((b >> shift) & 255), 2);
				colours += 3;
			}
			LOGGER.info("Compressed block atlas: wrote {} (corner {}x{}), colour PSNR {} dB, alpha PSNR {} dB", dir, crop, crop,
					String.format("%.2f", 10 * Math.log10(65025.0 / Math.max(1e-9, rgbError / Math.max(1, colours)))),
					String.format("%.2f", 10 * Math.log10(65025.0 / Math.max(1e-9, alphaError / original.length))));
		} catch (Throwable problem) {
			LOGGER.warn("Compressed block atlas: the compare dump failed", problem);
		}
	}

	private static void writePng(Path file, int[] argb, int size) throws java.io.IOException {
		try (NativeImage image = new NativeImage(size, size, false)) {
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) image.setPixel(x, y, argb[y * size + x]);
			}
			image.writeToFile(file);
		}
	}
}
