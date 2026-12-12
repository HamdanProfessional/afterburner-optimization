package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.AnimatedSprites;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
public class SeenGuiSpriteMixin {
	@Inject(method = "blitSprite(Ljava/util/function/Function;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIII)V", at = @At("HEAD"))
	private void afterburner$seen(Function<ResourceLocation, RenderType> renderType, TextureAtlasSprite sprite, int x, int y, int width, int height,
			CallbackInfo ci) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return;
		AnimatedSprites.seen(sprite);
	}

	@Inject(method = "blitSprite(Ljava/util/function/Function;Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;IIIII)V", at = @At("HEAD"))
	private void afterburner$seenTinted(Function<ResourceLocation, RenderType> renderType, TextureAtlasSprite sprite, int x, int y, int width,
			int height, int color, CallbackInfo ci) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return;
		AnimatedSprites.seen(sprite);
	}
}
