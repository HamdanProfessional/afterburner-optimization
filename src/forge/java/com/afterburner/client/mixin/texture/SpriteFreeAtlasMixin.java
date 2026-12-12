package com.afterburner.client.mixin.texture;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.FreeablePixels;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(TextureAtlas.class)
public class SpriteFreeAtlasMixin {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final boolean ANIMATED = Boolean.getBoolean("afterburner.freeAnimated");

	@Shadow
	private List<TextureAtlasSprite> sprites;
	@Shadow
	@Final
	private Identifier location;

	@Inject(method = "upload", at = @At("RETURN"))
	private void afterburner$freePixels(SpriteLoader.Preparations preparations, CallbackInfo ci) {
		if (MixinFailures.failed(Features.SPRITE_PIXELS_FREED)) return;
		long bytes = 0;
		int count = 0;
		for (TextureAtlasSprite sprite : sprites) {
			if (sprite.contents().isAnimated() && !ANIMATED) continue;
			if (sprite.contents() instanceof FreeablePixels freeable) {
				long freed = freeable.afterburner$freePixels();
				if (freed > 0) {
					bytes += freed;
					count++;
				}
			}
		}
		LOGGER.info("[Afterburner] {}: let go of the pixels of {} of {} sprites, {} MB of native memory", location, count, sprites.size(), bytes >> 20);
	}
}
