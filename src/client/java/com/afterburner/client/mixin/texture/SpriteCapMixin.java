package com.afterburner.client.mixin.texture;

import com.afterburner.client.texture.CappableSprite;
import com.afterburner.client.texture.SpritePixels;
import com.afterburner.client.texture.SpriteScaler;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Optional;

@Mixin(SpriteContents.class)
public class SpriteCapMixin implements CappableSprite {
	@Shadow @Final private Identifier name;
	@Shadow @Final private int width;
	@Shadow @Final private int height;
	@Shadow @Final private NativeImage originalImage;
	@Shadow private NativeImage[] byMipLevel;

	@Unique private Optional<AnimationMetadataSection> afterburner$animation = Optional.empty();
	@Unique private List<MetadataSectionType.WithValue<?>> afterburner$additional = List.of();
	@Unique private Optional<TextureMetadataSection> afterburner$texture = Optional.empty();

	@Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V", at = @At("RETURN"))
	private void afterburner$remember(Identifier name, FrameSize frameSize, NativeImage image, Optional<AnimationMetadataSection> animationInfo,
			List<MetadataSectionType.WithValue<?>> additionalMetadata, Optional<TextureMetadataSection> textureInfo, CallbackInfo ci) {
		afterburner$animation = animationInfo;
		afterburner$additional = additionalMetadata;
		afterburner$texture = textureInfo;
	}

	@Override
	public @Nullable SpriteContents afterburner$capped(int cap) {
		int[] to = SpriteScaler.sizeFor(width, height, cap);
		int tw = to[0], th = to[1];
		if ((tw == width && th == height) || originalImage.isClosed() || byMipLevel.length != 1 || originalImage.format() != NativeImage.Format.RGBA) return null;
		NativeImage scaled = SpritePixels.scale(originalImage, width, height, tw, th);
		SpriteContents result;
		try {
			result = new SpriteContents(name, new FrameSize(tw, th), scaled, afterburner$animation, afterburner$additional, afterburner$texture);
		} catch (RuntimeException | Error e) {
			scaled.close();
			throw e;
		}
		byMipLevel = new NativeImage[0];
		originalImage.close();
		return result;
	}
}
