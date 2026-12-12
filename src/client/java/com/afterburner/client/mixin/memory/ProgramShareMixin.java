package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.memory.ProgramShare;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(value = GlPipelineRecompiler.class, priority = 1500)
public class ProgramShareMixin {
	@Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
	private void afterburner$reuse(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> glsl,
			CallbackInfoReturnable<GlProgram> cir) {
		if (MixinFailures.failed(Features.LAZY_SHADERS) || Addons.shaderPackActive()) return;
		GlProgram shared = ProgramShare.find(info, glsl);
		if (shared != null) cir.setReturnValue(shared);
	}

	@Inject(method = "compileProgram", at = @At("RETURN"))
	private void afterburner$offer(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> glsl,
			CallbackInfoReturnable<GlProgram> cir) {
		GlProgram program = cir.getReturnValue();
		if (program == null || MixinFailures.failed(Features.LAZY_SHADERS) || Addons.shaderPackActive()) return;
		ProgramShare.add(info, glsl, program);
	}
}
