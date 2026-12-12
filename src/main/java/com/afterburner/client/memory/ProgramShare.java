package com.afterburner.client.memory;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class ProgramShare {
	private record Key(String code, List<BindGroupLayout.UniformDescription> uniforms, int pushConstantsSize) {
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

	private static Key key(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> glsl) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			for (BackendRenderPipeline.CreateInfo.Shader shader : info.shaders()) {
				String code = glsl.get(shader);
				if (code == null) return null;
				digest.update((shader.module().type() + "\0" + shader.entryPoint() + "\0").getBytes(StandardCharsets.UTF_8));
				digest.update(code.getBytes(StandardCharsets.UTF_8));
				digest.update((byte) 0);
			}
			return new Key(HexFormat.of().formatHex(digest.digest()), info.uniforms(), info.pushConstantsSize());
		} catch (NoSuchAlgorithmException e) {
			return null;
		}
	}

	public static synchronized GlProgram find(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> glsl) {
		Key key = key(info, glsl);
		GlProgram program = key == null ? null : BY_KEY.get(key);
		if (program == null) return null;
		BY_PROGRAM.get(program).extra++;
		return program;
	}

	public static synchronized void add(BackendRenderPipeline.CreateInfo info, Map<BackendRenderPipeline.CreateInfo.Shader, String> glsl, GlProgram program) {
		if (BY_PROGRAM.containsKey(program)) return;
		Key key = key(info, glsl);
		if (key == null || BY_KEY.containsKey(key)) return;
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
