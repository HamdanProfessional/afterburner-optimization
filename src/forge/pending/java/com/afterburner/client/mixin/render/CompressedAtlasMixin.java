package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.texture.CompressedAtlas;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(TextureAtlas.class)
public class CompressedAtlasMixin {
	@Shadow
	@Final
	private Identifier location;
	@Shadow
	private int width;
	@Shadow
	private int height;
	@Shadow
	private int maxMipLevel;
	@Shadow
	private List<TextureAtlasSprite> sprites;
	@Shadow
	private List<SpriteContents.AnimationState> animatedTexturesStates;

	private boolean afterburner$blocks() {
		return !MixinFailures.failed(Features.COMPRESSED_ATLAS) && location.equals(TextureAtlas.LOCATION_BLOCKS);
	}

	@Inject(method = "upload", at = @At("HEAD"))
	private void afterburner$decide(SpriteLoader.Preparations preparations, CallbackInfo ci) {
		if (afterburner$blocks()) CompressedAtlas.begin(preparations);
	}

	@Inject(method = "createTexture", at = @At("HEAD"))
	private void afterburner$beforeTexture(int newWidth, int newHeight, int newMipLevel, CallbackInfo ci) {
		if (afterburner$blocks()) CompressedAtlas.textureAboutToBeMade();
	}

	@Inject(method = "createTexture", at = @At("RETURN"))
	private void afterburner$afterTexture(int newWidth, int newHeight, int newMipLevel, CallbackInfo ci) {
		if (afterburner$blocks()) CompressedAtlas.textureMade(newMipLevel + 1);
	}

	@WrapMethod(method = "uploadInitialContents")
	private void afterburner$fill(Operation<Void> original) {
		GpuTexture texture = ((TextureAtlas) (Object) this).getTexture();
		if (afterburner$blocks() && CompressedAtlas.pending() && texture != null
				&& CompressedAtlas.fill(this, texture, sprites, animatedTexturesStates, width, height, maxMipLevel)) {
			return;
		}
		original.call();
	}

	@WrapMethod(method = "uploadAnimationFrames")
	private void afterburner$animate(Operation<Void> original) {
		if (afterburner$blocks() && CompressedAtlas.animate(this)) return;
		original.call();
	}
}
