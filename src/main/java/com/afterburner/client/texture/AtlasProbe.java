package com.afterburner.client.texture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public final class AtlasProbe {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final ThreadLocal<AtlasProbe> BUILDING = new ThreadLocal<>();

	private final List<Plain> plain = new ArrayList<>();
	public volatile int cap;

	public static void building(@Nullable AtlasProbe probe) {
		if (probe == null) BUILDING.remove();
		else BUILDING.set(probe);
	}

	public static @Nullable AtlasProbe building() {
		return BUILDING.get();
	}

	public SpriteSource.Output output(SpriteSource.Output real) {
		return new SpriteSource.Output() {
			@Override
			public void add(Identifier id, Resource resource) {
				Plain sprite = new Plain(id, resource, AtlasProbe.this);
				real.add(id, sprite);
				synchronized (plain) {
					plain.add(sprite);
				}
			}

			@Override
			public void add(Identifier id, SpriteSource.DiscardableLoader sprite) {
				real.add(id, sprite);
			}

			@Override
			public void removeAll(Predicate<Identifier> predicate) {
				real.removeAll(predicate);
				synchronized (plain) {
					plain.removeIf(p -> predicate.test(p.id));
				}
			}
		};
	}

	public static final class Plain implements SpriteSource.DiscardableLoader {
		final Identifier id;
		final Resource resource;
		final AtlasProbe probe;

		Plain(Identifier id, Resource resource, AtlasProbe probe) {
			this.id = id;
			this.resource = resource;
			this.probe = probe;
		}

		@Override
		public @Nullable SpriteContents get(SpriteResourceLoader loader) {
			return loader.loadSprite(id, resource);
		}

		public AtlasProbe probe() {
			return probe;
		}
	}

	public static @Nullable AtlasProbe of(SpriteSource.Loader loader) {
		return loader instanceof Plain p ? p.probe : null;
	}

	public void plan(List<SpriteSource.Loader> loaders, int userCap) {
		List<Plain> mine;
		synchronized (plain) {
			mine = new ArrayList<>(plain);
		}
		if (mine.isEmpty()) return;
		long t0 = System.nanoTime();
		List<CapPlanner.Sprite> sprites = new ArrayList<>(mine.size());
		int unknown = Math.max(0, loaders.size() - mine.size());
		for (Plain p : mine) {
			CapPlanner.Sprite s = size(p);
			if (s == null) unknown++;
			else sprites.add(s);
		}
		int max;
		int aniso = 0;
		try {
			max = RenderSystem.getDevice().getDeviceInfo().limits().maxTextureSizeForFormat(GpuFormat.RGBA8_UNORM);
			var options = Minecraft.getInstance().options;
			aniso = options.textureFiltering().get() != TextureFilteringMethod.ANISOTROPIC ? 0 : options.maxAnisotropyBit().get();
		} catch (RuntimeException | LinkageError e) {
			return;
		}
		CapPlanner.Plan plan = CapPlanner.choose(sprites, unknown, max, aniso, CapPlanner.memoryBudget(), userCap);
		cap = plan.cap();
		if (plan.cap() > 0) {
			LOGGER.warn("[Afterburner] {} textures (longest side {} px, {} MB decoded) {}: reading them all scaled down to at most {} px ({} MB), decided from the file headers in {} ms",
					sprites.size(), plan.biggestFrame(), plan.bytesFull() >> 20, plan.reason(), plan.cap(), plan.bytesAtCap() >> 20, (System.nanoTime() - t0) / 1_000_000);
		}
	}

	private static CapPlanner.@Nullable Sprite size(Plain p) {
		try (InputStream in = p.resource.open()) {
			long size = PngHeader.size(in);
			if (size < 0) return null;
			int w = (int) (size >>> 32), h = (int) size;
			int fw = w, fh = h;
			try {
				var animation = p.resource.metadata().getSection(AnimationMetadataSection.TYPE);
				if (animation.isPresent()) {
					FrameSize frame = animation.get().calculateFrameSize(w, h);
					if (frame.width() > 0 && frame.height() > 0 && w % frame.width() == 0 && h % frame.height() == 0) {
						fw = frame.width();
						fh = frame.height();
					}
				}
			} catch (Exception e) {
			}
			return new CapPlanner.Sprite(p.id, w, h, fw, fh);
		} catch (Exception e) {
			return null;
		}
	}
}
