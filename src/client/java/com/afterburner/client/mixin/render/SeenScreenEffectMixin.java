package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.AnimatedSprites;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class SeenScreenEffectMixin {
	@Inject(method = "renderFire", at = @At("HEAD"))
	private static void afterburner$seen(com.mojang.blaze3d.vertex.PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers,
			TextureAtlasSprite sprite, CallbackInfo ci) {
		if (MixinFailures.failed(Features.VISIBLE_ANIMATIONS)) return;
		AnimatedSprites.seen(sprite);
	}
}
