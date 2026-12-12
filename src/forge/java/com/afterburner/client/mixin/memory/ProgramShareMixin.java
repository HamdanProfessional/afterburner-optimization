package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.memory.ProgramShare;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.ShaderSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = GlDevice.class, priority = 1500)
public class ProgramShareMixin {
	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
	private void afterburner$reuse(RenderPipeline pipeline, ShaderSource source, CallbackInfoReturnable<GlProgram> cir) {
		if (MixinFailures.failed(Features.LAZY_SHADERS) || Addons.shaderPackActive()) return;
		GlProgram shared = ProgramShare.find(pipeline);
		if (shared != null) cir.setReturnValue(shared);
	}

	@Inject(method = "compileProgram", at = @At("RETURN"))
	private void afterburner$offer(RenderPipeline pipeline, ShaderSource source, CallbackInfoReturnable<GlProgram> cir) {
		GlProgram program = cir.getReturnValue();
		if (program == null || MixinFailures.failed(Features.LAZY_SHADERS) || Addons.shaderPackActive()) return;
		ProgramShare.add(pipeline, program);
	}
}
