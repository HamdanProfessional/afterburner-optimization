package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.AnimatedSprites;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class SeenScreenEffectMixin {
	@Inject(method = "renderTex", at = @At("HEAD"))
	private static void afterburner$seenInWall(TextureAtlasSprite sprite, PoseStack poseStack, MultiBufferSource buffers, CallbackInfo ci) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return;
		AnimatedSprites.seen(sprite);
	}

	@ModifyExpressionValue(method = "renderFire", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/resources/model/Material;sprite()Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
	private static TextureAtlasSprite afterburner$seenFire(TextureAtlasSprite sprite) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return sprite;
		AnimatedSprites.seen(sprite);
		return sprite;
	}
}
