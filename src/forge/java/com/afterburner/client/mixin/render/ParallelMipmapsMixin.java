package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteLoader.class)
public class ParallelMipmapsMixin {
	@WrapOperation(method = "stitch", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;runAsync(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<Void> afterburner$mipsInParallel(Runnable all, Executor executor, Operation<CompletableFuture<Void>> original,
			@Local(name = "result") Map<Identifier, TextureAtlasSprite> result, @Local(name = "mipLevel") int mipLevel) {
		if (MixinFailures.failed(Features.PARALLEL_MIPMAPS) || result.size() < 2) return original.call(all, executor);
		List<CompletableFuture<Void>> tasks = new ArrayList<>(result.size());
		for (TextureAtlasSprite sprite : result.values()) {
			SpriteContents contents = sprite.contents();
			tasks.add(CompletableFuture.runAsync(() -> contents.increaseMipLevel(mipLevel), executor));
		}
		return CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
	}
}
