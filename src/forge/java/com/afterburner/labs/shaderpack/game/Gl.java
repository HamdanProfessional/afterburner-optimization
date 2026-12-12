package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.PackBlending;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.ARBParallelShaderCompile;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.KHRParallelShaderCompile;
import org.lwjgl.system.MemoryStack;

public final class Gl {
	static final int SETUP_UNIT = 12;
	static final int FIRST_UNIT = 13;
	static final int FRAME_BINDING = 0, DRAW_BINDING = 1, UPSCALE_BINDING = 2;
	private static final int UNIFORM_BINDINGS = 8;
	private static final int COMPLETION_STATUS = 0x91B1;
	private static final Pattern LOG_LINE = Pattern.compile("(?<![\\w.])0[:(](\\d+)\\)?");

	private static int units = -1;
	private static int[] unitTargets = new int[0];
	private static int[] unitTextures = new int[0];
	private static int rawActive = -1;
	private static final int[] uniformBuffers = new int[UNIFORM_BINDINGS];
	private static int drawFramebuffer;
	private static int emptyArray;
	private static int scratchRead, scratchDraw;
	private static @Nullable Boolean clearTexture, copyImage, parallel;

	private Gl() {
	}

	private static GLCapabilities caps() {
		return GL.getCapabilities();
	}

	static boolean clearsTextures() {
		if (clearTexture == null) clearTexture = caps().OpenGL44 || caps().GL_ARB_clear_texture;
		return clearTexture;
	}

	static boolean copiesImages() {
		if (copyImage == null) copyImage = caps().OpenGL43 || caps().GL_ARB_copy_image;
		return copyImage;
	}

	static boolean compilesInParallel() {
		if (parallel == null) {
			GLCapabilities caps = caps();
			if (caps.GL_KHR_parallel_shader_compile) {
				KHRParallelShaderCompile.glMaxShaderCompilerThreadsKHR(0xFFFFFFFF);
				parallel = true;
			} else if (caps.GL_ARB_parallel_shader_compile) {
				ARBParallelShaderCompile.glMaxShaderCompilerThreadsARB(0xFFFFFFFF);
				parallel = true;
			} else {
				parallel = false;
			}
		}
		return parallel;
	}

	static int units() {
		if (units < 0) {
			units = GL11C.glGetInteger(GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS);
			unitTargets = new int[units];
			unitTextures = new int[units];
			Arrays.fill(unitTextures, -1);
		}
		return units;
	}

