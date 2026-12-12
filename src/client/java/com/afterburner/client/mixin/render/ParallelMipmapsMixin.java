package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpriteLoader.class)
public class ParallelMipmapsMixin {
	@Unique private @Nullable Runnable afterburner$allMips;
	@Unique private @Nullable Executor afterburner$mipExecutor;
	@Unique private @Nullable CompletableFuture<Void> afterburner$placeholder;

	@WrapOperation(method = "stitch", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;runAsync(Ljava/lang/Runnable;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private CompletableFuture<Void> afterburner$holdMips(Runnable all, Executor executor, Operation<CompletableFuture<Void>> original) {
		if (MixinFailures.failed(Features.PARALLEL_MIPMAPS)) return original.call(all, executor);
		afterburner$allMips = all;
		afterburner$mipExecutor = executor;
		afterburner$placeholder = new CompletableFuture<>();
		return afterburner$placeholder;
	}

	@WrapOperation(method = "stitch", at = @At(value = "NEW", target = "net/minecraft/client/renderer/texture/SpriteLoader$Preparations"))
	private SpriteLoader.Preparations afterburner$mipsInParallel(int width, int height, int mipLevel, TextureAtlasSprite missing,
			Map<Identifier, TextureAtlasSprite> regions, CompletableFuture<Void> readyForUpload, Operation<SpriteLoader.Preparations> original) {
		Runnable all = afterburner$allMips;
		Executor executor = afterburner$mipExecutor;
		CompletableFuture<Void> placeholder = afterburner$placeholder;
		afterburner$allMips = null;
		afterburner$mipExecutor = null;
		afterburner$placeholder = null;
		if (all == null || executor == null || placeholder == null || placeholder != readyForUpload) {
			return original.call(width, height, mipLevel, missing, regions, readyForUpload);
		}
		CompletableFuture<Void> work;
		if (regions.size() < 2) {
			work = CompletableFuture.runAsync(all, executor);
		} else {
			List<CompletableFuture<Void>> tasks = new ArrayList<>(regions.size());
			for (TextureAtlasSprite sprite : regions.values()) {
				SpriteContents contents = sprite.contents();
				tasks.add(CompletableFuture.runAsync(() -> contents.increaseMipLevel(mipLevel), executor));
			}
			work = CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new));
		}
		work.whenComplete((ignored, error) -> {
			if (error != null) placeholder.completeExceptionally(error);
			else placeholder.complete(null);
		});
		return original.call(width, height, mipLevel, missing, regions, readyForUpload);
	}
}
