package com.afterburner.client.mixin.memory;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import org.lwjgl.opengl.GL33C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlDevice")
public class LateShaderStateMixin {
	@ModifyReturnValue(method = "compilePipeline", at = @At("RETURN"))
	private BackendRenderPipeline.Pending afterburner$keepBindings(BackendRenderPipeline.Pending pending) {
		if (pending == BackendRenderPipeline.Pending.NULL) return pending;
		return () -> {
			int program = GL33C.glGetInteger(GL33C.GL_CURRENT_PROGRAM);
			int vertexArray = GL33C.glGetInteger(GL33C.GL_VERTEX_ARRAY_BINDING);
			try {
				return pending.finishCompile();
			} finally {
				GL33C.glUseProgram(program);
				GL33C.glBindVertexArray(vertexArray);
			}
		};
	}
}
