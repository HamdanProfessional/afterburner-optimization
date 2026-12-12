package com.afterburner.labs.shaderpack.game;

import com.afterburner.Features;
import com.afterburner.client.render.ChunkBatcher;
import com.afterburner.labs.lod.Lod;
import com.afterburner.labs.shaderpack.PackBufferSpec;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackMacros;
import com.afterburner.labs.shaderpack.PackPrograms;
import com.afterburner.labs.shaderpack.PackUniforms;
import com.afterburner.labs.shaderpack.UniformLayout;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PackRenderer implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final int UNRESOLVED = 0, SKIP = -1;

	private record Step(String name, PackPipelines.@Nullable Fullscreen program, Map<Integer, Boolean> flips) {}

	private enum Context {
		WORLD,
		SHADOW,
		FULLSCREEN,
		FAR,
		FAR_WATER
	}

	final String name;
	final PackLoader.Loaded pack;
	final PackTargets targets;
	final PackTextures textures;
	final PackPipelines pipelines;
	private final PackSlots slots = new PackSlots();
	private final @Nullable ShadowMap shadowMap;
	private final FrameUniforms frame;
	private final int frameBuffer;
	private final int drawBuffer;
	private final ByteBuffer frameData;
	private final PackUniforms.Inputs inputs;
	private final Map<String, List<Step>> passes = new LinkedHashMap<>();
	private final @Nullable PackStorage storage;
	private final @Nullable PackComputes computes;
	private final int @Nullable [] stageBuffers;
	private final List<String> lateWarnings = new ArrayList<>();
	private boolean setupRun;
	private final PackPipelines.@Nullable Fullscreen finalPass;
	private boolean frameStarted;
	private @Nullable Upscaler upscaler;
	private boolean upscalerFailed;
	private boolean scaled;
	private boolean farTerrainDrawn, farTerrainFailed;
	private boolean farWaterFailed, farFloorDrawn;
	private boolean deferredRun;
	private boolean handDrawn;
	private final Matrix4f handView = new Matrix4f();
	private float handTick;

	private PackPass.Kind kind = PackPass.Kind.SKY;
	private Shaderpacks.Phase phase = Shaderpacks.Phase.NONE;
	private Shaderpacks.SkyStage sky = Shaderpacks.SkyStage.NONE;
	private final Map<PackPass.Kind, Gl.Framebuffer> worlds = new EnumMap<>(PackPass.Kind.class);
	private final Gl.Framebuffer passFramebuffer;
	private int passColors;

	private int[] table = new int[0];
	private @Nullable Context tableContext;
	private PackPass.@Nullable Kind tableKind;
	private String tableStage = "";

	PackRenderer(String name, PackLoader.Loaded pack, PackFiles files, List<String> warnings) {
		this.name = name;
		this.pack = pack;
		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		boolean[] used = new boolean[PackTargets.BUFFERS];
		used[0] = true;
		for (PackLoader.Program p : pack.programs.values()) {
			for (int b : p.drawBuffers()) if (b >= 0 && b < PackTargets.BUFFERS) used[b] = true;
		}
		this.textures = new PackTextures(files, pack.properties, warnings);
		this.frame = new FrameUniforms(pack.consts);
		boolean storage = !pack.images.isEmpty() || !pack.bufferBlocks.isEmpty();
		boolean extras = storage || !pack.computes.isEmpty();
		boolean runs = extras && PackStorage.supported();
		if (extras && !runs) warnings.add("Images, storage buffers and compute programs need OpenGL 4.3, which this GPU or driver doesn't have: left out");
		this.storage = runs && storage ? new PackStorage(pack, this.slots, warnings) : null;
		this.computes = runs && !pack.computes.isEmpty()
			? new PackComputes(pack, this.slots, this.storage != null ? this.storage.imageUnits() : 0, warnings)
			: null;
		if (this.computes != null) for (int b : this.computes.colorImages()) used[b] = true;
		PackBufferSpec.Settings bufferSettings = new PackBufferSpec.Settings(pack);
		PackBufferSpec.Size[] sizes = new PackBufferSpec.Size[PackTargets.BUFFERS];
		for (int b = 0; b < PackTargets.BUFFERS; b++) if (used[b]) sizes[b] = bufferSettings.size(b, warnings);
		for (int b : pack.worldBuffers) {
			if (b >= 0 && b < PackTargets.BUFFERS && sizes[b] != null) {
				warnings.add("size.buffer.colortex" + b + " is left out: the world draws into colortex" + b);
				sizes[b] = null;
			}
		}
		this.targets = new PackTargets(used, pack.consts, sizes, main.width, main.height);
		boolean shadow = pack.get("shadow") != null || pack.get("shadow_solid") != null || pack.get("shadow_cutout") != null;
		if (shadow && !Features.CHUNK_BATCHING.active()) warnings.add("No shadows: they're drawn by batched chunk drawing, which is off");
		this.shadowMap = shadow && Features.CHUNK_BATCHING.active()
			? new ShadowMap(pack, this.frame, this.storage != null ? this.storage.volume() : null)
			: null;
		this.pipelines = new PackPipelines(pack, this.targets, this.shadowMap, this.slots);
		this.inputs = n -> {
			double[] v = pack.customUniforms.value(n);
			if (v != null) return v;
			if (n.equals("alphaTestRef")) return new double[] {0.1};
			return this.frame.get(n);
		};
		int bound = Gl.drawFramebuffer();
		this.passFramebuffer = new Gl.Framebuffer();
		Gl.bindFramebuffer(bound);

		UniformLayout layout = pack.layout;
		this.frameBuffer = Gl.uniformBuffer(layout.frameSize());
		this.drawBuffer = Gl.uniformBuffer(layout.drawSize());
		this.frameData = MemoryUtil.memAlloc(Math.max(16, Math.max(layout.frameSize(), layout.drawSize())));
		Map<String, double[]> drawDefaults = Map.of("entityId", new double[] {0}, "blockEntityId", new double[] {0},
			"currentRenderedItemId", new double[] {0});
		this.upload(this.drawBuffer, true, drawDefaults::get);
		boolean staged = false;
		for (UniformLayout.Member m : layout.members()) staged |= m.perDraw() && m.name().equals("renderStage");
		if (staged) {
			this.stageBuffers = new int[PackMacros.RENDER_STAGES.length];
			for (int i = 0; i < this.stageBuffers.length; i++) {
				double[] value = {i};
				this.stageBuffers[i] = Gl.uniformBuffer(layout.drawSize());
				this.upload(this.stageBuffers[i], true, n -> n.equals("renderStage") ? value : drawDefaults.get(n));
			}
		} else {
			this.stageBuffers = null;
		}

		for (String group : PackPrograms.PASS_GROUPS) {
			List<Step> steps = new ArrayList<>();
			for (int i = 0; i < 100; i++) {
				String passName = i == 0 ? group : group + i;
				PackLoader.Program program = group.equals("shadowcomp") ? null : pack.programs.get(passName);
				PackPipelines.Fullscreen f = program == null ? null : this.pipelines.fullscreen(program, false);
				if (f != null || this.computes != null && this.computes.has(passName)) {
					steps.add(new Step(passName, f, bufferSettings.flips(passName, warnings)));
				}
			}
			this.passes.put(group, steps);
		}
		PackLoader.Program finalProgram = pack.get("final");
		this.finalPass = finalProgram == null ? null : this.pipelines.fullscreen(finalProgram, true);
	}

	private void upload(int buffer, boolean perDraw, PackUniforms.Inputs values) {
		int size = perDraw ? this.pack.layout.drawSize() : this.pack.layout.frameSize();
		this.frameData.clear();
		this.pack.layout.write(this.frameData, perDraw, values);
		this.frameData.position(0).limit(size);
		Gl.upload(buffer, this.frameData);
	}

	void beginFrame(Minecraft mc, DeltaTracker delta, Matrix4fc view, Matrix4fc projection) {
		GpuMarks.mark("setup");
		Gl.forgetBindings();
		this.farTerrainDrawn = false;
		this.farFloorDrawn = false;
		this.deferredRun = false;
		this.handDrawn = false;
		this.kind = PackPass.Kind.SKY;
		this.phase = Shaderpacks.Phase.NONE;
		this.sky = Shaderpacks.SkyStage.NONE;
		RenderTarget main = mc.getMainRenderTarget();
		float scale = Shaderpacks.upscale().scale;
		this.scaled = scale < 1.0F && this.upscaler() != null;
		int width = this.scaled ? Math.max(1, Math.round(main.width * scale)) : main.width;
		int height = this.scaled ? Math.max(1, Math.round(main.height * scale)) : main.height;
		this.targets.resize(width, height);
		this.resetTable();
		this.pipelines.beginFrame();
		float partialTick = delta.getGameTimeDeltaPartialTick(false);
		this.handView.set(view);
		this.handTick = delta.getGameTimeDeltaPartialTick(true);
		this.frame.update(mc, mc.gameRenderer.getMainCamera(), partialTick, projection, view, width, height);
		this.pack.customUniforms.update(this.frame);
		this.upload(this.frameBuffer, false, this.inputs);
		this.frameStarted = true;
		boolean keepShadow = this.shadowMap != null && this.shadowMap.holds(mc, this.frame, this.inputs);
		if (this.storage != null) {
			this.storage.resize(width, height, this.lateWarnings);
			this.storage.bind();
			if (this.storage.clearImages(keepShadow ? this.shadowMap.written() : Set.of())) keepShadow = false;
		}
		if (!this.setupRun) {
			this.setupRun = true;
			this.computeGroup("setup");
		}
		this.computeGroup("begin");
		if (this.shadowMap != null) {
			GpuMarks.mark("shadow terrain");
			if (keepShadow) this.shadowMap.keep(mc, this.frame);
			else this.shadowMap.render(mc, this.frame, this.inputs);
			GpuMarks.mark("shadow entities");
			this.shadowMap.renderEntities(mc, this.frame, delta, view);
			if (this.pipelines.shadowWaited()) this.shadowMap.invalidate();
			PackPipelines.restoreUniforms();
			Gl.restoreBlend();
		}
		this.run("shadowcomp", "shadowcomp");
		if (!this.lateWarnings.isEmpty()) {
			for (String w : this.lateWarnings) LOGGER.warn("[Afterburner] {}: {}", this.name, w);
			this.lateWarnings.clear();
		}

		double[] fog = this.frame.get("fogColor");
		GpuMarks.mark("clear");
		this.targets.clear(fog == null ? new Vector4f(0, 0, 0, 1) : new Vector4f((float) fog[0], (float) fog[1], (float) fog[2], 1));
		this.run("prepare", "prepare");
		Gl.baseline();
		this.bindWorld(PackPass.Kind.SKY);
	}

	boolean frameStarted() {
		return this.frameStarted;
	}

	boolean handDrawn() {
		return this.handDrawn;
	}

	private PackPass.Kind afterDeferred() {
		return this.pack.splitsWorld() ? PackPass.Kind.TRANSLUCENT : PackPass.Kind.WORLD;
	}

	private void bindWorld(PackPass.Kind kind) {
		if (GpuMarks.ON) GpuMarks.mark("world " + kind);
		this.kind = kind;
		Gl.Framebuffer fb = this.worlds.get(kind);
		if (fb == null) {
			fb = new Gl.Framebuffer();
			this.worlds.put(kind, fb);
		}
		fb.bind();
		int[] buffers = PackPipelines.buffers(this.pack, kind);
		for (int i = 0; i < buffers.length; i++) fb.color(i, this.targets.read(buffers[i]));
		fb.depth(this.targets.depth());
		Gl.viewport(this.targets.width, this.targets.height);
	}

	boolean redirect(int target, int id) {
		if (!this.frameStarted || target != GL30C.GL_FRAMEBUFFER && target != GL30C.GL_DRAW_FRAMEBUFFER) return false;
		if (id != Minecraft.getInstance().getMainRenderTarget().frameBufferId) return false;
		this.bindWorld(this.kind);
		return true;
	}

	void bound(RenderTarget target) {
		if (!this.frameStarted || !this.scaled) return;
		if (target == Minecraft.getInstance().getMainRenderTarget()) Gl.viewport(this.targets.width, this.targets.height);
		else Gl.viewport(target.viewWidth, target.viewHeight);
	}

	void phase(Shaderpacks.Phase phase) {
		if (!this.frameStarted) return;
		this.phase = phase;
		switch (phase) {
			case SKY -> this.bindWorld(PackPass.Kind.SKY);
			case TERRAIN -> {
				if (this.kind == PackPass.Kind.SKY) this.bindWorld(PackPass.Kind.WORLD);
			}
			case TRANSLUCENT -> this.beforeTranslucents();
			case HAND -> {
				if (this.handDrawn) {
					this.bindWorld(PackPass.Kind.HAND_WATER);
				} else {
					this.targets.copyDepth(true);
					this.bindWorld(PackPass.Kind.HAND);
				}
			}
			default -> {
			}
		}
	}

	void sky(Shaderpacks.SkyStage stage) {
		this.sky = stage;
	}

	private void beforeTranslucents() {
		if (this.deferredRun) return;
		this.deferredRun = true;
		PackPipelines.restoreUniforms();
		Gl.restoreBlend();
		this.targets.copyDepth(true);
		this.drawSolidHand();
		this.targets.copyDepth(false);
		this.run("deferred", "deferred");
		this.drawFarWater();
		Gl.baseline();
		this.bindWorld(this.afterDeferred());
	}

	private void drawSolidHand() {
		Shaderpacks.Phase was = this.phase;
		this.phase = Shaderpacks.Phase.HAND;
		this.bindWorld(PackPass.Kind.HAND);
		try {
			this.handDrawn = PackHand.drawSolid(Minecraft.getInstance(), this.handView, this.handTick);
		} finally {
			this.phase = was;
			PackPipelines.restoreUniforms();
			Gl.restoreBlend();
		}
	}

	static void unapply() {
		PackPipelines.restoreUniforms();
		Gl.restoreBlend();
	}

	void applied(ShaderInstance shader) {
		if (!this.frameStarted) return;
		int framebuffer = Gl.drawFramebuffer();
		PackPass.Kind kind = this.shadowMap != null ? this.shadowMap.drawing(framebuffer) : null;
		Context context;
		Gl.Framebuffer target = null;
		if (kind != null) {
			context = Context.SHADOW;
		} else {
			target = this.worlds.get(this.kind);
			if (target == null || target.id != framebuffer) return;
			kind = this.kind;
			context = Context.WORLD;
		}
		PackPipelines.Use use = this.pipelines.use(shader, kind, this.phase, Math.max(0, ChunkBatcher.drawingFormat()), Gl.blending(),
			this.sky);
		PackPipelines.World w = use.world;
		if (w == null) {
			if (target != null) target.drawBuffers(this.vanillaBuffers(kind));
			return;
		}
		int[] locations = use.locations;
		if (w == PackPipelines.NONE || w.program == null || locations == null) {
			Gl.useProgram(this.pipelines.nothing().id);
			PackPipelines.swapUniforms(shader, PackPipelines.nowhere(shader));
			return;
		}
		Gl.useProgram(w.program.id);
		PackPipelines.swapUniforms(shader, locations);
		this.bindSlots(w.slots, context, kind, context == Context.SHADOW ? "shadow" : "gbuffers");
		this.bindBlocks(w.stage);
		if (target != null) target.drawBuffers(w.drawBuffers);
		else this.shadowMap.drawBuffers(kind, w.drawBuffers);
		Gl.overrideBlend(w.blend, w.perAttachment);
		if (kind.shadow()) GlStateManager._disableCull();
	}

	private int[] vanillaBuffers(PackPass.Kind kind) {
		int[] buffers = PackPipelines.buffers(this.pack, kind);
		for (int i = 0; i < buffers.length; i++) if (buffers[i] == 0) return new int[] {i};
		return new int[] {-1};
	}

	private void bindBlocks(int stage) {
		Gl.bindUniformBuffer(Gl.FRAME_BINDING, this.frameBuffer);
		int[] stages = this.stageBuffers;
		Gl.bindUniformBuffer(Gl.DRAW_BINDING, stages != null && stage >= 0 && stage < stages.length ? stages[stage] : this.drawBuffer);
	}

	private void resetTable() {
		Arrays.fill(this.table, UNRESOLVED);
	}

	private void bindSlots(int[] slots, Context context, PackPass.@Nullable Kind kind, String stage) {
		if (context != this.tableContext || kind != this.tableKind || !stage.equals(this.tableStage)) {
			this.tableContext = context;
			this.tableKind = kind;
			this.tableStage = stage;
			this.resetTable();
		}
		if (this.table.length < this.slots.size()) this.table = Arrays.copyOf(this.table, Math.max(this.slots.size(), this.table.length * 2 + 8));
		for (int slot : slots) {
			int texture = this.table[slot];
			if (texture == UNRESOLVED) {
				String name = this.slots.name(slot);
				ExternalBindings.Slot external = ExternalBindings.get(name);
				texture = external != null && external.kind() == ExternalBindings.Kind.SAMPLER ? SKIP : this.resolve(name, context, kind, stage);
				this.table[slot] = texture;
			}
			if (texture > 0) Gl.bindUnit(PackSlots.unit(slot), GL11C.GL_TEXTURE_2D, texture);
		}
		Map<String, List<PackTextures.Bound>> others = this.textures.others(stage);
		if (!others.isEmpty()) {
			for (int slot : slots) {
				List<PackTextures.Bound> list = others.get(this.slots.name(slot));
				if (list != null) for (PackTextures.Bound b : list) Gl.bindUnit(PackSlots.unit(slot), b.target(), b.texture());
			}
		}
		Gl.restoreActiveTexture();
	}

	private int resolve(String sampler, Context context, PackPass.@Nullable Kind kind, String stage) {
		int custom = this.textures.custom(stage, sampler);
		if (custom != 0) return custom;
		boolean world = context == Context.WORLD || context == Context.FAR || context == Context.FAR_WATER;
		if (sampler.startsWith("colortex")) {
			int b = parse(sampler.substring("colortex".length()));
			if (!this.targets.has(b)) return b == 1 ? this.textures.white : this.textures.black;
			if (world && kind != null) {
				for (int drawn : PackPipelines.buffers(this.pack, kind)) if (drawn == b) return this.targets.write(b);
			}
			return this.targets.read(b);
		}
		ShadowMap map = context == Context.SHADOW ? null : this.shadowMap;
		if (sampler.startsWith("shadowcolor")) {
			int color = map != null ? map.color(parse(sampler.substring("shadowcolor".length()))) : 0;
			return color != 0 ? color : this.textures.white;
		}
		return switch (sampler) {
			case "depthtex0" -> world ? this.targets.depthNoTranslucents() : this.targets.depth();
			case "depthtex1" -> this.targets.depthNoTranslucents();
			case "depthtex2" -> this.targets.depthNoHand();
			case "dhDepthTex", "dhDepthTex0" -> context == Context.FAR ? this.textures.noShadow
				: context == Context.FAR_WATER ? this.targets.farDepthSolid() : this.targets.farDepth();
			case "dhDepthTex1" -> context == Context.FAR ? this.textures.noShadow : this.farUnder();
			case "shadowtex0" -> map != null ? map.depth() : this.textures.noShadow;
			case "shadowtex1" -> map != null ? map.depthNoTranslucents() : this.textures.noShadow;
			case "noisetex" -> this.textures.noise;
			case "normals" -> this.textures.flatNormals;
			case "specular" -> this.textures.black;
			case "Sampler0", "Sampler1", "Sampler2" -> this.textures.white;
			default -> this.textures.black;
		};
	}

	private int farUnder() {
		return this.farFloorDrawn ? this.targets.farDepthFloor() : this.targets.farDepthSolid();
	}

	private static int parse(String digits) {
		try {
			return Integer.parseInt(digits);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	boolean drawsFarTerrain() {
		return !this.farTerrainFailed && this.pack.get("dh_terrain") != null;
	}

	boolean drawsFarWater() {
		return !this.farWaterFailed && this.pack.get("dh_water") != null;
	}

	Matrix4fc farTerrainProjection() {
		return this.frame.dhProjection;
	}

	private Gl.Framebuffer pass(int[] colors, int depth) {
		Gl.Framebuffer fb = this.passFramebuffer.bind();
		for (int i = 0; i < colors.length; i++) fb.color(i, colors[i]);
		for (int i = colors.length; i < this.passColors; i++) fb.color(i, 0);
		this.passColors = colors.length;
		fb.depth(depth);
		return fb;
	}

	private int[] worldColors(PackPass.Kind kind) {
		int[] buffers = PackPipelines.buffers(this.pack, kind);
		int[] colors = new int[buffers.length];
		for (int i = 0; i < buffers.length; i++) colors[i] = this.targets.read(buffers[i]);
		return colors;
	}

	void drawFarTerrain() {
		if (!this.frameStarted || this.farTerrainDrawn) return;
		this.farTerrainDrawn = true;
		if (this.farTerrainFailed || !this.drawsFarTerrain() || !Lod.drawsForPack()) return;
		PackPipelines.World w = this.pipelines.farTerrain();
		if (w == null || w.program == null) return;
		PackPipelines.restoreUniforms();
		Gl.restoreBlend();
		boolean water = this.drawsFarWater() && Lod.hasWaterForPack() && this.farWaterReady();
		try {
			this.pass(this.worldColors(PackPass.Kind.WORLD), this.targets.farDepth()).drawBuffers(w.drawBuffers);
			Gl.viewport(this.targets.width, this.targets.height);
			Gl.baseline();
			Gl.useProgram(w.program.id);
			this.bindBlocks(w.stage);
			this.bindSlots(w.slots, Context.FAR, PackPass.Kind.WORLD, "gbuffers");
			Gl.overrideBlend(w.blend, w.perAttachment);
			Lod.drawForPack(w.program.id, water);
		} catch (RuntimeException e) {
			this.farTerrainFailed = true;
			LOGGER.error("[Afterburner] {}: the far terrain failed, it's off with this pack", this.name, e);
		} finally {
			Gl.restoreBlend();
		}
		this.targets.copyFarDepth(false);
		this.bindWorld(this.kind);
	}

	private boolean farWaterReady() {
		if (this.pipelines.farWater(this.afterDeferred()) == null) return false;
		if (Lod.floorProgram() != 0) return true;
		this.farWaterFailed = true;
		LOGGER.error("[Afterburner] {}: the far water's floor shader didn't build; far water is drawn solid with this pack", this.name);
		return false;
	}

	private void drawFarWater() {
		if (this.farWaterFailed || !Lod.waterPendingForPack()) return;
		int floor = Lod.floorProgram();
		PackPass.Kind kind = this.afterDeferred();
		PackPipelines.World w = this.pipelines.farWater(kind);
		if (floor == 0 || w == null || w.program == null) return;
		try {
			this.targets.copyFarDepth(true);
			this.pass(new int[0], this.targets.farDepthFloor()).drawBuffers(new int[0]);
			Gl.viewport(this.targets.width, this.targets.height);
			Gl.baseline();
			GlStateManager._colorMask(false, false, false, false);
			Gl.useProgram(floor);
			Lod.drawWaterForPack(floor, false);
			GlStateManager._colorMask(true, true, true, true);
			this.farFloorDrawn = true;
			this.resetTable();

			this.pass(this.worldColors(kind), this.targets.farDepth()).drawBuffers(w.drawBuffers);
			GlStateManager._enableBlend();
			GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA);
			Gl.useProgram(w.program.id);
			this.bindBlocks(w.stage);
			this.bindSlots(w.slots, Context.FAR_WATER, kind, "gbuffers");
			Gl.overrideBlend(w.blend, w.perAttachment);
			Lod.drawWaterForPack(w.program.id, true);
		} catch (RuntimeException e) {
			this.farWaterFailed = true;
			LOGGER.error("[Afterburner] {}: the far water failed; it's drawn solid with this pack", this.name, e);
		} finally {
			Gl.restoreBlend();
			GlStateManager._colorMask(true, true, true, true);
			GlStateManager._disableBlend();
			GlStateManager._blendFuncSeparate(GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA, GL11C.GL_ONE, GL11C.GL_ZERO);
		}
	}

	void finish(Minecraft mc) {
		if (!this.frameStarted) return;
		PackPipelines.restoreUniforms();
		Gl.restoreBlend();
		if (!this.deferredRun) {
			this.deferredRun = true;
			this.targets.copyDepth(false);
			this.targets.copyDepth(true);
			this.run("deferred", "deferred");
		}
		this.run("composite", "composite");
		this.frameStarted = false;
		GpuMarks.mark("final");
		RenderTarget main = mc.getMainRenderTarget();
		Upscaler upscaler = this.scaled ? this.upscaler : null;
		if (upscaler != null) {
			int picture = this.targets.read(0);
			if (this.finalPass != null) {
				int input = upscaler.inputFramebuffer(this.targets.width, this.targets.height);
				this.draw(this.finalPass, "composite", input, this.targets.width, this.targets.height);
				picture = upscaler.inputTexture();
			}
			Gl.fullscreenState();
			upscaler.run(picture, this.targets.width, this.targets.height, main.frameBufferId, main.width, main.height);
		} else if (this.finalPass != null) {
			this.draw(this.finalPass, "composite", main.frameBufferId, main.width, main.height);
		} else {
			this.pass(new int[] {this.targets.read(0)}, 0);
			Gl.blit(this.passFramebuffer.id, this.targets.width, this.targets.height, main.frameBufferId, main.width, main.height);
		}
		Gl.baseline();
		Gl.bindFramebuffer(main.frameBufferId);
		Gl.viewport(main.viewWidth, main.viewHeight);
		GpuMarks.endFrame();
	}

	private @Nullable Upscaler upscaler() {
		if (this.upscaler == null && !this.upscalerFailed) {
			Upscaler u = new Upscaler();
			if (u.works()) {
				this.upscaler = u;
			} else {
				u.close();
				this.upscalerFailed = true;
			}
		}
		return this.upscaler;
	}

	private void run(String group, String stage) {
		List<Step> list = this.passes.get(group);
		if (list == null) return;
		for (Step step : list) {
			GpuMarks.mark(step.name);
			if (this.computes != null && this.computes.has(step.name)) this.compute(step.name, stage);
			if (step.program == null) continue;
			if (this.storage != null) this.storage.barrier();
			this.draw(step.program, stage, -1, 0, 0);
			this.flip(step.program.buffers(), step.flips);
			this.resetTable();
		}
	}

	private void flip(int[] drawn, Map<Integer, Boolean> flips) {
		for (int b : drawn) if (flips.getOrDefault(b, true)) this.targets.flip(b);
		for (Map.Entry<Integer, Boolean> e : flips.entrySet()) {
			int b = e.getKey();
			if (e.getValue() && this.targets.has(b) && Arrays.stream(drawn).noneMatch(d -> d == b)) this.targets.flip(b);
		}
	}

	private void computeGroup(String group) {
		if (this.computes == null) return;
		for (int i = 0; i < 100; i++) {
			String passName = i == 0 ? group : group + i;
			if (this.computes.has(passName)) this.compute(passName, group);
		}
	}

	private void compute(String passName, String stage) {
		PackComputes c = this.computes;
		if (c == null) return;
		if (this.storage != null) this.storage.barrier();
		c.run(passName, sampler -> {
			ExternalBindings.Slot external = ExternalBindings.get(sampler);
			return external != null && external.kind() == ExternalBindings.Kind.SAMPLER ? 0 : this.resolve(sampler, Context.FULLSCREEN, null, stage);
		}, this.textures.others(stage), this.targets, this.shadowMap, this.frameBuffer, this.drawBuffer, this.targets.width, this.targets.height);
		this.resetTable();
	}

	private void draw(PackPipelines.Fullscreen f, String stage, int screen, int width, int height) {
		if (screen >= 0) {
			Gl.bindFramebuffer(screen);
		} else {
			int[] colors = new int[f.buffers().length];
			for (int i = 0; i < colors.length; i++) colors[i] = this.targets.write(f.buffers()[i]);
			this.pass(colors, 0).drawBuffers(Gl.all(colors.length));
			int[] area = this.targets.area(f.buffers());
			width = area[0];
			height = area[1];
		}
		Gl.viewport(width, height);
		Gl.fullscreenState();
		Gl.useProgram(f.program().id);
		this.bindBlocks(-1);
		this.bindSlots(f.slots(), Context.FULLSCREEN, null, stage);
		Gl.overrideBlend(f.blend(), f.perBuffer());
		Gl.drawFullscreen();
		Gl.restoreBlend();
	}

	@Override
	public void close() {
		PackPipelines.restoreUniforms();
		Gl.restoreBlend();
		if (this.upscaler != null) this.upscaler.close();
		if (this.computes != null) this.computes.close();
		this.pipelines.close();
		if (this.storage != null) this.storage.close();
		if (this.shadowMap != null) this.shadowMap.close();
		this.textures.close();
		this.targets.close();
		for (Gl.Framebuffer fb : this.worlds.values()) fb.close();
		this.worlds.clear();
		this.passFramebuffer.close();
		Gl.deleteBuffer(this.frameBuffer);
		Gl.deleteBuffer(this.drawBuffer);
		if (this.stageBuffers != null) for (int b : this.stageBuffers) Gl.deleteBuffer(b);
		MemoryUtil.memFree(this.frameData);
		Gl.useProgram(0);
	}
}
