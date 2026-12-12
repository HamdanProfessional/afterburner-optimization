package com.afterburner.client.memory;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ProgramShare {
	private record Key(Identifier vertex, Identifier fragment, ShaderDefines defines, VertexFormat format, List<RenderPipeline.UniformDescription> uniforms,
			List<String> samplers) {
	}

	private static final class Holder {
		final Key key;
		int extra;

		Holder(Key key) {
			this.key = key;
		}
	}

	private static final Map<Key, GlProgram> BY_KEY = new HashMap<>();
	private static final Map<GlProgram, Holder> BY_PROGRAM = new IdentityHashMap<>();

	private ProgramShare() {
	}

	private static Key key(RenderPipeline pipeline) {
		return new Key(pipeline.getVertexShader(), pipeline.getFragmentShader(), pipeline.getShaderDefines(), pipeline.getVertexFormat(),
				List.copyOf(pipeline.getUniforms()), List.copyOf(pipeline.getSamplers()));
	}

	public static synchronized GlProgram find(RenderPipeline pipeline) {
		GlProgram program = BY_KEY.get(key(pipeline));
		if (program == null) return null;
		BY_PROGRAM.get(program).extra++;
		return program;
	}

	public static synchronized void add(RenderPipeline pipeline, GlProgram program) {
		if (program == GlProgram.INVALID_PROGRAM || BY_PROGRAM.containsKey(program)) return;
		Key key = key(pipeline);
		if (BY_KEY.containsKey(key)) return;
		BY_KEY.put(key, program);
		BY_PROGRAM.put(program, new Holder(key));
	}

	public static synchronized boolean release(GlProgram program) {
		Holder holder = BY_PROGRAM.get(program);
		if (holder == null) return false;
		if (holder.extra > 0) {
			holder.extra--;
			return true;
		}
		BY_PROGRAM.remove(program);
		BY_KEY.remove(holder.key);
		return false;
	}
}
