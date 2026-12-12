package com.afterburner.client.mixin.perf;

import com.afterburner.client.perf.FpsTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.TracyFrameCapture;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class FpsTargetFrameMixin {
	@Inject(method = "runTick", at = @At("HEAD"))
	private void afterburner$targetFrame(boolean advanceGameTime, CallbackInfo ci) {
		FpsTarget.frame((Minecraft) (Object) this);
	}

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;limitDisplayFPS(I)V"))
	private void afterburner$targetLimiter(int fps, Operation<Void> original) {
		if (!FpsTarget.timing()) {
			original.call(fps);
			return;
		}
		long start = System.nanoTime();
		original.call(fps);
		FpsTarget.idle(System.nanoTime() - start);
	}

	@WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;updateDisplay(Lcom/mojang/blaze3d/TracyFrameCapture;)V"))
	private void afterburner$targetPresent(Window window, TracyFrameCapture capture, Operation<Void> original) {
		if (!FpsTarget.timing() || !((Minecraft) (Object) this).options.enableVsync().get()) {
			original.call(window, capture);
			return;
		}
		long start = System.nanoTime();
		original.call(window, capture);
		FpsTarget.idle(System.nanoTime() - start);
	}
}
