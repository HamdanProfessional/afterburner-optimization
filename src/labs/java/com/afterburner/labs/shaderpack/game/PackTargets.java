package com.afterburner.labs.shaderpack.game;

import com.afterburner.labs.shaderpack.PackBufferSpec;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import java.nio.IntBuffer;
import java.util.List;
import java.util.Map;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL44C;
import org.lwjgl.system.MemoryStack;

final class PackTargets implements AutoCloseable {
	static final int BUFFERS = 16;
	private static final int COLOR_USAGE = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING
		| GpuTexture.USAGE_RENDER_ATTACHMENT;
	private static final String[] LEGACY = {"gcolor", "gdepth", "gnormal", "composite", "gaux1", "gaux2", "gaux3", "gaux4"};

	private final boolean[] used;
	private final GpuFormat[] formats = new GpuFormat[BUFFERS];
	private int mipReadFbo, mipDrawFbo;
	private final boolean[] clear = new boolean[BUFFERS];
	private final Vector4f[] clearColors = new Vector4f[BUFFERS];
	private final GpuTexture[][] textures = new GpuTexture[BUFFERS][];
	private final GpuTextureView[][] views = new GpuTextureView[BUFFERS][];
	private final GpuTextureView[][] mipViews = new GpuTextureView[BUFFERS][];
	private final boolean[] mipped = new boolean[BUFFERS];
	private final boolean[][] mipStale = new boolean[BUFFERS][2];
	private final boolean[] integer = new boolean[BUFFERS];
	private final PackBufferSpec.@Nullable Size[] sizes = new PackBufferSpec.Size[BUFFERS];
	private final int[] widths = new int[BUFFERS], heights = new int[BUFFERS];
	private final int[] current = new int[BUFFERS];
	int width;
	int height;
	private @Nullable GpuTexture depth;
	private @Nullable GpuTextureView depthView;
	private @Nullable GpuTexture depthNoTranslucents;
	private @Nullable GpuTextureView depthNoTranslucentsView;
	private @Nullable GpuTexture depthNoHand;
	private @Nullable GpuTextureView depthNoHandView;
	private @Nullable GpuTexture farDepth;
	private @Nullable GpuTextureView farDepthView;
	private boolean farDepthDirty;
	private @Nullable GpuTexture farDepthSolid, farDepthFloor;
	private @Nullable GpuTextureView farDepthSolidView, farDepthFloorView;

	PackTargets(boolean[] used, Map<String, String> consts, PackBufferSpec.@Nullable Size[] sizes, int mipMask, int width, int height,
			List<String> warnings) {
		this.used = used;
		for (int b = 0; b < BUFFERS; b++) {
			if (!used[b]) continue;
			String format = setting(consts, b, "Format");
			PackBufferSpec.Format spec = format == null ? null : PackBufferSpec.format(format);
			if (format != null && spec == null) warnings.add("colortex" + b + "Format = " + format + ": not a buffer format, RGBA8 is used");
			this.formats[b] = spec == null ? GpuFormat.RGBA8_UNORM : GpuFormat.valueOf(spec.gpu());
			this.integer[b] = spec != null && spec.integer();
			this.mipped[b] = (mipMask >> b & 1) != 0 && PackBufferSpec.canMip(spec);
			if ((mipMask >> b & 1) != 0 && !this.mipped[b]) warnings.add("colortex" + b + "MipmapEnabled: " + format + " is an integer format, which has no mip levels");
			if (sizes != null) this.sizes[b] = sizes[b];
			this.clear[b] = !"false".equals(setting(consts, b, "Clear"));
			String color = setting(consts, b, "ClearColor");
			this.clearColors[b] = color != null ? vec4(color) : b == 1 ? new Vector4f(1, 1, 1, 1) : new Vector4f(0, 0, 0, 0);
		}
		this.create(width, height);
	}

	private static @Nullable String setting(Map<String, String> consts, int buffer, String what) {
		String value = consts.get("colortex" + buffer + what);
		if (value == null && buffer < LEGACY.length) value = consts.get(LEGACY[buffer] + what);
		return value;
	}

