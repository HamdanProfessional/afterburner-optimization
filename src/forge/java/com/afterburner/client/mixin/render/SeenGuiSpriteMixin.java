package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.AnimatedSprites;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public class SeenGuiSpriteMixin {
	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V",
			at = @At("HEAD"))
	private void afterburner$seen(RenderPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int width, int height, int color, CallbackInfo ci) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return;
		AnimatedSprites.seen(sprite);
	}
}
