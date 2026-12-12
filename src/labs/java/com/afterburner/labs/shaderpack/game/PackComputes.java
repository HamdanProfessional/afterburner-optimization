package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.GlslTranslator;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.UniformLayout;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.renderpearl.backend.opengl.GlConst;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

final class PackComputes implements AutoCloseable {
	private static final int FRAME_BINDING = 20, DRAW_BINDING = 21;
	static final int FIRST_UNIT = 32, UNITS = 16;
	private static final Pattern NUMBER = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");
	private static final Pattern LOCAL_SIZE = Pattern.compile("local_size_([xyz])\\s*=\\s*(\\d+)");
	private static final Pattern LINE = Pattern.compile("(?:^|\\D)0[:(](\\d+)");
	private static final Pattern COLOR_IMAGE = Pattern.compile("(shadow)?colorimg(\\d{1,2})");

	private record Program(String label, int id, int @Nullable [] groups, float[] renderScale, int[] local, List<String> textures,
			List<ColorImage> colorImages) {}

	private record ColorImage(int unit, int buffer, boolean shadow) {}

	private final Map<String, List<Program>> passes = new LinkedHashMap<>();

	PackComputes(PackLoader.Loaded pack, Set<String> rawSamplers, int firstImageUnit, List<String> warnings) {
		int maxImageUnits = GL11C.glGetInteger(GL42C.GL_MAX_IMAGE_UNITS);
		for (Map.Entry<String, List<PackLoader.ComputeProgram>> e : pack.computes.entrySet()) {
			List<Program> list = new ArrayList<>();
			for (PackLoader.ComputeProgram cp : e.getValue()) {
				Program p = compile(pack, cp, rawSamplers, firstImageUnit, maxImageUnits, warnings);
				if (p != null) list.add(p);
			}
			if (!list.isEmpty()) this.passes.put(e.getKey(), list);
		}
	}

	private static @Nullable Program compile(PackLoader.Loaded pack, PackLoader.ComputeProgram cp, Set<String> rawSamplers, int firstImageUnit,
			int maxImageUnits, List<String> warnings) {
		String label = cp.path();
		GlslTranslator.Compute c;
		try {
			c = pack.translate(cp, rawSamplers);
		} catch (GlslTranslator.TranslateException e) {
			warnings.add(label + ": " + e.getMessage());
			return null;
		}
		for (String w : c.warnings) warnings.add(label + ": " + w);

		int shader = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER);
		GL20C.glShaderSource(shader, c.source);
		GL20C.glCompileShader(shader);
		if (GL20C.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == GL11C.GL_FALSE) {
			warnings.add(label + " didn't compile: " + withOrigins(GL20C.glGetShaderInfoLog(shader), c));
			GL20C.glDeleteShader(shader);
			return null;
		}
		int program = GL20C.glCreateProgram();
		GL20C.glAttachShader(program, shader);
		GL20C.glLinkProgram(program);
		GL20C.glDetachShader(program, shader);
		GL20C.glDeleteShader(shader);
		if (GL20C.glGetProgrami(program, GL20C.GL_LINK_STATUS) == GL11C.GL_FALSE) {
			warnings.add(label + " didn't link: " + GL20C.glGetProgramInfoLog(program));
			GL20C.glDeleteProgram(program);
			return null;
		}

		GlStateManager._glUseProgram(program);
		block(program, UniformLayout.FRAME_BLOCK, FRAME_BINDING);
		block(program, UniformLayout.DRAW_BLOCK, DRAW_BINDING);
		List<String> textures = new ArrayList<>();
		for (String sampler : c.samplers) {
			int location = GL20C.glGetUniformLocation(program, sampler);
			if (location == -1) continue;
			ExternalBindings.Slot slot = ExternalBindings.get(sampler);
			if (slot != null && slot.kind() == ExternalBindings.Kind.SAMPLER) {
				GL20C.glUniform1i(location, slot.unit());
			} else if (textures.size() >= UNITS) {
				warnings.add(label + ": more than " + UNITS + " textures, " + sampler + " reads nothing");
			} else {
				GL20C.glUniform1i(location, FIRST_UNIT + textures.size());
				textures.add(sampler);
			}
		}
		List<ColorImage> colorImages = new ArrayList<>();
		int nextImageUnit = firstImageUnit;
		for (String image : c.images) {
			int location = GL20C.glGetUniformLocation(program, image);
			if (location == -1) continue;
			ExternalBindings.Slot slot = ExternalBindings.get(image);
			Matcher color = COLOR_IMAGE.matcher(image);
			if (slot != null && slot.kind() == ExternalBindings.Kind.IMAGE) {
				GL20C.glUniform1i(location, slot.unit());
			} else if (color.matches() && (color.group(1) != null ? Integer.parseInt(color.group(2)) < ShadowMap.COLORS
					: Integer.parseInt(color.group(2)) < PackTargets.BUFFERS)) {
				if (nextImageUnit >= maxImageUnits) {
					warnings.add(label + ": out of image units, " + image + " is left out");
					continue;
				}
				GL20C.glUniform1i(location, nextImageUnit);
				colorImages.add(new ColorImage(nextImageUnit++, Integer.parseInt(color.group(2)), color.group(1) != null));
			} else {
				warnings.add(label + ": image " + image + " isn't one of the pack's images");
			}
		}
		for (Map.Entry<String, Integer> b : c.buffers.entrySet()) {
			int index = GL43C.glGetProgramResourceIndex(program, GL43C.GL_SHADER_STORAGE_BLOCK, b.getKey());
			if (index != GL43C.GL_INVALID_INDEX && b.getValue() >= 0) GL43C.glShaderStorageBlockBinding(program, index, b.getValue());
		}
		GlStateManager._glUseProgram(0);

