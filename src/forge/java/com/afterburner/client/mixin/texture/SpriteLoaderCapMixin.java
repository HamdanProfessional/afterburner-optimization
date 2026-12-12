package com.afterburner.client.mixin.texture;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.AtlasProbe;
import com.afterburner.client.texture.CappableSprite;
import com.afterburner.client.texture.SpriteScaler;
import com.afterburner.client.texture.TextureCap;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.ReportedException;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.StitcherException;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Mixin(SpriteLoader.class)
public class SpriteLoaderCapMixin {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");

	@Shadow @Final private Identifier location;
	@Shadow @Final private int maxSupportedTextureSize;

	@WrapOperation(method = "lambda$runSpriteSuppliers$1", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/texture/atlas/SpriteSource$Loader;get(Lnet/minecraft/client/renderer/texture/atlas/SpriteResourceLoader;)Lnet/minecraft/client/renderer/texture/SpriteContents;"))
	private static SpriteContents afterburner$capAtLoad(SpriteSource.Loader loader, SpriteResourceLoader resources, Operation<SpriteContents> original) {
		SpriteContents sprite = original.call(loader, resources);
		if (sprite == null || MixinFailures.failed(Features.TEXTURE_CAP)) return sprite;
		int cap = TextureCap.cap();
		AtlasProbe probe = AtlasProbe.of(loader);
		if (probe != null && probe.cap > 0) cap = cap > 0 ? Math.min(cap, probe.cap) : probe.cap;
		if (cap <= 0) return sprite;
		if (sprite instanceof CappableSprite cappable) {
			SpriteContents smaller = cappable.afterburner$capped(cap);
			if (smaller != null) return smaller;
		}
		return sprite;
	}

	@WrapMethod(method = "runSpriteSuppliers")
	private static CompletableFuture<List<SpriteContents>> afterburner$plan(SpriteResourceLoader resources, List<SpriteSource.Loader> sprites,
			Executor executor, Operation<CompletableFuture<List<SpriteContents>>> original) {
		if (!MixinFailures.failed(Features.TEXTURE_CAP)) {
			for (SpriteSource.Loader loader : sprites) {
				AtlasProbe probe = AtlasProbe.of(loader);
				if (probe == null) continue;
				try {
					probe.plan(sprites, TextureCap.cap());
				} catch (RuntimeException e) {
					LOGGER.warn("[Afterburner] Could not size up the textures before loading: {}", e.toString());
				}
				break;
			}
		}
		return original.call(resources, sprites, executor);
	}

	@WrapMethod(method = "stitch")
	private SpriteLoader.Preparations afterburner$fit(List<SpriteContents> sprites, int maxMipmapLevels, Executor executor,
			Operation<SpriteLoader.Preparations> original) {
		if (MixinFailures.failed(Features.TEXTURE_CAP)) return original.call(sprites, maxMipmapLevels, executor);
		List<SpriteContents> current = sprites;
		int largest = largestSide(current);
		while (true) {
			try {
				return original.call(current, maxMipmapLevels, executor);
			} catch (ReportedException e) {
				if (!(e.getReport().getException() instanceof StitcherException) || largest <= SpriteScaler.MIN_SIDE) throw e;
				int next = nextCap(current, largest);
				List<SpriteContents> smaller = new ArrayList<>(current.size());
				for (SpriteContents sprite : current) {
					SpriteContents capped = sprite instanceof CappableSprite cappable ? cappable.afterburner$capped(next) : null;
					smaller.add(capped != null ? capped : sprite);
				}
				LOGGER.warn("[Afterburner] The {} atlas does not fit the graphics card's largest texture ({}): scaling textures down to {} pixels and trying again",
						location, maxSupportedTextureSize, next);
				current = smaller;
				largest = largestSide(current);
			}
		}
	}

	private int nextCap(List<SpriteContents> sprites, int largest) {
		double area = 0;
		for (SpriteContents sprite : sprites) area += (sprite.width() + 2.0) * (sprite.height() + 2.0);
		double room = 0.7 * maxSupportedTextureSize * maxSupportedTextureSize;
		int divisor = 2;
		while (area / ((double) divisor * divisor) > room && divisor < 64) divisor *= 2;
		return Math.max(SpriteScaler.MIN_SIDE, (largest + divisor - 1) / divisor);
	}

	private static int largestSide(List<SpriteContents> sprites) {
		int largest = 0;
		for (SpriteContents sprite : sprites) largest = Math.max(largest, Math.max(sprite.width(), sprite.height()));
		return largest;
	}
}