	static void bindUnit(int unit, int target, int texture) {
		if (unit >= units() || unit < SETUP_UNIT) return;
		if (unitTextures[unit] == texture && unitTargets[unit] == target) return;
		if (rawActive != unit) {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit);
			rawActive = unit;
		}
		GL11C.glBindTexture(target, texture);
		unitTargets[unit] = target;
		unitTextures[unit] = texture;
	}

	static void restoreActiveTexture() {
		if (rawActive < 0) return;
		GL13C.glActiveTexture(GlStateManager._getActiveTexture());
		rawActive = -1;
	}

	static void forgetBindings() {
		units();
		Arrays.fill(unitTextures, -1);
		Arrays.fill(uniformBuffers, -1);
	}

	private static void setup(int target, int texture) {
		units();
		unitTextures[SETUP_UNIT] = -1;
		bindUnit(SETUP_UNIT, target, texture);
		if (rawActive != SETUP_UNIT) {
			GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + SETUP_UNIT);
			rawActive = SETUP_UNIT;
		}
	}

	record Format(int internal, int format, int type, Kind kind, int components) {
		enum Kind {
			FLOAT,
			INT,
			UINT,
			DEPTH
		}

		static final Format RGBA8 = new Format(GL11C.GL_RGBA8, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, Kind.FLOAT, 4);
		static final Format DEPTH = new Format(GL30C.GL_DEPTH_COMPONENT32F, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, Kind.DEPTH, 1);

		boolean integer() {
			return this.kind == Kind.INT || this.kind == Kind.UINT;
		}

		boolean depth() {
			return this.kind == Kind.DEPTH;
		}
	}

	private static Format floats(int internal, int components) {
		return new Format(internal, layout(components, false), GL11C.GL_FLOAT, Format.Kind.FLOAT, components);
	}

	private static Format ints(int internal, int components, boolean unsigned) {
		return new Format(internal, layout(components, true), unsigned ? GL11C.GL_UNSIGNED_INT : GL11C.GL_INT,
			unsigned ? Format.Kind.UINT : Format.Kind.INT, components);
	}

	private static int layout(int components, boolean integer) {
		return switch (components) {
			case 1 -> integer ? GL30C.GL_RED_INTEGER : GL11C.GL_RED;
			case 2 -> integer ? GL30C.GL_RG_INTEGER : GL30C.GL_RG;
			case 3 -> integer ? GL30C.GL_RGB_INTEGER : GL11C.GL_RGB;
			default -> integer ? GL30C.GL_RGBA_INTEGER : GL11C.GL_RGBA;
		};
	}

	static Format format(String name) {
		return switch (name.strip().toUpperCase(Locale.ROOT)) {
			case "R8" -> floats(GL30C.GL_R8, 1);
			case "RG8" -> floats(GL30C.GL_RG8, 2);
			case "R8_SNORM" -> floats(GL31C.GL_R8_SNORM, 1);
			case "RG8_SNORM" -> floats(GL31C.GL_RG8_SNORM, 2);
			case "RGB8_SNORM", "RGBA8_SNORM" -> floats(GL31C.GL_RGBA8_SNORM, 4);
			case "R16" -> floats(GL30C.GL_R16, 1);
			case "RG16" -> floats(GL30C.GL_RG16, 2);
			case "RGB16", "RGBA16" -> floats(GL11C.GL_RGBA16, 4);
			case "R16_SNORM" -> floats(GL31C.GL_R16_SNORM, 1);
			case "RG16_SNORM" -> floats(GL31C.GL_RG16_SNORM, 2);
			case "RGB16_SNORM", "RGBA16_SNORM" -> floats(GL31C.GL_RGBA16_SNORM, 4);
			case "R16F" -> floats(GL30C.GL_R16F, 1);
			case "RG16F" -> floats(GL30C.GL_RG16F, 2);
			case "RGB16F", "RGBA16F", "RGB9_E5" -> floats(GL30C.GL_RGBA16F, 4);
			case "R32F" -> floats(GL30C.GL_R32F, 1);
			case "RG32F" -> floats(GL30C.GL_RG32F, 2);
			case "RGB32F", "RGBA32F" -> floats(GL30C.GL_RGBA32F, 4);
			case "R11F_G11F_B10F" -> floats(GL30C.GL_R11F_G11F_B10F, 3);
			case "RGB10_A2" -> floats(GL11C.GL_RGB10_A2, 4);
			case "R8I" -> ints(GL30C.GL_R8I, 1, false);
			case "RG8I" -> ints(GL30C.GL_RG8I, 2, false);
			case "RGB8I", "RGBA8I" -> ints(GL30C.GL_RGBA8I, 4, false);
			case "R8UI" -> ints(GL30C.GL_R8UI, 1, true);
			case "RG8UI" -> ints(GL30C.GL_RG8UI, 2, true);
			case "RGB8UI", "RGBA8UI" -> ints(GL30C.GL_RGBA8UI, 4, true);
			case "R16I" -> ints(GL30C.GL_R16I, 1, false);
			case "RG16I" -> ints(GL30C.GL_RG16I, 2, false);
			case "RGB16I", "RGBA16I" -> ints(GL30C.GL_RGBA16I, 4, false);
			case "R16UI" -> ints(GL30C.GL_R16UI, 1, true);
			case "RG16UI" -> ints(GL30C.GL_RG16UI, 2, true);
			case "RGB16UI", "RGBA16UI" -> ints(GL30C.GL_RGBA16UI, 4, true);
			case "R32I" -> ints(GL30C.GL_R32I, 1, false);
			case "RG32I" -> ints(GL30C.GL_RG32I, 2, false);
			case "RGB32I", "RGBA32I" -> ints(GL30C.GL_RGBA32I, 4, false);
			case "R32UI" -> ints(GL30C.GL_R32UI, 1, true);
			case "RG32UI" -> ints(GL30C.GL_RG32UI, 2, true);
			case "RGB32UI", "RGBA32UI" -> ints(GL30C.GL_RGBA32UI, 4, true);
			default -> Format.RGBA8;
		};
	}

	static int texture(Format format, int width, int height, boolean nearest, boolean repeat) {
		int id = GL11C.glGenTextures();
		setup(GL11C.GL_TEXTURE_2D, id);
		int filter = nearest || format.depth() || format.integer() ? GL11C.GL_NEAREST : GL11C.GL_LINEAR;
		int wrap = repeat ? GL11C.GL_REPEAT : GL12C.GL_CLAMP_TO_EDGE;
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, filter);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, filter);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, wrap);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, wrap);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		if (format.depth()) GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL14C.GL_TEXTURE_COMPARE_MODE, GL11C.GL_NONE);
		GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
		GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, format.internal(), width, height, 0, format.format(), format.type(), (ByteBuffer) null);
		restoreActiveTexture();
		return id;
	}

	static int texture(int width, int height, IntBuffer pixels, boolean linear, boolean repeat) {
		int id = texture(Format.RGBA8, width, height, !linear, repeat);
		setup(GL11C.GL_TEXTURE_2D, id);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
		restoreActiveTexture();
		return id;
	}

	static int rawTexture(int target, int internal, int[] size, int format, int type, ByteBuffer data, boolean linear, boolean repeat) {
		int id = GL11C.glGenTextures();
		setup(target, id);
		int filter = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
		int wrap = repeat && target != GL31C.GL_TEXTURE_RECTANGLE ? GL11C.GL_REPEAT : GL12C.GL_CLAMP_TO_EDGE;
		GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MIN_FILTER, filter);
		GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_MAG_FILTER, filter);
		GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_S, wrap);
		GL11C.glTexParameteri(target, GL11C.GL_TEXTURE_WRAP_T, wrap);
		GL11C.glTexParameteri(target, GL12C.GL_TEXTURE_WRAP_R, wrap);
		if (target != GL31C.GL_TEXTURE_RECTANGLE) GL11C.glTexParameteri(target, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
		GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
		GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
		GL11C.glPixelStorei(GL12C.GL_UNPACK_IMAGE_HEIGHT, 0);
		GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_IMAGES, 0);
		switch (target) {
			case GL11C.GL_TEXTURE_1D -> GL11C.glTexImage1D(target, 0, internal, size[0], 0, format, type, data);
			case GL12C.GL_TEXTURE_3D -> GL12C.glTexImage3D(target, 0, internal, size[0], size[1], size[2], 0, format, type, data);
			default -> GL11C.glTexImage2D(target, 0, internal, size[0], size[1], 0, format, type, data);
		}
		GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
		restoreActiveTexture();
		return id;
	}

	static void sampling(int texture, boolean linear, boolean repeat) {
		setup(GL11C.GL_TEXTURE_2D, texture);
		int filter = linear ? GL11C.GL_LINEAR : GL11C.GL_NEAREST;
		int wrap = repeat ? GL11C.GL_REPEAT : GL12C.GL_CLAMP_TO_EDGE;
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, filter);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, filter);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, wrap);
		GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, wrap);
		restoreActiveTexture();
	}

	public static int colorTexture(int width, int height) {
		return texture(Format.RGBA8, width, height, true, false);
	}

	public static int depthTexture(int width, int height) {
		return texture(Format.DEPTH, width, height, true, false);
	}

	private static int texturesDeleted;

	public static void deleteTexture(int texture) {
		if (texture <= 0) return;
		units();
		for (int u = 0; u < units; u++) {
			if (unitTextures[u] == texture) unitTextures[u] = -1;
		}
		GL11C.glDeleteTextures(texture);
		texturesDeleted++;
	}

	static void clear(int texture, Format format, float r, float g, float b, float a) {
		if (clearsTextures()) {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				if (format.integer()) {
					GL44C.glClearTexImage(texture, 0, GL30C.GL_RGBA_INTEGER, format.type(), stack.ints(Math.round(r), Math.round(g), Math.round(b), Math.round(a)));
				} else {
					GL44C.glClearTexImage(texture, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, stack.floats(r, g, b, a));
				}
			}
			return;
		}
		withScratch(texture, false, () -> {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				switch (format.kind()) {
					case INT -> GL30C.glClearBufferiv(GL11C.GL_COLOR, 0, stack.ints(Math.round(r), Math.round(g), Math.round(b), Math.round(a)));
					case UINT -> GL30C.glClearBufferuiv(GL11C.GL_COLOR, 0, stack.ints(Math.round(r), Math.round(g), Math.round(b), Math.round(a)));
					default -> GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, stack.floats(r, g, b, a));
				}
			}
		});
	}

	static void clearDepth(int texture, float depth) {
		if (clearsTextures()) {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				GL44C.glClearTexImage(texture, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_FLOAT, stack.floats(depth));
			}
			return;
		}
		withScratch(texture, true, () -> {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				GL30C.glClearBufferfv(GL11C.GL_DEPTH, 0, stack.floats(depth));
			}
		});
	}

	private static void withScratch(int texture, boolean depth, Runnable clear) {
		if (scratchDraw == 0) scratchDraw = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, scratchDraw);
		attachOnly(GL30C.GL_FRAMEBUFFER, texture, depth);
		GlStateManager._colorMask(true, true, true, true);
		GlStateManager._depthMask(true);
		GlStateManager._disableScissorTest();
		clear.run();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, drawFramebuffer);
	}

	private static void attachOnly(int target, int texture, boolean depth) {
		GL30C.glFramebufferTexture2D(target, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, depth ? 0 : texture, 0);
		GL30C.glFramebufferTexture2D(target, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth ? texture : 0, 0);
		if (target == GL30C.GL_READ_FRAMEBUFFER) GL11C.glReadBuffer(depth ? GL11C.GL_NONE : GL30C.GL_COLOR_ATTACHMENT0);
		else GL20C.glDrawBuffers(depth ? GL11C.GL_NONE : GL30C.GL_COLOR_ATTACHMENT0);
	}

	static void copy(int from, int to, int width, int height, boolean depth) {
		if (copiesImages()) {
			GL43C.glCopyImageSubData(from, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, to, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
			return;
		}
		if (scratchRead == 0) scratchRead = GL30C.glGenFramebuffers();
		if (scratchDraw == 0) scratchDraw = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, scratchRead);
		attachOnly(GL30C.GL_READ_FRAMEBUFFER, from, depth);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, scratchDraw);
		attachOnly(GL30C.GL_DRAW_FRAMEBUFFER, to, depth);
		GlStateManager._disableScissorTest();
		GL30C.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, depth ? GL11C.GL_DEPTH_BUFFER_BIT : GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, drawFramebuffer);
	}

	static void blit(int from, int fromWidth, int fromHeight, int to, int toWidth, int toHeight) {
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, from);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to);
		GlStateManager._disableScissorTest();
		GL30C.glBlitFramebuffer(0, 0, fromWidth, fromHeight, 0, 0, toWidth, toHeight, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_LINEAR);
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, drawFramebuffer);
	}

	public static void boundByGame(int target, int id) {
		if (target == GL30C.GL_FRAMEBUFFER || target == GL30C.GL_DRAW_FRAMEBUFFER) drawFramebuffer = id;
	}

	public static int drawFramebuffer() {
		return drawFramebuffer;
	}

	public static void bindFramebuffer(int id) {
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, id);
		drawFramebuffer = id;
	}

	public static void viewport(int width, int height) {
		GlStateManager._viewport(0, 0, width, height);
	}

	public static int framebuffer(int color, int depth) {
		int previous = drawFramebuffer;
		int id = GL30C.glGenFramebuffers();
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, id);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, color, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, depth, 0);
		GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, previous);
		return id;
	}

	public static void deleteFramebuffer(int id) {
		if (id != 0) GL30C.glDeleteFramebuffers(id);
	}

	static final class Framebuffer implements AutoCloseable {
		final int id;
		private final int[] colors = new int[16];
		private int depth = -1;
		private int @Nullable [] drawn;
		private int seen;

		Framebuffer() {
			this.id = GL30C.glGenFramebuffers();
			Arrays.fill(this.colors, -1);
		}

		Framebuffer bind() {
			if (drawFramebuffer != this.id) bindFramebuffer(this.id);
			return this;
		}

		Framebuffer color(int index, int texture) {
			this.forgetIfDeleted();
			if (index >= this.colors.length || this.colors[index] == texture) return this;
			this.colors[index] = texture;
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0 + index, GL11C.GL_TEXTURE_2D, texture, 0);
			return this;
		}

		Framebuffer depth(int texture) {
			this.forgetIfDeleted();
			if (this.depth == texture) return this;
			this.depth = texture;
			GL30C.glFramebufferTexture2D(GL30C.GL_FRAMEBUFFER, GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, texture, 0);
			return this;
		}

		private void forgetIfDeleted() {
			if (this.seen == texturesDeleted) return;
			this.seen = texturesDeleted;
			Arrays.fill(this.colors, -1);
			this.depth = -1;
		}

		Framebuffer drawBuffers(int[] attachments) {
			if (Arrays.equals(this.drawn, attachments)) return this;
			this.drawn = attachments.clone();
			try (MemoryStack stack = MemoryStack.stackPush()) {
				IntBuffer buffers = stack.mallocInt(Math.max(1, attachments.length));
				for (int a : attachments) buffers.put(a < 0 ? GL11C.GL_NONE : GL30C.GL_COLOR_ATTACHMENT0 + a);
				if (attachments.length == 0) buffers.put(GL11C.GL_NONE);
				buffers.flip();
				GL20C.glDrawBuffers(buffers);
			}
			return this;
		}

		@Override
		public void close() {
			if (drawFramebuffer == this.id) bindFramebuffer(0);
			GL30C.glDeleteFramebuffers(this.id);
		}
	}

	static int[] all(int n) {
		int[] a = new int[n];
		for (int i = 0; i < n; i++) a[i] = i;
		return a;
	}

	static final class Program implements AutoCloseable {
		final String label;
		final int id;
		private final int[] shaders;
		private final IntFunction<String> vertexOrigin, fragmentOrigin;
		private final @Nullable Consumer<Program> linked;
		private boolean checked;
		private @Nullable String error;

		private Program(String label, int[] shaders, IntFunction<String> vertexOrigin, IntFunction<String> fragmentOrigin,
				@Nullable Consumer<Program> linked) {
			this.label = label;
			this.id = GL20C.glCreateProgram();
			this.shaders = shaders;
			this.vertexOrigin = vertexOrigin;
			this.fragmentOrigin = fragmentOrigin;
			this.linked = linked;
		}

		boolean done() {
			if (this.checked) return true;
			return !compilesInParallel() || GL20C.glGetProgrami(this.id, COMPLETION_STATUS) != GL11C.GL_FALSE;
		}

		boolean ready() {
			if (!this.checked) this.check();
			return this.error == null;
		}

		@Nullable String error() {
			if (!this.checked) this.check();
			return this.error;
		}

		private void check() {
			this.checked = true;
			StringBuilder log = new StringBuilder();
			for (int i = 0; i < this.shaders.length; i++) {
				int s = this.shaders[i];
				if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == GL11C.GL_FALSE) {
					IntFunction<String> origin = i == 0 ? this.vertexOrigin : this.fragmentOrigin;
					log.append(i == 0 ? "vertex: " : "fragment: ").append(mapLog(GL20C.glGetShaderInfoLog(s), origin)).append('\n');
				}
			}
			if (log.isEmpty() && GL20C.glGetProgrami(this.id, GL20C.GL_LINK_STATUS) == GL11C.GL_FALSE) {
				log.append("link: ").append(GL20C.glGetProgramInfoLog(this.id)).append('\n');
			}
			for (int s : this.shaders) {
				GL20C.glDetachShader(this.id, s);
				GL20C.glDeleteShader(s);
			}
			if (!log.isEmpty()) {
				this.error = log.toString().strip();
				return;
			}
			if (this.linked != null) {
				int before = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
				GL20C.glUseProgram(this.id);
				this.linked.accept(this);
				GL20C.glUseProgram(before);
			}
		}

		void uniform(String name, int value) {
			int location = GL20C.glGetUniformLocation(this.id, name);
			if (location >= 0) GL20C.glUniform1i(location, value);
		}

		int location(String name) {
			return GL20C.glGetUniformLocation(this.id, name);
		}

		void block(String name, int binding) {
			int index = GL31C.glGetUniformBlockIndex(this.id, name);
			if (index != GL31C.GL_INVALID_INDEX) GL31C.glUniformBlockBinding(this.id, index, binding);
		}

		@Override
		public void close() {
			if (!this.checked) {
				for (int s : this.shaders) {
					GL20C.glDetachShader(this.id, s);
					GL20C.glDeleteShader(s);
				}
				this.checked = true;
			}
			GL20C.glDeleteProgram(this.id);
		}
	}

	static Program program(String label, String vertex, String fragment, @Nullable String[] attributes, IntFunction<String> vertexOrigin,
			IntFunction<String> fragmentOrigin, @Nullable Consumer<Program> linked) {
		compilesInParallel();
		int vs = shader(GL20C.GL_VERTEX_SHADER, vertex);
		int fs = shader(GL20C.GL_FRAGMENT_SHADER, fragment);
		Program p = new Program(label, new int[] {vs, fs}, vertexOrigin, fragmentOrigin, linked);
		GL20C.glAttachShader(p.id, vs);
		GL20C.glAttachShader(p.id, fs);
		for (int i = 0; i < attributes.length; i++) {
			if (attributes[i] != null) GL20C.glBindAttribLocation(p.id, i, attributes[i]);
		}
		GL20C.glLinkProgram(p.id);
		return p;
	}

	static Program compute(String label, String source, IntFunction<String> origin, @Nullable Consumer<Program> linked) {
		compilesInParallel();
		int cs = shader(GL43C.GL_COMPUTE_SHADER, source);
		Program p = new Program(label, new int[] {cs}, origin, origin, linked);
		GL20C.glAttachShader(p.id, cs);
		GL20C.glLinkProgram(p.id);
		return p;
	}

	private static int shader(int type, String source) {
		int s = GL20C.glCreateShader(type);
		GL20C.glShaderSource(s, source);
		GL20C.glCompileShader(s);
		return s;
	}

	private static String mapLog(String log, IntFunction<String> origin) {
		StringBuilder out = new StringBuilder();
		for (String line : log.split("\n")) {
			if (line.isBlank()) continue;
			Matcher m = LOG_LINE.matcher(line);
			if (m.find()) {
				try {
					line = line.substring(0, m.start()) + origin.apply(Integer.parseInt(m.group(1))) + line.substring(m.end());
				} catch (NumberFormatException ignored) {
				}
			}
			if (!out.isEmpty()) out.append("\n  ");
			out.append(line.strip());
		}
		return out.toString();
	}

	static void useProgram(int id) {
		GlStateManager._glUseProgram(id);
		com.afterburner.labs.mixin.shader.ShaderInstanceAccessor.afterburner$setLastProgramId(-1);
	}

	static int uniformBuffer(int size) {
		int id = GL15C.glGenBuffers();
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, id);
		GL15C.glBufferData(GL31C.GL_UNIFORM_BUFFER, Math.max(16, size), GL15C.GL_DYNAMIC_DRAW);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, 0);
		return id;
	}

	static void upload(int buffer, ByteBuffer data) {
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, buffer);
		GL15C.glBufferSubData(GL31C.GL_UNIFORM_BUFFER, 0, data);
		GL15C.glBindBuffer(GL31C.GL_UNIFORM_BUFFER, 0);
	}

	static void bindUniformBuffer(int binding, int buffer) {
		if (binding < UNIFORM_BINDINGS && uniformBuffers[binding] == buffer) return;
		GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, binding, buffer);
		if (binding < UNIFORM_BINDINGS) uniformBuffers[binding] = buffer;
	}

	static void deleteBuffer(int buffer) {
		if (buffer <= 0) return;
		for (int i = 0; i < UNIFORM_BINDINGS; i++) {
			if (uniformBuffers[i] == buffer) uniformBuffers[i] = -1;
		}
		GL15C.glDeleteBuffers(buffer);
	}

	static void drawFullscreen() {
		if (emptyArray == 0) emptyArray = GL30C.glGenVertexArrays();
		GlStateManager._glBindVertexArray(emptyArray);
		BufferUploader.invalidate();
		GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
		GlStateManager._glBindVertexArray(0);
	}

	static void fullscreenState() {
		restoreBlend();
		GlStateManager._disableDepthTest();
		GlStateManager._depthMask(false);
		GlStateManager._disableCull();
		GlStateManager._disableBlend();
		GlStateManager._disableScissorTest();
		GlStateManager._colorMask(true, true, true, true);
	}

	public static void baseline() {
		GlStateManager._enableDepthTest();
		GlStateManager._depthFunc(GL11C.GL_LEQUAL);
		GlStateManager._depthMask(true);
		GlStateManager._enableCull();
		GlStateManager._disableBlend();
		GlStateManager._colorMask(true, true, true, true);
	}

	private static boolean blendOn;
	private static int cachedSrcRgb = GL11C.GL_ONE, cachedDstRgb = GL11C.GL_ZERO, cachedSrcAlpha = GL11C.GL_ONE, cachedDstAlpha = GL11C.GL_ZERO;
	private static int srcRgb = GL11C.GL_ONE, dstRgb = GL11C.GL_ZERO, srcAlpha = GL11C.GL_ONE, dstAlpha = GL11C.GL_ZERO;
	private static boolean blendOverridden;

	public static void gameBlend(boolean on) {
		restoreBlend();
		blendOn = on;
	}

	public static void gameBlendFunc(int src, int dst) {
		restoreBlend();
		if (src != cachedSrcRgb || dst != cachedDstRgb) {
			cachedSrcRgb = src;
			cachedDstRgb = dst;
			srcRgb = src;
			dstRgb = dst;
			srcAlpha = src;
			dstAlpha = dst;
		}
	}

	public static void gameBlendFuncSeparate(int srcColor, int dstColor, int srcA, int dstA) {
		restoreBlend();
		if (srcColor != cachedSrcRgb || dstColor != cachedDstRgb || srcA != cachedSrcAlpha || dstA != cachedDstAlpha) {
			cachedSrcRgb = srcColor;
			cachedDstRgb = dstColor;
			cachedSrcAlpha = srcA;
			cachedDstAlpha = dstA;
			srcRgb = srcColor;
			dstRgb = dstColor;
			srcAlpha = srcA;
			dstAlpha = dstA;
		}
	}

	static boolean blending() {
		return blendOn;
	}

	static void overrideBlend(@Nullable Optional<PackBlending.Factors> all, Optional<PackBlending.Factors> @Nullable [] perAttachment) {
		if (all == null && perAttachment == null) return;
		blendOverridden = true;
		boolean on = blendOn;
		if (all != null) {
			on = all.isPresent();
			if (on) {
				PackBlending.Factors f = all.get();
				GL14C.glBlendFuncSeparate(factor(f.srcColor()), factor(f.dstColor()), factor(f.srcAlpha()), factor(f.dstAlpha()));
			}
			if (on) GL11C.glEnable(GL11C.GL_BLEND);
			else GL11C.glDisable(GL11C.GL_BLEND);
		}
		if (perAttachment != null) {
			for (int i = 0; i < perAttachment.length; i++) {
				Optional<PackBlending.Factors> f = perAttachment[i];
				if (f == null) continue;
				if (f.isPresent()) {
					if (!on) {
						PackBlending.Factors g = f.get();
						GL14C.glBlendFuncSeparate(factor(g.srcColor()), factor(g.dstColor()), factor(g.srcAlpha()), factor(g.dstAlpha()));
					}
					GL30C.glEnablei(GL11C.GL_BLEND, i);
				} else {
					GL30C.glDisablei(GL11C.GL_BLEND, i);
				}
			}
		}
	}

	public static void restoreBlend() {
		if (!blendOverridden) return;
		blendOverridden = false;
		if (blendOn) GL11C.glEnable(GL11C.GL_BLEND);
		else GL11C.glDisable(GL11C.GL_BLEND);
		GL14C.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
	}

	private static int factor(String name) {
		return switch (name) {
			case "ZERO" -> GL11C.GL_ZERO;
			case "ONE" -> GL11C.GL_ONE;
			case "SRC_COLOR" -> GL11C.GL_SRC_COLOR;
			case "ONE_MINUS_SRC_COLOR" -> GL11C.GL_ONE_MINUS_SRC_COLOR;
			case "DST_COLOR" -> GL11C.GL_DST_COLOR;
			case "ONE_MINUS_DST_COLOR" -> GL11C.GL_ONE_MINUS_DST_COLOR;
			case "SRC_ALPHA" -> GL11C.GL_SRC_ALPHA;
			case "ONE_MINUS_SRC_ALPHA" -> GL11C.GL_ONE_MINUS_SRC_ALPHA;
			case "DST_ALPHA" -> GL11C.GL_DST_ALPHA;
			case "ONE_MINUS_DST_ALPHA" -> GL11C.GL_ONE_MINUS_DST_ALPHA;
			case "SRC_ALPHA_SATURATE" -> GL11C.GL_SRC_ALPHA_SATURATE;
			default -> GL11C.GL_ONE;
		};
	}
}
