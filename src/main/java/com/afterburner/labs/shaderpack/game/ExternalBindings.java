package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.DriverGlsl;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.api.SpvModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL43C;

public final class ExternalBindings {
	public enum Kind { SAMPLER, IMAGE, BUFFER }

	public record Slot(Kind kind, int binding, int unit) {}

	private static final int SET = 1;

	private static volatile Map<String, Slot> slots = Map.of();

	private ExternalBindings() {
	}

	static void set(Map<String, Slot> map) {
		slots = Map.copyOf(map);
	}

	static void clear() {
		slots = Map.of();
	}

	static @Nullable Slot get(String name) {
		return slots.get(name);
	}

	private static boolean isPack(RenderPipeline pipeline) {
		var location = pipeline.getLocation();
		return location.getNamespace().equals("afterburner") && location.getPath().startsWith("shaderpack/");
	}

	public static List<SpvModule.Reflection.Descriptor> descriptors(RenderPipeline pipeline, List<SpvModule.Reflection.Descriptor> descriptors) {
		Map<String, Slot> map = slots;
		if (map.isEmpty() || !isPack(pipeline)) return descriptors;
		List<SpvModule.Reflection.Descriptor> out = null;
		for (int i = 0; i < descriptors.size(); i++) {
			SpvModule.Reflection.Descriptor d = descriptors.get(i);
			Slot slot = map.get(d.name());
			if (slot == null) {
				if (out != null) out.add(d);
				continue;
			}
			if (out == null) out = new ArrayList<>(descriptors.subList(0, i));
			d.descriptorSetIndex(SET);
			d.binding(slot.binding);
		}
		return out == null ? descriptors : out;
	}

	public static void setup(int program) {
		Map<String, Slot> map = slots;
		if (map.isEmpty()) return;
		for (Slot slot : map.values()) {
			String name = String.format(Locale.ROOT, "_uniform_%02d_%02d", SET, slot.binding);
			if (slot.kind == Kind.BUFFER) {
				int index = GL43C.glGetProgramResourceIndex(program, GL43C.GL_SHADER_STORAGE_BLOCK, name);
				if (index != GL43C.GL_INVALID_INDEX) GL43C.glShaderStorageBlockBinding(program, index, slot.unit);
			} else {
				int location = GL20C.glGetUniformLocation(program, name);
				if (location != -1) GL20C.glUniform1i(location, slot.unit);
			}
		}
	}

	public static String source(String source) {
		return DriverGlsl.source(source);
	}
}