	static GpuFormat format(String name) {
		PackBufferSpec.Format f = PackBufferSpec.format(name);
		return f == null ? GpuFormat.RGBA8_UNORM : GpuFormat.valueOf(f.gpu());
	}

	static Vector4f vec4(String text) {
		String inner = text.replaceAll("^\\s*vec[234]\\s*\\(|\\)\\s*$", "");
		String[] parts = inner.split(",");
		float[] v = {0, 0, 0, 1};
		int n = Math.min(parts.length, 4);
		for (int i = 0; i < 4; i++) {
			String part = parts.length == 1 ? parts[0] : i < n ? parts[i] : null;
			if (part == null) continue;
			Float f = parse(part);
			if (f == null) return new Vector4f();
			v[i] = f;
		}
		return new Vector4f(v[0], v[1], v[2], v[3]);
	}

	private static @Nullable Float parse(String part) {
		String t = part.strip().replaceAll("[fF]$", "");
		if (t.isEmpty()) return null;
		try {
			return Float.parseFloat(t);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void create(int width, int height) {
		GpuDevice device = RenderSystem.getDevice();
		this.width = width;
		this.height = height;
		for (int b = 0; b < BUFFERS; b++) {
			if (!this.used[b]) continue;
			PackBufferSpec.Size size = this.sizes[b];
			int w = size == null ? width : size.width(width);
			int h = size == null ? height : size.height(height);
			this.widths[b] = w;
			this.heights[b] = h;
			int levels = this.mipped[b] ? PackBufferSpec.mipLevels(w, h) : 1;
			this.textures[b] = new GpuTexture[2];
			this.views[b] = new GpuTextureView[2];
			this.mipViews[b] = levels > 1 ? new GpuTextureView[2] : null;
			for (int i = 0; i < 2; i++) {
				this.textures[b][i] = device.createTexture("Afterburner colortex" + b + (i == 0 ? "" : " (alt)"), COLOR_USAGE, this.formats[b], w, h, 1,
					levels);
				this.views[b][i] = levels > 1 ? device.createTextureView(this.textures[b][i], 0, 1) : device.createTextureView(this.textures[b][i]);
				if (levels > 1) this.mipViews[b][i] = device.createTextureView(this.textures[b][i], 0, levels);
				this.mipStale[b][i] = false;
				if (levels > 1) this.generateMips(b, i);
			}
			this.current[b] = 0;
		}
		this.depth = device.createTexture("Afterburner depthtex0", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.depthView = device.createTextureView(this.depth);
		this.depthNoTranslucents = device.createTexture("Afterburner depthtex1", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.depthNoTranslucentsView = device.createTextureView(this.depthNoTranslucents);
		this.depthNoHand = device.createTexture("Afterburner depthtex2", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.depthNoHandView = device.createTextureView(this.depthNoHand);
		this.farDepth = device.createTexture("Afterburner dhDepthTex", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.farDepthView = device.createTextureView(this.farDepth);
		this.farDepthSolid = device.createTexture("Afterburner dhDepthTex1", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.farDepthSolidView = device.createTextureView(this.farDepthSolid);
		this.farDepthFloor = device.createTexture("Afterburner dhDepthTex1 (floor)", COLOR_USAGE, GpuFormat.D32_FLOAT, width, height, 1, 1);
		this.farDepthFloorView = device.createTextureView(this.farDepthFloor);
		CommandEncoder encoder = device.createCommandEncoder();
		for (int b = 0; b < BUFFERS; b++) {
			if (!this.used[b]) continue;
			for (GpuTexture t : this.textures[b]) this.clearTexture(encoder, t, b, this.clearColors[b]);
		}
		encoder.clearDepthTexture(this.depthNoTranslucents, 1.0);
		encoder.clearDepthTexture(this.depthNoHand, 1.0);
		encoder.clearDepthTexture(this.farDepth, 1.0);
		encoder.clearDepthTexture(this.farDepthSolid, 1.0);
		encoder.clearDepthTexture(this.farDepthFloor, 1.0);
		this.farDepthDirty = false;
	}

	void resize(int width, int height) {
		if (width == this.width && height == this.height) return;
		this.release();
		this.create(width, height);
	}

	boolean has(int buffer) {
		return buffer >= 0 && buffer < BUFFERS && this.used[buffer];
	}

	GpuFormat format(int buffer) {
		return this.formats[buffer];
	}

	GpuTextureView read(int buffer) {
		return this.views[buffer][this.current[buffer]];
	}

	GpuTextureView write(int buffer) {
		return this.views[buffer][1 - this.current[buffer]];
	}

	void flip(int buffer) {
		this.current[buffer] = 1 - this.current[buffer];
	}

	int width(int buffer) {
		return this.widths[buffer];
	}

	int height(int buffer) {
		return this.heights[buffer];
	}

	boolean mipped(int buffer) {
		return this.mipped[buffer];
	}

	void drawn(int[] buffers, boolean latest) {
		for (int b : buffers) {
			if (b >= 0 && b < BUFFERS && this.mipped[b]) this.mipStale[b][latest ? this.current[b] : 1 - this.current[b]] = true;
		}
	}

	GpuTextureView sampled(int buffer, boolean other, boolean mips) {
		int i = other ? 1 - this.current[buffer] : this.current[buffer];
		if (!mips || this.mipViews[buffer] == null) return this.views[buffer][i];
		if (this.mipStale[buffer][i]) this.generateMips(buffer, i);
		return this.mipViews[buffer][i];
	}

	private void generateMips(int buffer, int index) {
		this.mipStale[buffer][index] = false;
		int id = ((GlTexture) this.textures[buffer][index]).glId();
		int levels = this.textures[buffer][index].getMipLevels();
		if (this.mipReadFbo == 0) {
			this.mipReadFbo = GL30C.glGenFramebuffers();
			this.mipDrawFbo = GL30C.glGenFramebuffers();
		}
		openLevels(this.textures[buffer][index]);
		int read = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int draw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, this.mipReadFbo);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, this.mipDrawFbo);
		int w = this.widths[buffer], h = this.heights[buffer];
		for (int level = 1; level < levels; level++) {
			int nextW = Math.max(1, w >> 1), nextH = Math.max(1, h >> 1);
			GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, id, level - 1);
			GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, id, level);
			GL30C.glBlitFramebuffer(0, 0, w, h, 0, 0, nextW, nextH, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_LINEAR);
			w = nextW;
			h = nextH;
		}
		GL30C.glFramebufferTexture2D(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, 0, 0);
		GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, 0, 0);
		GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, read);
		GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, draw);
	}