		int[] local = {1, 1, 1};
		Matcher m = LOCAL_SIZE.matcher(c.source);
		while (m.find()) local[m.group(1).charAt(0) - 'x'] = Math.max(1, Integer.parseInt(m.group(2)));
		int[] groups = null;
		float[] scale = {1, 1};
		String fixed = cp.directives().consts.get("workGroups");
		String render = cp.directives().consts.get("workGroupsRender");
		if (fixed != null) {
			double[] v = numbers(fixed);
			if (v.length == 3) groups = new int[] {(int) v[0], (int) v[1], (int) v[2]};
			else warnings.add(label + ": can't read workGroups = " + fixed);
		} else if (render != null) {
			double[] v = numbers(render);
			if (v.length == 2) scale = new float[] {(float) v[0], (float) v[1]};
			else warnings.add(label + ": can't read workGroupsRender = " + render);
		}
		return new Program(label, program, groups, scale, local, textures, colorImages);
	}

	private static void block(int program, String name, int binding) {
		int index = GL31C.glGetUniformBlockIndex(program, name);
		if (index != GL31C.GL_INVALID_INDEX) GL31C.glUniformBlockBinding(program, index, binding);
	}

	private static double[] numbers(String text) {
		List<Double> out = new ArrayList<>();
		Matcher m = NUMBER.matcher(text.replaceAll("^\\s*[a-z0-9]+\\s*\\(", "("));
		while (m.find()) out.add(Double.parseDouble(m.group()));
		return out.stream().mapToDouble(Double::doubleValue).toArray();
	}

	private static String withOrigins(String log, GlslTranslator.Compute c) {
		StringBuilder out = new StringBuilder();
		for (String line : log.strip().split("\n")) {
			out.append("\n  ").append(line.strip());
			Matcher m = LINE.matcher(line);
			if (m.find()) out.append(" (").append(c.origin(Integer.parseInt(m.group(1)))).append(')');
		}
		return out.toString();
	}

	boolean has(String pass) {
		return this.passes.containsKey(pass);
	}

	int[] colorImages() {
		TreeSet<Integer> out = new TreeSet<>();
		for (List<Program> list : this.passes.values()) {
			for (Program p : list) for (ColorImage image : p.colorImages) if (!image.shadow()) out.add(image.buffer());
		}
		return out.stream().mapToInt(Integer::intValue).toArray();
	}

	void run(String pass, Function<String, PackTextures.@Nullable Bound> textures, PackTargets targets, @Nullable ShadowMap shadowMap, GpuBuffer frame,
			GpuBuffer draw, int width, int height) {
		List<Program> list = this.passes.get(pass);
		if (list == null) return;
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, FRAME_BINDING, ((GlBuffer) frame).handle());
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, DRAW_BINDING, ((GlBuffer) draw).handle());
		for (Program p : list) {
			GlStateManager._glUseProgram(p.id);
			for (int i = 0; i < p.textures.size(); i++) {
				PackTextures.Bound bound = textures.apply(p.textures.get(i));
				GlStateManager._activeTexture(GL13C.GL_TEXTURE0 + FIRST_UNIT + i);
				if (bound == null) {
					GlStateManager._bindTexture(0);
					GL33C.glBindSampler(FIRST_UNIT + i, 0);
				} else {
					GlTextureView view = (GlTextureView) bound.view();
					GlStateManager._bindTexture(view.glId());
					GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_BASE_LEVEL, view.baseMipLevel());
					GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, view.baseMipLevel() + view.mipLevels() - 1);
					GL33C.glBindSampler(FIRST_UNIT + i, ((GlSampler) bound.sampler()).getId());
				}
			}
			GlStateManager._activeTexture(GL13C.GL_TEXTURE0);
			for (ColorImage image : p.colorImages) bind(image, targets, shadowMap);
			int x, y, z;
			if (p.groups != null) {
				x = p.groups[0];
				y = p.groups[1];
				z = p.groups[2];
			} else {
				x = ceilDiv(Math.max(1, (int) Math.ceil(width * p.renderScale[0])), p.local[0]);
				y = ceilDiv(Math.max(1, (int) Math.ceil(height * p.renderScale[1])), p.local[1]);
				z = 1;
			}
			if (x > 0 && y > 0 && z > 0) GL43C.glDispatchCompute(x, y, z);
			GL42C.glMemoryBarrier(PackStorage.BARRIER_BITS);
		}
		GlStateManager._glUseProgram(0);
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, FRAME_BINDING, 0);
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, DRAW_BINDING, 0);
	}

	private static void bind(ColorImage image, PackTargets targets, @Nullable ShadowMap shadowMap) {
		int texture = 0;
		int format = GL11C.GL_RGBA8;
		if (!image.shadow()) {
			if (targets.has(image.buffer())) {
				texture = ((GlTextureView) targets.read(image.buffer())).glId();
				format = GlConst.toGlInternalId(targets.format(image.buffer()));
			}
		} else if (shadowMap != null && shadowMap.color(image.buffer()) instanceof GlTextureView view) {
			texture = view.glId();
			format = GlConst.toGlInternalId(shadowMap.format(image.buffer()));
		}
		GL42C.glBindImageTexture(image.unit(), texture, 0, false, 0, GL15C.GL_READ_WRITE, format);
	}

	private static int ceilDiv(int a, int b) {
		return (a + b - 1) / b;
	}

	@Override
	public void close() {
		for (List<Program> list : this.passes.values()) for (Program p : list) GL20C.glDeleteProgram(p.id);
		this.passes.clear();
	}
}
