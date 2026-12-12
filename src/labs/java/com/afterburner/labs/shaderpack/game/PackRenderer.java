package com.afterburner.labs.shaderpack.game;

import com.afterburner.Features;
import com.afterburner.labs.lod.Lod;
import com.afterburner.client.render.RestartablePass;
import com.afterburner.labs.render.Upscaler;
import com.afterburner.labs.shaderpack.PackBufferSpec;
import com.afterburner.labs.shaderpack.PackUniforms;
import com.afterburner.labs.shaderpack.PackFiles;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackPrograms;
import com.afterburner.labs.shaderpack.PackMacros;
import com.afterburner.labs.shaderpack.UniformLayout;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PackRenderer implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final String[] FAR_DEPTH = {"dhDepthTex", "dhDepthTex0", "dhDepthTex1"};
	private static final boolean GBUFFER_TEXTURES_IN_SHADOW = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.shadowTextures", "true").strip());

	private record Step(String name, PackPipelines.@Nullable Fullscreen program, Map<Integer, Boolean> flips) {}

	final String name;
	final PackLoader.Loaded pack;
	final PackTargets targets;
	final PackTextures textures;
	final PackPipelines pipelines;
	private final @Nullable ShadowMap shadowMap;
	private final FrameUniforms frame;
	private final GpuBuffer frameBuffer;
	private final GpuBuffer drawBuffer;
	private final ByteBuffer frameData;
	private final PackUniforms.Inputs inputs;
	private final Map<String, List<Step>> passes = new LinkedHashMap<>();
	private final Map<PackPipelines.Fullscreen, Integer> programMips = new IdentityHashMap<>();
	private final Map<PackPipelines.Fullscreen, PackBufferSpec.Viewport> viewports = new IdentityHashMap<>();
	private final Map<String, Integer> computeMips = new HashMap<>();
	private final @Nullable PackStorage storage;
	private final @Nullable PackComputes computes;
	private final GpuBuffer @Nullable [] stageBuffers;
	private final Map<PackPass.Kind, Reference2IntOpenHashMap<RenderPipeline>> stages = new EnumMap<>(PackPass.Kind.class);
	private final List<String> lateWarnings = new ArrayList<>();
	private boolean setupRun;
	private final PackPipelines.@Nullable Fullscreen finalPass;
	private final GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
	private final GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
	private boolean frameStarted;
	private @Nullable Upscaler upscaler;
	private boolean upscalerFailed;
	private @Nullable CenterDepth centerDepth;
	private boolean scaled;
	private boolean farTerrainDrawn, farTerrainFailed;
	private boolean farWaterFailed, farFloorDrawn;
	private boolean depthNoHandCopied, centerDepthSampled;
	private boolean handDrawn, drawingHand;
	private @Nullable PackHand hand;
	private boolean handFailed;
	private final boolean readsDepthNoHand, readsDepthNoHandEarly;

	PackRenderer(String name, PackLoader.Loaded pack, PackFiles files, List<String> warnings) {
		this.name = name;
		this.pack = pack;
		this.readsDepthNoHand = !Shaderpacks.cheapCopies() || pack.reads("depthtex2", false);
		this.readsDepthNoHandEarly = !Shaderpacks.cheapCopies() || pack.reads("depthtex2", true);
		ProgramLinker.start();
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		boolean[] used = new boolean[PackTargets.BUFFERS];
		used[0] = true;
		for (PackLoader.Program p : pack.programs.values()) {
			for (int b : p.drawBuffers()) if (b >= 0 && b < PackTargets.BUFFERS) used[b] = true;
		}
		List<AutoCloseable> made = new ArrayList<>();
		try {
			this.textures = new PackTextures(files, pack.properties, pack.consts, warnings);
			made.add(this.textures);
			this.frame = new FrameUniforms(pack.consts);
			boolean storage = !pack.images.isEmpty() || !pack.bufferBlocks.isEmpty();
			boolean extras = storage || !pack.computes.isEmpty();
			boolean runs = extras && PackStorage.supported();
			if (extras && !runs) warnings.add("Images, storage buffers and compute programs need OpenGL 4.3, which this GPU or driver doesn't have: left out");
			this.storage = runs && storage ? new PackStorage(pack, this.textures.slots(), warnings) : null;
			if (this.storage != null) made.add(this.storage);
			else ExternalBindings.set(this.textures.slots());
			this.computes = runs && !pack.computes.isEmpty()
				? new PackComputes(pack, this.textures.rawSamplers(), this.storage != null ? this.storage.imageUnits() : 0, warnings)
				: null;
			if (this.computes != null) {
				made.add(this.computes);
				for (int b : this.computes.colorImages()) used[b] = true;
			}
			PackBufferSpec.Settings bufferSettings = new PackBufferSpec.Settings(pack);
			PackBufferSpec.Size[] sizes = new PackBufferSpec.Size[PackTargets.BUFFERS];
			for (int b = 0; b < PackTargets.BUFFERS; b++) if (used[b]) sizes[b] = bufferSettings.size(b, warnings);
			int mipMask = 0;
			for (PackLoader.Program p : pack.programs.values()) mipMask |= sampledMips(PackBufferSpec.mipmapMask(p.directives().consts), p);
			for (Map.Entry<String, List<PackLoader.ComputeProgram>> e : pack.computes.entrySet()) {
				int pass = 0;
				for (PackLoader.ComputeProgram c : e.getValue()) pass |= sampledMips(PackBufferSpec.mipmapMask(c.directives().consts), c);
				if (pass != 0) this.computeMips.put(e.getKey(), pass);
				mipMask |= pass;
			}
			this.targets = new PackTargets(used, pack.consts, sizes, mipMask, main.width, main.height, warnings);
			made.add(this.targets);
			boolean shadow = (pack.get("shadow") != null || pack.get("shadow_solid") != null || pack.get("shadow_cutout") != null)
				&& PackToggles.of(pack).shadowEnabled();
			if (shadow && !Features.CHUNK_BATCHING.active()) warnings.add("No shadows: they're drawn by batched chunk drawing, which is off");
			this.shadowMap = shadow && Features.CHUNK_BATCHING.active()
				? new ShadowMap(pack, this.frame, this.storage != null ? this.storage.volume() : null)
				: null;
			if (this.shadowMap != null) made.add(this.shadowMap);
			this.pipelines = new PackPipelines(pack, this.targets, this.shadowMap, this.textures.rawSamplers());
			made.add(this.pipelines);
			if (this.shadowMap != null) {
				this.shadowMap.farShadow(new ShadowMap.FarShadow() {
					@Override
					public @Nullable CompiledRenderPipeline pipeline(boolean water) {
						return PackRenderer.this.pipelines.world(water ? Lod.packWaterPipeline() : Lod.packPipeline(), PackPass.Kind.SHADOW);
					}

					@Override
					public void stage(RenderPass pass, boolean water) {
						PackRenderer.this.bindStage(pass, water ? Lod.packWaterPipeline() : Lod.packPipeline(), PackPass.Kind.SHADOW, Shaderpacks.SkyStage.NONE);
					}
				});
			}
			this.inputs = n -> {
				double[] v = pack.customUniforms.value(n);
				if (v != null) return v;
				if (n.equals("alphaTestRef")) return new double[] {0.1};
				return this.frame.get(n);
			};

			var device = RenderSystem.getDevice();
			UniformLayout layout = pack.layout;
			this.frameBuffer = device.createBuffer(() -> "Afterburner shader pack frame", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, layout.frameSize());
			made.add(this.frameBuffer);
			this.drawBuffer = device.createBuffer(() -> "Afterburner shader pack draw", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, layout.drawSize());
			made.add(this.drawBuffer);
			this.frameData = MemoryUtil.memAlloc(Math.max(layout.frameSize(), layout.drawSize()));
			Map<String, double[]> drawDefaults = FrameUniforms.drawDefaults();
			this.upload(this.drawBuffer, true, drawDefaults::get);
			boolean staged = false;
			for (UniformLayout.Member m : layout.members()) staged |= m.perDraw() && m.name().equals("renderStage");
			if (staged) {
				this.stageBuffers = new GpuBuffer[PackMacros.RENDER_STAGES.length];
				for (int i = 0; i < this.stageBuffers.length; i++) {
					String stage = PackMacros.RENDER_STAGES[i];
					double[] value = {i};
					this.stageBuffers[i] = device.createBuffer(() -> "Afterburner shader pack draw, " + stage, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST,
						layout.drawSize());
					made.add(this.stageBuffers[i]);
					this.upload(this.stageBuffers[i], true, n -> n.equals("renderStage") ? value : drawDefaults.get(n));
				}
			} else {
				this.stageBuffers = null;
			}
			for (PackPass.Kind kind : PackPass.Kind.values()) this.stages.put(kind, new Reference2IntOpenHashMap<>());

			for (String group : PackPrograms.PASS_GROUPS) {
				List<Step> steps = new ArrayList<>();
				for (int i = 0; i < 100; i++) {
					String passName = i == 0 ? group : group + i;
					PackLoader.Program program = group.equals("shadowcomp") ? null : pack.programs.get(passName);
					PackPipelines.Fullscreen f = program == null ? null : this.pipelines.fullscreen(program, null);
					if (f != null) {
						int mips = sampledMips(PackBufferSpec.mipmapMask(program.directives().consts), program);
						if (mips != 0) this.programMips.put(f, mips);
						PackBufferSpec.Viewport viewport = bufferSettings.viewport(passName, warnings);
						if (viewport != PackBufferSpec.Viewport.FULL) this.viewports.put(f, viewport);
					}
					if (f != null || this.computes != null && this.computes.has(passName)) steps.add(new Step(passName, f, bufferSettings.flips(passName, warnings)));
				}
				this.passes.put(group, steps);
			}
			PackLoader.Program finalProgram = pack.get("final");
			this.finalPass = finalProgram == null ? null : this.pipelines.fullscreen(finalProgram, main.getColorTexture().getFormat());
			if (this.finalPass != null) {
				int mips = sampledMips(PackBufferSpec.mipmapMask(finalProgram.directives().consts), finalProgram);
				if (mips != 0) this.programMips.put(this.finalPass, mips);
			}
		} catch (RuntimeException | Error e) {
			for (int i = made.size() - 1; i >= 0; i--) {
				try {
					made.get(i).close();
				} catch (Exception ignored) {
				}
			}
			throw e;
		}
	}

	private void upload(GpuBuffer buffer, boolean perDraw, PackUniforms.Inputs values) {
		int size = perDraw ? this.pack.layout.drawSize() : this.pack.layout.frameSize();
		this.frameData.clear();
		this.pack.layout.write(this.frameData, perDraw, values);
		this.frameData.limit(size);
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(buffer.slice(0, size), this.frameData);
	}

	private static int sampledMips(int flagged, PackLoader.Program p) {
		int out = 0;
		for (int b = 0; b < PackTargets.BUFFERS && flagged != 0; b++) {
			if ((flagged >> b & 1) == 0) continue;
			String legacy = b < PackBufferSpec.LEGACY.length ? PackBufferSpec.LEGACY[b] : "colortex" + b;
			for (String n : new String[] {"colortex" + b, legacy}) {
				if (p.fs().mentions(n) || p.vs().mentions(n)) out |= 1 << b;
			}
		}
		return out;
	}

	private static int sampledMips(int flagged, PackLoader.ComputeProgram c) {
		int out = 0;
		for (int b = 0; b < PackTargets.BUFFERS && flagged != 0; b++) {
			if ((flagged >> b & 1) == 0) continue;
			String legacy = b < PackBufferSpec.LEGACY.length ? PackBufferSpec.LEGACY[b] : "colortex" + b;
			if (c.cs().mentions("colortex" + b) || c.cs().mentions(legacy)) out |= 1 << b;
		}
		return out;
	}

	void beginFrame(Minecraft mc, CameraRenderState camera, Matrix4fc projection) {
		this.farTerrainDrawn = false;
		this.farFloorDrawn = false;
		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		float scale = com.afterburner.labs.render.ExternalUpscaler.active() ? 1.0F : Shaderpacks.upscale().scale;
		this.scaled = scale < 1.0F && this.upscaler() != null;
		int width = this.scaled ? Math.max(1, Math.round(main.width * scale)) : main.width;
		int height = this.scaled ? Math.max(1, Math.round(main.height * scale)) : main.height;
		this.targets.resize(width, height);
		this.pipelines.beginFrame();
		this.textures.newFrame();
		float partialTick = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		boolean zeroToOne = RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
		this.frame.update(mc, mc.gameRenderer.mainCamera(), partialTick, projection, camera.viewRotationMatrix, zeroToOne, width, height);
		this.pack.customUniforms.update(this.frame);
		this.upload(this.frameBuffer, false, this.inputs);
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
			if (keepShadow) this.shadowMap.keep(mc, this.frame, this::bindShadowPass);
			else this.shadowMap.render(mc, this.frame, this.inputs, this::bindShadowPass);
			if (this.pipelines.shadowWaited()) this.shadowMap.invalidate();
		}
		this.run("shadowcomp", "shadowcomp");
		if (!this.lateWarnings.isEmpty()) {
			for (String w : this.lateWarnings) LOGGER.warn("[Afterburner] {}: {}", this.name, w);
			this.lateWarnings.clear();
		}

		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		double[] fog = this.frame.get("fogColor");
		this.targets.clear(encoder, fog == null ? new Vector4f(0, 0, 0, 1) : new Vector4f((float) fog[0], (float) fog[1], (float) fog[2], 1));
		this.run("prepare", "prepare");
		this.depthNoHandCopied = false;
		this.centerDepthSampled = false;
		this.handDrawn = false;
		this.frameStarted = true;
	}

	private void sampleCenterDepth() {
		this.centerDepthSampled = true;
		if (!CenterDepth.ENABLED || this.pack.layout.member("centerDepthSmooth") == null) return;
		if (this.centerDepth == null) this.centerDepth = new CenterDepth();
		this.centerDepth.sample(this.targets.depth());
		float depth = this.centerDepth.latest();
		if (!Float.isNaN(depth)) this.frame.centerDepth(depth);
	}

	RenderPassDescriptor redirect(RenderPassDescriptor descriptor, PackPass.Kind kind) {
		if ((kind == PackPass.Kind.HAND || kind == PackPass.Kind.HAND_SOLID) && !this.depthNoHandCopied) {
			this.depthNoHandCopied = true;
			this.sampleCenterDepth();
			if (this.readsDepthNoHand) this.targets.copyDepth(RenderSystem.getDevice().createCommandEncoder(), true);
		}
		if (kind == PackPass.Kind.WORLD && !this.farTerrainDrawn) {
			this.farTerrainDrawn = true;
			this.drawFarTerrain();
		}
		return this.worldPass(descriptor, kind);
	}

	private RenderPassDescriptor worldPass(RenderPassDescriptor descriptor, PackPass.Kind kind) {
		List<RenderPassDescriptor.@Nullable Attachment<Optional<Vector4fc>>> colors = new ArrayList<>();
		int[] buffers = PackPipelines.buffers(this.pack, kind);
		this.targets.drawn(buffers, true);
		for (int b : buffers) colors.add(new RenderPassDescriptor.Attachment<>(this.targets.read(b), Optional.empty()));
		return new RenderPassDescriptor(descriptor.label(), colors, new RenderPassDescriptor.Attachment<>(this.targets.depth(), OptionalDouble.empty()),
			new RenderPass.RenderArea(0, 0, this.targets.width, this.targets.height));
	}

	private PackPass.Kind afterDeferred() {
		return this.pack.splitsWorld() ? PackPass.Kind.TRANSLUCENT : PackPass.Kind.WORLD;
	}

	private void drawFarTerrain() {
		if (this.farTerrainFailed || !this.drawsFarTerrain() || !Lod.drawsForPack()) return;
		RenderPipeline source = Lod.packPipeline();
		CompiledRenderPipeline pipeline = this.pipelines.world(source, PackPass.Kind.WORLD);
		if (pipeline == null) return;
		boolean water = this.drawsFarWater() && Lod.hasWaterForPack() && this.farWaterReady();
		List<RenderPassDescriptor.@Nullable Attachment<Optional<Vector4fc>>> colors = new ArrayList<>();
		this.targets.drawn(PackPipelines.buffers(this.pack, PackPass.Kind.WORLD), true);
		for (int b : PackPipelines.buffers(this.pack, PackPass.Kind.WORLD)) {
			colors.add(new RenderPassDescriptor.Attachment<>(this.targets.read(b), Optional.empty()));
		}
		RenderPassDescriptor descriptor = new RenderPassDescriptor(() -> "Afterburner far terrain", colors,
			new RenderPassDescriptor.Attachment<>(this.targets.farDepth(), OptionalDouble.empty()),
			new RenderPass.RenderArea(0, 0, this.targets.width, this.targets.height));
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		this.targets.farDepthWillBeWritten();
		try (RenderPass pass = encoder.createRenderPass(descriptor)) {
			RenderSystem.bindDefaultUniforms(pass);
			this.bindWorld(pass, PackPass.Kind.WORLD);
			for (String name : FAR_DEPTH) pass.setUniform(name, this.textures.noShadow.view(), this.textures.noShadow.sampler());
			this.bindStage(pass, source, PackPass.Kind.WORLD, Shaderpacks.SkyStage.NONE);
			Lod.drawForPack(pass, pipeline, water);
		} catch (RuntimeException e) {
			this.farTerrainFailed = true;
			LOGGER.error("[Afterburner] {}: the far terrain failed, it's off with this pack", this.name, e);
			return;
		}
		this.targets.copyFarDepth(encoder, false);
	}

	private boolean farWaterReady() {
		if (this.pipelines.world(Lod.packWaterPipeline(), this.afterDeferred()) == null) return false;
		if (RenderSystem.getCompiledPipelineNullable(Lod.packFloorPipeline()) != null) return true;
		this.farWaterFailed = true;
		LOGGER.error("[Afterburner] {}: the far water's floor shader didn't load; far water is drawn solid with this pack", this.name);
		return false;
	}

	private void drawFarWater() {
		if (this.farWaterFailed || !Lod.waterPendingForPack()) return;
		CompiledRenderPipeline floor = RenderSystem.getCompiledPipelineNullable(Lod.packFloorPipeline());
		RenderPipeline source = Lod.packWaterPipeline();
		PackPass.Kind kind = this.afterDeferred();
		CompiledRenderPipeline pipeline = this.pipelines.world(source, kind);
		if (floor == null || pipeline == null) return;
		RenderPass.RenderArea area = new RenderPass.RenderArea(0, 0, this.targets.width, this.targets.height);
		CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
		this.targets.farDepthWillBeWritten();
		try {
			this.targets.copyFarDepth(encoder, true);
			RenderPassDescriptor floorPass = new RenderPassDescriptor(() -> "Afterburner far water floor", List.of(),
				new RenderPassDescriptor.Attachment<>(this.targets.farDepthFloor(), OptionalDouble.empty()), area);
			try (RenderPass pass = encoder.createRenderPass(floorPass)) {
				RenderSystem.bindDefaultUniforms(pass);
				Lod.drawWaterForPack(pass, floor, false);
			}
			this.farFloorDrawn = true;
			List<RenderPassDescriptor.@Nullable Attachment<Optional<Vector4fc>>> colors = new ArrayList<>();
			this.targets.drawn(PackPipelines.buffers(this.pack, kind), true);
			for (int b : PackPipelines.buffers(this.pack, kind)) colors.add(new RenderPassDescriptor.Attachment<>(this.targets.read(b), Optional.empty()));
			RenderPassDescriptor descriptor = new RenderPassDescriptor(() -> "Afterburner far water", colors,
				new RenderPassDescriptor.Attachment<>(this.targets.farDepth(), OptionalDouble.empty()), area);
			try (RenderPass pass = encoder.createRenderPass(descriptor)) {
				RenderSystem.bindDefaultUniforms(pass);
				this.bindWorld(pass, kind);
				pass.setUniform("dhDepthTex", this.targets.farDepthSolid(), this.nearest);
				pass.setUniform("dhDepthTex0", this.targets.farDepthSolid(), this.nearest);
				this.bindStage(pass, source, kind, Shaderpacks.SkyStage.NONE);
				Lod.drawWaterForPack(pass, pipeline, true);
			}
		} catch (RuntimeException e) {
			this.farWaterFailed = true;
			LOGGER.error("[Afterburner] {}: the far water failed; it's drawn solid with this pack", this.name, e);
		}
	}

	boolean drawsFarWater() {
		return !this.farWaterFailed && this.pack.get("dh_water") != null;
	}

	private GpuTextureView farUnder() {
		return this.farFloorDrawn ? this.targets.farDepthFloor() : this.targets.farDepthSolid();
	}

	private void bindFarDepth(RenderPass pass) {
		pass.setUniform("dhDepthTex", this.targets.farDepth(), this.nearest);
		pass.setUniform("dhDepthTex0", this.targets.farDepth(), this.nearest);
		pass.setUniform("dhDepthTex1", this.farUnder(), this.nearest);
	}

	boolean drawsFarTerrain() {
		return !this.farTerrainFailed && this.pack.get("dh_terrain") != null;
	}

	Matrix4fc farTerrainProjection() {
		return this.frame.dhProjection;
	}

	boolean owns(GpuTextureView view) {
		return this.targets.owns(view);
	}

	boolean handDrawn() {
		return this.handDrawn;
	}

	PackPass.Kind handKind() {
		return this.drawingHand ? PackPass.Kind.HAND_SOLID : this.handDrawn ? PackPass.Kind.HAND_WATER : PackPass.Kind.HAND;
	}

	boolean frameStarted() {
		return this.frameStarted;
	}

	void bindStage(RenderPass pass, @Nullable RenderPipeline source, PackPass.Kind kind, Shaderpacks.SkyStage sky) {
		GpuBuffer[] buffers = this.stageBuffers;
		if (buffers == null) return;
		int stage;
		if (kind == PackPass.Kind.SKY && sky != Shaderpacks.SkyStage.NONE) {
			stage = ProgramMapping.stage(sky.stage);
		} else if (source == null) {
			stage = 0;
		} else {
			Reference2IntOpenHashMap<RenderPipeline> cache = this.stages.get(kind);
			stage = cache.getOrDefault(source, -1);
			if (stage < 0) {
				ColorTargetState target = source.getColorTargetStates().isEmpty() ? null : source.getColorTargetStates().getFirst();
				stage = ProgramMapping.stage(source.getLocation().getPath(), kind, target != null && target.blendFunction().isPresent());
				cache.put(source, stage);
			}
		}
		pass.setUniform(UniformLayout.DRAW_BLOCK, buffers[stage]);
	}

	void bindWorld(RenderPass pass, PackPass.Kind kind) {
		int[] buffers = PackPipelines.buffers(this.pack, kind);
		pass.setUniform(UniformLayout.FRAME_BLOCK, this.frameBuffer);
		pass.setUniform(UniformLayout.DRAW_BLOCK, this.drawBuffer);
		pass.setUniform("Sampler0", this.textures.white.view(), this.textures.white.sampler());
		pass.setUniform("Sampler2", this.textures.white.view(), this.textures.white.sampler());
		for (int b = 0; b < PackTargets.BUFFERS; b++) {
			if (!this.targets.has(b)) {
				this.bindMissingBuffer(pass, b);
				continue;
			}
			boolean drawn = false;
			for (int w : buffers) drawn |= w == b;
			pass.setUniform("colortex" + b, drawn ? this.targets.write(b) : this.targets.read(b), this.linear);
		}
		this.bindCommon(pass, "gbuffers", true);
	}

	private void bindMissingBuffer(RenderPass pass, int buffer) {
		PackTextures.Bound fill = buffer == 1 ? this.textures.white : this.textures.black;
		pass.setUniform("colortex" + buffer, fill.view(), this.nearest);
	}

	private void bindCommon(RenderPass pass, String stage, boolean world) {
		pass.setUniform("depthtex0", world ? this.targets.depthNoTranslucents() : this.targets.depth(), this.nearest);
		pass.setUniform("depthtex1", this.targets.depthNoTranslucents(), this.nearest);
		pass.setUniform("depthtex2", this.targets.depthNoHand(), this.nearest);
		this.bindFarDepth(pass);
		this.bindShadowMap(pass, this.shadowMap);
		pass.setUniform("noisetex", this.textures.noise.view(), this.textures.noise.sampler());
		this.bindMaterialMaps(pass);
		for (Map.Entry<String, PackTextures.Bound> e : this.textures.custom(stage).entrySet()) {
			pass.setUniform(e.getKey(), e.getValue().view(), e.getValue().sampler());
		}
		this.textures.bindRaw(stage, null);
	}

	private void bindMaterialMaps(RenderPass pass) {
		pass.setUniform("normals", this.textures.flatNormals.view(), this.textures.flatNormals.sampler());
		pass.setUniform("specular", this.textures.black.view(), this.textures.black.sampler());
	}

	private void bindShadowMap(RenderPass pass, @Nullable ShadowMap map) {
		for (int i = 0; i < ShadowMap.COLORS; i++) {
			if (map != null) pass.setUniform("shadowtex" + i, i == 0 ? map.depth() : map.depthNoTranslucents(), this.nearest);
			else pass.setUniform("shadowtex" + i, this.textures.noShadow.view(), this.textures.noShadow.sampler());
			GpuTextureView color = map != null ? map.color(i) : null;
			if (color != null) pass.setUniform("shadowcolor" + i, color, this.linear);
			else pass.setUniform("shadowcolor" + i, this.textures.white.view(), this.textures.white.sampler());
		}
	}

	private void bindShadowPass(RenderPass pass) {
		pass.setUniform(UniformLayout.FRAME_BLOCK, this.frameBuffer);
		pass.setUniform(UniformLayout.DRAW_BLOCK, this.drawBuffer);
		for (int b = 0; b < PackTargets.BUFFERS; b++) {
			if (this.targets.has(b)) pass.setUniform("colortex" + b, this.targets.read(b), this.linear);
			else this.bindMissingBuffer(pass, b);
		}
		pass.setUniform("depthtex0", this.targets.depth(), this.nearest);
		pass.setUniform("depthtex1", this.targets.depthNoTranslucents(), this.nearest);
		pass.setUniform("depthtex2", this.targets.depthNoHand(), this.nearest);
		this.bindFarDepth(pass);
		this.bindShadowMap(pass, null);
		pass.setUniform("noisetex", this.textures.noise.view(), this.textures.noise.sampler());
		this.bindMaterialMaps(pass);
		if (GBUFFER_TEXTURES_IN_SHADOW) {
			for (Map.Entry<String, PackTextures.Bound> e : this.textures.custom("gbuffers").entrySet()) {
				if (this.textures.custom("shadow", e.getKey()) != null) continue;
				pass.setUniform(e.getKey(), e.getValue().view(), e.getValue().sampler());
			}
		}
		for (Map.Entry<String, PackTextures.Bound> e : this.textures.custom("shadow").entrySet()) {
			pass.setUniform(e.getKey(), e.getValue().view(), e.getValue().sampler());
		}
		this.textures.bindRaw("shadow", GBUFFER_TEXTURES_IN_SHADOW ? "gbuffers" : null);
	}

	double entityShadowRange() {
		return this.shadowMap != null ? this.shadowMap.entityRange() : 0.0;
	}

	void entityShadows(FeatureRenderDispatcher.PreparedFrame features) {
		if (this.shadowMap != null && this.frameStarted) this.shadowMap.renderEntities(this.frame, features, this::bindShadowPass);
	}

	void beforeTranslucents(RenderPass main) {
		if (!(main instanceof RestartablePass restartable)) return;
		PackPass.Kind after = this.afterDeferred();
		RenderPassDescriptor before = restartable.afterburner$descriptor();
		if (before == null) return;
		boolean restarted = restartable.afterburner$restartOnto(() -> {
			CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
			if (this.readsDepthNoHandEarly) this.targets.copyDepth(encoder, true);
			this.drawSolidHand();
			this.targets.copyDepth(encoder, false);
			this.run("deferred", "deferred");
			this.drawFarWater();
		}, () -> this.worldPass(before, after));
		if (!restarted) return;
		if (main instanceof PackPass p) p.afterburner$setPackKind(after);
		this.bindWorld(main, after);
	}

	private void drawSolidHand() {
		if (this.handFailed) return;
		try {
			if (this.hand == null) this.hand = new PackHand(Minecraft.getInstance());
			this.drawingHand = true;
			try {
				this.handDrawn = this.hand.drawSolid(Minecraft.getInstance());
			} finally {
				this.drawingHand = false;
			}
		} catch (RuntimeException e) {
			this.handFailed = true;
			LOGGER.error("[Afterburner] {}: drawing the hand before the deferred passes failed, it's drawn after them with this pack", this.name, e);
		}
	}

	void finish(Minecraft mc) {
		if (!this.frameStarted) return;
		this.frameStarted = false;
		if (!this.depthNoHandCopied && this.readsDepthNoHand) this.targets.copyDepth(RenderSystem.getDevice().createCommandEncoder(), true);
		if (!this.centerDepthSampled) this.sampleCenterDepth();
		this.run("composite", "composite");
		RenderTarget main = mc.gameRenderer.mainRenderTarget();
		Upscaler upscaler = this.scaled ? this.upscaler : null;
		if (upscaler != null) {
			GpuTextureView picture = this.targets.read(0);
			if (this.finalPass != null) {
				picture = upscaler.input(this.targets.width, this.targets.height);
				this.draw(this.finalPass, "composite", picture);
			}
			upscaler.run(picture, main.getColorTextureView());
		} else if (this.finalPass != null) {
			this.draw(this.finalPass, "composite", main.getColorTextureView());
		} else {
			try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Afterburner shader pack blit",
					main.getColorTextureView(), Optional.empty())) {
				pass.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.TRACY_BLIT));
				RenderSystem.bindDefaultUniforms(pass);
				pass.setUniform("InSampler", this.targets.read(0), this.nearest);
				pass.draw(3, 1, 0, 0);
			}
		}
	}

	private @Nullable Upscaler upscaler() {
		if (this.upscaler == null && !this.upscalerFailed) {
			Upscaler u = new Upscaler(Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture().getFormat());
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
			if (this.computes != null && this.computes.has(step.name)) this.compute(step.name, stage);
			if (step.program == null) continue;
			if (this.storage != null) this.storage.barrier();
			this.draw(step.program, stage, null);
			this.flip(step.program.buffers(), step.flips);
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
		int mips = this.computeMips.getOrDefault(passName, 0);
		this.textures.bindRaw(stage, null);
		c.run(passName, sampler -> this.texture(sampler, stage, mips), this.targets, this.shadowMap, this.frameBuffer, this.drawBuffer, this.targets.width,
			this.targets.height);
	}

	private PackTextures.@Nullable Bound texture(String sampler, String stage, int mips) {
		PackTextures.Bound custom = this.textures.custom(stage, sampler);
		if (custom != null) return custom;
		if (sampler.startsWith("colortex")) {
			int b = parse(sampler.substring("colortex".length()));
			if (this.targets.has(b)) return new PackTextures.Bound(this.targets.sampled(b, false, (mips >> b & 1) != 0), this.linear);
			return new PackTextures.Bound((b == 1 ? this.textures.white : this.textures.black).view(), this.nearest);
		}
		if (sampler.startsWith("shadowcolor")) {
			GpuTextureView color = this.shadowMap != null ? this.shadowMap.color(parse(sampler.substring("shadowcolor".length()))) : null;
			return color != null ? new PackTextures.Bound(color, this.linear) : this.textures.white;
		}
		return switch (sampler) {
			case "depthtex0" -> new PackTextures.Bound(this.targets.depth(), this.nearest);
			case "depthtex1" -> new PackTextures.Bound(this.targets.depthNoTranslucents(), this.nearest);
			case "depthtex2" -> new PackTextures.Bound(this.targets.depthNoHand(), this.nearest);
			case "dhDepthTex", "dhDepthTex0" -> new PackTextures.Bound(this.targets.farDepth(), this.nearest);
			case "dhDepthTex1" -> new PackTextures.Bound(this.farUnder(), this.nearest);
			case "shadowtex0" -> this.shadowMap != null ? new PackTextures.Bound(this.shadowMap.depth(), this.nearest) : this.textures.noShadow;
			case "shadowtex1" -> this.shadowMap != null ? new PackTextures.Bound(this.shadowMap.depthNoTranslucents(), this.nearest)
				: this.textures.noShadow;
			case "noisetex" -> this.textures.noise;
			case "normals" -> this.textures.flatNormals;
			case "specular" -> this.textures.black;
			default -> null;
		};
	}

	private void draw(PackPipelines.Fullscreen f, String stage, @Nullable GpuTextureView screen) {
		int mips = this.programMips.getOrDefault(f, 0);
		for (int b = 0; b < PackTargets.BUFFERS && mips != 0; b++) {
			if ((mips >> b & 1) != 0 && this.targets.has(b) && f.samplers().contains("colortex" + b)) this.targets.sampled(b, false, true);
		}
		List<RenderPassDescriptor.@Nullable Attachment<Optional<Vector4fc>>> colors = new ArrayList<>();
		if (screen == null) this.targets.drawn(f.buffers(), false);
		for (int b : f.buffers()) colors.add(new RenderPassDescriptor.Attachment<>(screen != null ? screen : this.targets.write(b), Optional.empty()));
		GpuTextureView first = colors.getFirst().textureView();
		int[] area = screen != null ? new int[] {0, 0, first.getWidth(0), first.getHeight(0)}
			: this.targets.area(f.buffers(), this.viewports.getOrDefault(f, PackBufferSpec.Viewport.FULL));
		boolean resized = area[0] != 0 || area[1] != 0 || area[2] != first.getWidth(0) || area[3] != first.getHeight(0);
		RenderPassDescriptor descriptor = new RenderPassDescriptor(() -> "Afterburner " + f.name(), colors, null,
			new RenderPass.RenderArea(area[0], area[1], area[2], area[3]));
		try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor)) {
			if (resized) GlStateManager._viewport(area[0], area[1], area[2], area[3]);
			pass.setPipeline(f.pipeline());
			pass.setUniform(UniformLayout.FRAME_BLOCK, this.frameBuffer);
			pass.setUniform(UniformLayout.DRAW_BLOCK, this.drawBuffer);
			this.bindCommon(pass, stage, false);
			for (String sampler : f.samplers()) {
				if (this.textures.custom(stage, sampler) != null || ExternalBindings.get(sampler) != null) continue;
				if (sampler.startsWith("colortex")) {
					int b = parse(sampler.substring("colortex".length()));
					if (this.targets.has(b)) pass.setUniform(sampler, this.targets.sampled(b, false, (mips >> b & 1) != 0), this.linear);
					else pass.setUniform(sampler, (b == 1 ? this.textures.white : this.textures.black).view(), this.nearest);
				} else if (sampler.equals("Sampler0") || sampler.equals("Sampler2")) {
					pass.setUniform(sampler, this.textures.white.view(), this.textures.white.sampler());
				}
			}
			pass.draw(3, 1, 0, 0);
		}
	}

	private static int parse(String digits) {
		try {
			return Integer.parseInt(digits);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	@Override
	public void close() {
		if (this.upscaler != null) this.upscaler.close();
		if (this.centerDepth != null) this.centerDepth.close();
		if (this.hand != null) this.hand.close();
		if (this.computes != null) this.computes.close();
		this.pipelines.close();
		if (this.storage != null) this.storage.close();
		if (this.shadowMap != null) this.shadowMap.close();
		this.textures.close();
		this.targets.close();
		this.frameBuffer.close();
		this.drawBuffer.close();
		if (this.stageBuffers != null) for (GpuBuffer b : this.stageBuffers) b.close();
		MemoryUtil.memFree(this.frameData);
	}
}