	int[] area(int[] buffers, PackBufferSpec.Viewport viewport) {
		int w = Integer.MAX_VALUE, h = Integer.MAX_VALUE;
		for (int b : buffers) {
			if (b < 0 || b >= BUFFERS || !this.used[b]) continue;
			w = Math.min(w, this.widths[b]);
			h = Math.min(h, this.heights[b]);
		}
		if (w == Integer.MAX_VALUE) {
			w = this.width;
			h = this.height;
		}
		return viewport.area(w, h);
	}

	private void clearTexture(CommandEncoder encoder, GpuTexture texture, int buffer, Vector4f color) {
		if (this.integer[buffer] && integerClear(texture, buffer, color)) return;
		openLevels(texture);
		encoder.clearColorTexture(texture, color);
	}

	private static void openLevels(GpuTexture texture) {
		if (texture.getMipLevels() <= 1) return;
		GlStateManager._bindTexture(((GlTexture) texture).glId());
		GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_BASE_LEVEL, 0);
		GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, texture.getMipLevels() - 1);
	}

	private boolean integerClear(GpuTexture texture, int buffer, Vector4f color) {
		var caps = GL.getCapabilities();
		if (!caps.OpenGL44 && !caps.GL_ARB_clear_texture) return false;
		String name = this.formats[buffer].name();
		int external = name.startsWith("RGBA") || name.startsWith("RGB10A2") ? GL30C.GL_RGBA_INTEGER : name.startsWith("RG") ? GL30C.GL_RG_INTEGER
			: GL30C.GL_RED_INTEGER;
		boolean signed = name.endsWith("_SINT");
		try (MemoryStack stack = MemoryStack.stackPush()) {
			IntBuffer data = stack.ints((int) color.x, (int) color.y, (int) color.z, (int) color.w);
			GL44C.glClearTexImage(((GlTexture) texture).glId(), 0, external, signed ? GL11C.GL_INT : GL11C.GL_UNSIGNED_INT, data);
		}
		return true;
	}

	boolean owns(GpuTextureView view) {
		if (view == this.depthView) return true;
		for (int b = 0; b < BUFFERS; b++) {
			if (this.used[b] && (view == this.views[b][0] || view == this.views[b][1]
				|| this.mipViews[b] != null && (view == this.mipViews[b][0] || view == this.mipViews[b][1]))) return true;
		}
		return false;
	}

	GpuTextureView depth() {
		return this.depthView;
	}

	GpuTextureView depthNoTranslucents() {
		return this.depthNoTranslucentsView;
	}

	GpuTextureView depthNoHand() {
		return this.depthNoHandView;
	}

	GpuTextureView farDepth() {
		return this.farDepthView;
	}

	GpuTextureView farDepthSolid() {
		return this.farDepthSolidView;
	}

	GpuTextureView farDepthFloor() {
		return this.farDepthFloorView;
	}

	void clear(CommandEncoder encoder, Vector4f fog) {
		encoder.clearDepthTexture(this.depth, 1.0);
		if (this.farDepthDirty || !Shaderpacks.cheapCopies()) {
			encoder.clearDepthTexture(this.farDepth, 1.0);
			encoder.clearDepthTexture(this.farDepthSolid, 1.0);
			this.farDepthDirty = false;
		}
		for (int b = 0; b < BUFFERS; b++) {
			if (!this.used[b] || !this.clear[b]) continue;
			this.clearTexture(encoder, this.textures[b][this.current[b]], b, b == 0 && this.clearColors[b].lengthSquared() == 0 ? fog : this.clearColors[b]);
			this.mipStale[b][this.current[b]] = false;
		}
	}

	void farDepthWillBeWritten() {
		this.farDepthDirty = true;
	}

	void copyDepth(CommandEncoder encoder, boolean toNoHand) {
		GpuTexture target = toNoHand ? this.depthNoHand : this.depthNoTranslucents;
		encoder.copyTextureToTexture(this.depth, target, 0, 0, 0, 0, 0, this.width, this.height);
	}

	void copyFarDepth(CommandEncoder encoder, boolean toFloor) {
		GpuTexture from = toFloor ? this.farDepthSolid : this.farDepth;
		encoder.copyTextureToTexture(from, toFloor ? this.farDepthFloor : this.farDepthSolid, 0, 0, 0, 0, 0, this.width, this.height);
	}

	private void release() {
		for (int b = 0; b < BUFFERS; b++) {
			if (this.textures[b] == null) continue;
			for (int i = 0; i < 2; i++) {
				if (this.mipViews[b] != null) this.mipViews[b][i].close();
				this.views[b][i].close();
				this.textures[b][i].close();
			}
			this.textures[b] = null;
			this.views[b] = null;
			this.mipViews[b] = null;
		}
		for (GpuTextureView v : new GpuTextureView[] {this.depthView, this.depthNoTranslucentsView, this.depthNoHandView, this.farDepthView,
				this.farDepthSolidView, this.farDepthFloorView}) {
			if (v != null) v.close();
		}
		for (GpuTexture t : new GpuTexture[] {this.depth, this.depthNoTranslucents, this.depthNoHand, this.farDepth, this.farDepthSolid,
				this.farDepthFloor}) {
			if (t != null) t.close();
		}
	}

	@Override
	public void close() {
		this.release();
		if (this.mipReadFbo != 0) {
			GL30C.glDeleteFramebuffers(this.mipReadFbo);
			GL30C.glDeleteFramebuffers(this.mipDrawFbo);
			this.mipReadFbo = 0;
			this.mipDrawFbo = 0;
		}
	}
}
