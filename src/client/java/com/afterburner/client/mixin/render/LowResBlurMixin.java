package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(GameRenderer.class)
public abstract class LowResBlurMixin {
	@Unique
	private static final Identifier afterburner$CHAIN = Identifier.fromNamespaceAndPath("afterburner", "menu_blur_low");

	@Unique
	private boolean afterburner$lowChain;

	@Unique
	private static boolean afterburner$active() {
		return !MixinFailures.failed(Features.LOWRES_BLUR) && Features.LOWRES_BLUR.enabled() && !Addons.shaderPackActive();
	}

	@ModifyArg(method = "processBlurEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"), index = 0)
	private Identifier afterburner$chain(Identifier vanilla) {
		this.afterburner$lowChain = afterburner$active();
		return this.afterburner$lowChain ? afterburner$CHAIN : vanilla;
	}

	@WrapOperation(method = "processBlurEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
	private void afterburner$process(PostChain chain, RenderTarget main, GraphicsResourceAllocator allocator, Operation<Void> original) {
		if (!this.afterburner$lowChain) {
			original.call(chain, main, allocator);
			return;
		}
		FrameGraphBuilder frame = new FrameGraphBuilder();
		PostChain.TargetBundle targets = PostChain.TargetBundle.of(PostChain.MAIN_TARGET_ID, frame.importExternal("main", main));
		chain.addToFrame(frame, Math.max(1, main.width / 2), Math.max(1, main.height / 2), targets);
		frame.execute(allocator);
	}

	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlobalSettingsUniform;update(IIDJLnet/minecraft/client/DeltaTracker;ILnet/minecraft/client/Camera;Z)V"), index = 5)
	private int afterburner$radius(int radius) {
		if (radius < 1 || !afterburner$active()) return radius;
		double wide = (2.0 * radius + 1.0) * (2.0 * radius + 1.0) - 1.0;
		double half = (Math.sqrt(wide / 4.0 + 1.0) - 1.0) / 2.0;
		return Math.max(1, (int) Math.round(half));
	}
}
