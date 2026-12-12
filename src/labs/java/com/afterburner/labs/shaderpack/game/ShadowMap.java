package com.afterburner.labs.shaderpack.game;

import com.afterburner.client.mixin.render.ViewAreaAccessor;
import com.afterburner.client.render.ChunkBatcher;
import com.afterburner.labs.mixin.shader.LevelRendererAccessor;
import com.afterburner.labs.shaderpack.PackLoader;
import com.afterburner.labs.shaderpack.PackUniforms;
import com.afterburner.labs.shaderpack.TranslateTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

final class ShadowMap implements AutoCloseable {
	static final int COLORS = 2;
	private static final double MOVE = 4.0;
	private static final float TURN = 0.005F;
	private static final double SECTION_RADIUS = 8.0 * Math.sqrt(3.0);
	private static final float DEPTH = 256.0F;
	private static final double VIEW_WIDEN = 0.1;
	private static final double VIEW_TURN = 0.05;
	private static final Set<String> CLOCKS = Set.of("frameTimeCounter", "frameTime", "frameCounter", "worldTime");
	private static final Set<String> FOLLOWED = Set.of("cameraPosition", "cameraPositionInt", "cameraPositionFract", "previousCameraPosition",
		"previousCameraPositionInt", "previousCameraPositionFract", "eyePosition", "relativeEyePosition", "eyeAltitude", "playerLookVector",
		"gbufferModelView", "gbufferModelViewInverse", "gbufferProjection", "gbufferProjectionInverse", "gbufferPreviousModelView",
		"gbufferPreviousProjection", "shadowModelView", "shadowModelViewInverse", "shadowProjection", "shadowProjectionInverse",
		"sunPosition", "moonPosition", "shadowLightPosition", "upPosition", "endFlashPosition", "sunAngle", "shadowAngle", "worldDay",
		"skyColor", "fogColor", TranslateTarget.SHADOW_FROM_VIEW, TranslateTarget.SHADOW_PROJECTION);
	final int resolution;
	private final float distance;
	private final float interval;
	private final double entityRange;
	private final int @Nullable [] volume;
	private final boolean viewCulled;
	private final double @Nullable [] safe;
	private final double reachEachAxis;
	private final int[] buffers;
	private final Gl.Format[] formats = new Gl.Format[COLORS];
	private final boolean[] clear = new boolean[COLORS];
	private final Vector4f[] clearColors = new Vector4f[COLORS];
	private final List<Integer> textures = new ArrayList<>();
	private final int depth;
	private final int depthSolid;
	private final int[] colors = new int[COLORS];
	private final Gl.Framebuffer framebuffer;
	private final Gl.@Nullable Framebuffer solidFramebuffer;
	private PackPass.@Nullable Kind drawing;

	private final ObjectArrayList<SectionRenderDispatcher.RenderSection> sections = new ObjectArrayList<>();
	private final Matrix4f pickedView = new Matrix4f();
	private final Vector3f pickedForward = new Vector3f(), pickedUp = new Vector3f();
	private double pickedTanX, pickedTanY;
	private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
	private @Nullable ViewArea pickedArea;
	private boolean picked;
	private long pickedSection;
	private double pickedX, pickedY, pickedZ;

	private boolean prepared, any, anyTranslucent;
	private long contents;
	private Object[] summed = new Object[0];
	private byte[] held = new byte[0];
	private static final byte DRAWN = 1, TRANSLUCENT = 2, BLOCK_ENTITIES = 4;
	private final ObjectArrayList<SectionRenderDispatcher.RenderSection> withBlockEntities = new ObjectArrayList<>();
	private final Set<String> written = new HashSet<>();
	private final boolean animated;
	private final List<String> watched = new ArrayList<>();
	private String @Nullable [] compared;
	private double @Nullable [] @Nullable [] drawnValues;
	private boolean valid;
	private final Matrix3f drawnRotation = new Matrix3f();
	private final Matrix3f rotation = new Matrix3f();
	private double drawnX, drawnY, drawnZ;
	private long drawnContents;
	private Shaderpacks.ShadowUpdates drawnMode = Shaderpacks.ShadowUpdates.SMART;
	private boolean drawnEachFrame;
	private final List<int[]> terrainCopies = new ArrayList<>();
	private final List<int[]> solidCopies = new ArrayList<>();
	private boolean terrainSaved, entitiesDrawn;
	private boolean translucentsDrawn;

	ShadowMap(PackLoader.Loaded pack, FrameUniforms frame, int @Nullable [] volume) {
		this.volume = volume;
		String culling = pack.images.shadowCulling;
		this.viewCulled = !culling.equals("false") && !culling.equals("distance") && !(culling.equals("default") && volume != null);
		if (culling.equals("reversed")) {
			double voxel = frame.number("voxelDistance", 0.0);
			this.safe = voxel > 0 ? new double[] {voxel, voxel, voxel}
				: volume != null ? new double[] {volume[0] * 0.5, volume[1] * 0.5, volume[2] * 0.5} : null;
		} else {
			this.safe = this.viewCulled || volume == null ? null : new double[] {volume[0] * 0.5, volume[1] * 0.5, volume[2] * 0.5};
		}
		double renderMul = frame.number("shadowDistanceRenderMul", 1.0);
		this.reachEachAxis = frame.number("shadowDistance", 160.0) * (renderMul > 0 ? renderMul : 1.0);
		org.slf4j.LoggerFactory.getLogger("afterburner").info("[Afterburner] Shadow culling ({}): {}{}", culling, this.viewCulled ? "what can shade the view" : "the whole shadow box",
			this.safe == null ? "" : ", all within " + Arrays.toString(this.safe) + " blocks");
		this.resolution = Mth.clamp((int) frame.number("shadowMapResolution", 1024), 16, 8192);
		this.distance = (float) frame.number("shadowDistance", 160.0);
		this.interval = (float) frame.number("shadowIntervalSize", 2.0);
		this.entityRange = this.distance * frame.number("entityShadowDistanceMul", 1.0);
		TreeSet<Integer> drawn = new TreeSet<>();
		Set<String> used = new HashSet<>();
		for (PackLoader.Program p : pack.programs.values()) {
			if (p.kind() != TranslateTarget.Kind.SHADOW) continue;
			for (int b : p.drawBuffers()) if (b >= 0 && b < COLORS) drawn.add(b);
			used.addAll(p.vs().names());
			used.addAll(p.fs().names());
		}
		for (String image : pack.images.images.keySet()) if (used.contains(image)) this.written.add(image);
		Set<String> clocks = new HashSet<>(CLOCKS), followed = new HashSet<>(FOLLOWED);
		for (PackUniforms.Definition d : pack.customUniforms.definitions()) {
			Set<String> refs = Set.copyOf(List.of(d.source().split("\\W+")));
			if (refs.stream().anyMatch(clocks::contains)) clocks.add(d.name());
			else if (refs.stream().anyMatch(followed::contains)) followed.add(d.name());
		}
		boolean animated = false;
		for (String name : used) {
			if (clocks.contains(name)) animated = true;
			else if (!followed.contains(name) && !this.written.contains(name)) this.watched.add(name);
		}
		this.animated = animated;
		if (drawn.isEmpty()) drawn.add(0);
		this.buffers = drawn.stream().mapToInt(Integer::intValue).toArray();

		this.depth = this.keep(Gl.texture(Gl.Format.DEPTH, this.resolution, this.resolution, true, false));
		Gl.clearDepth(this.depth, 1.0F);
		if (pack.properties.getBoolean("shadowTranslucent", true)) {
			this.depthSolid = this.keep(Gl.texture(Gl.Format.DEPTH, this.resolution, this.resolution, true, false));
			Gl.clearDepth(this.depthSolid, 1.0F);
		} else {
			this.depthSolid = 0;
		}
		for (int b : this.buffers) {
			String format = setting(pack.consts, b, "Format");
			this.formats[b] = format == null ? Gl.Format.RGBA8 : Gl.format(format);
			this.clear[b] = !"false".equals(setting(pack.consts, b, "Clear"));
			String color = setting(pack.consts, b, "ClearColor");
			this.clearColors[b] = color != null ? PackTargets.vec4(color) : new Vector4f(1, 1, 1, 1);
			this.colors[b] = this.keep(Gl.texture(this.formats[b], this.resolution, this.resolution, false, false));
			Vector4f c = this.clearColors[b];
			Gl.clear(this.colors[b], this.formats[b], c.x, c.y, c.z, c.w);
		}
		int bound = Gl.drawFramebuffer();
		this.framebuffer = new Gl.Framebuffer().bind();
		for (int i = 0; i < this.buffers.length; i++) this.framebuffer.color(i, this.colors[this.buffers[i]]);
		this.framebuffer.depth(this.depth).drawBuffers(Gl.all(this.buffers.length));
		if (this.depthSolid != 0) {
			this.solidFramebuffer = new Gl.Framebuffer().bind();
			this.solidFramebuffer.depth(this.depthSolid).drawBuffers(new int[0]);
		} else {
			this.solidFramebuffer = null;
		}
		Gl.bindFramebuffer(bound);
	}

	private static @Nullable String setting(Map<String, String> consts, int buffer, String what) {
		String value = consts.get("shadowcolor" + buffer + what);
		if (value == null && buffer == 0) value = consts.get("shadowcolor" + what);
		return value;
	}

	private int keep(int texture) {
		this.textures.add(texture);
		return texture;
	}

	int[] buffers() {
		return this.buffers;
	}

	Gl.Format format(int buffer) {
		return this.formats[buffer];
	}

	int depth() {
		return this.depth;
	}

	int depthNoTranslucents() {
		return this.depthSolid != 0 ? this.depthSolid : this.depth;
	}

	int color(int buffer) {
		return buffer >= 0 && buffer < COLORS ? this.colors[buffer] : 0;
	}

	Set<String> written() {
		return this.written;
	}

	PackPass.@Nullable Kind drawing(int framebuffer) {
		PackPass.Kind kind = this.drawing;
		if (kind == null) return null;
		Gl.Framebuffer own = kind == PackPass.Kind.SHADOW_DEPTH ? this.solidFramebuffer : this.framebuffer;
		return own != null && own.id == framebuffer ? kind : null;
	}

	void drawBuffers(PackPass.Kind kind, int[] attachments) {
		if (kind != PackPass.Kind.SHADOW_DEPTH) this.framebuffer.drawBuffers(attachments);
	}

	boolean holds(Minecraft mc, FrameUniforms frame, PackUniforms.Inputs inputs) {
		this.prepared = false;
		ViewArea area = ((LevelRendererAccessor) mc.levelRenderer).afterburner$viewArea();
		if (!frame.hasShadow || area == null || mc.level == null) return false;
		Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
		this.prepare(area, mc.level, camera, frame);
		Shaderpacks.ShadowUpdates mode = Shaderpacks.shadowUpdates();
		if (!this.valid || mode == Shaderpacks.ShadowUpdates.EVERY_FRAME || mode != this.drawnMode || this.contents != this.drawnContents) {
			return false;
		}
		if (!frame.shadowView.get3x3(this.rotation).equals(this.drawnRotation)) return false;
		if (!this.sameCell(camera.x, this.drawnX) || !this.sameCell(camera.y, this.drawnY) || !this.sameCell(camera.z, this.drawnZ)) return false;
		if (!this.written.isEmpty() && (Math.floor(camera.x) != Math.floor(this.drawnX) || Math.floor(camera.y) != Math.floor(this.drawnY)
				|| Math.floor(camera.z) != Math.floor(this.drawnZ))) {
			return false;
		}
		String[] names = this.compared;
		double[][] values = this.drawnValues;
		if (names == null || values == null) return false;
		for (int i = 0; i < names.length; i++) {
			if (!near(inputs.get(names[i]), values[i])) return false;
		}
		return true;
	}

	private static boolean near(double @Nullable [] now, double @Nullable [] then) {
		if (now == null || then == null || now.length != then.length) return now == then;
		for (int i = 0; i < now.length; i++) {
			if (!(Math.abs(now[i] - then[i]) <= 1e-3 * Math.max(1.0, Math.abs(then[i])))) return false;
		}
		return true;
	}

	private boolean sameCell(double a, double b) {
		if (this.interval <= 0) return a == b;
		return (long) (a / this.interval) == (long) (b / this.interval);
	}

	private boolean refreshes(Shaderpacks.ShadowUpdates mode) {
		return mode == Shaderpacks.ShadowUpdates.SMART && this.animated;
	}

	void keep(Minecraft mc, FrameUniforms frame) {
		this.prepared = false;
		if (this.refreshes(this.drawnMode) && !this.solidCopies.isEmpty()) this.draw(mc, frame, false);
	}

	void invalidate() {
		this.valid = false;
	}

	private void prepare(ViewArea area, ClientLevel level, Vec3 camera, FrameUniforms frame) {
		boolean changed = this.pick(area, level, camera, frame.shadowView, frame.modelView, frame.viewProjection);
		int n = this.sections.size();
		if (changed) {
			if (this.summed.length < n) {
				this.summed = new Object[n];
				this.held = new byte[n];
			} else {
				Arrays.fill(this.summed, 0, n, null);
			}
		}
		Object[] sections = this.sections.elements();
		for (int i = 0; i < n; i++) {
			SectionRenderDispatcher.CompiledSection compiled = ((SectionRenderDispatcher.RenderSection) sections[i]).getCompiled();
			if (compiled == this.summed[i]) continue;
			this.summed[i] = compiled;
			byte held = compiled.getRenderableBlockEntities().isEmpty() ? 0 : BLOCK_ENTITIES;
			if (!compiled.hasNoRenderableLayers()) {
				held |= DRAWN;
				if (!compiled.isEmpty(RenderType.translucent()) || !compiled.isEmpty(RenderType.tripwire())) held |= TRANSLUCENT;
			}
			this.held[i] = held;
			changed = true;
		}
		if (changed) {
			long contents = n;
			boolean any = false, translucent = false;
			this.withBlockEntities.clear();
			for (int i = 0; i < n; i++) {
				SectionRenderDispatcher.RenderSection section = (SectionRenderDispatcher.RenderSection) sections[i];
				contents = contents * 31 + System.identityHashCode(this.summed[i]);
				contents = contents * 31 + section.getOrigin().asLong();
				byte held = this.held[i];
				any |= (held & DRAWN) != 0;
				translucent |= (held & TRANSLUCENT) != 0;
				if ((held & BLOCK_ENTITIES) != 0) this.withBlockEntities.add(section);
			}
			this.contents = contents;
			this.any = any;
			this.anyTranslucent = translucent;
		}
		this.prepared = true;
	}

	private void remember(Vec3 camera, FrameUniforms frame, PackUniforms.Inputs inputs) {
		this.valid = true;
		this.drawnMode = Shaderpacks.shadowUpdates();
		this.drawnContents = this.contents;
		frame.shadowView.get3x3(this.drawnRotation);
		this.drawnX = camera.x;
		this.drawnY = camera.y;
		this.drawnZ = camera.z;
		if (this.compared == null) {
			this.compared = this.watched.stream().filter(n -> inputs.get(n) != null).toArray(String[]::new);
			this.drawnValues = new double[this.compared.length][];
		}
		for (int i = 0; i < this.compared.length; i++) {
			double[] v = inputs.get(this.compared[i]);
			this.drawnValues[i] = v == null ? null : v.clone();
		}
	}

	void render(Minecraft mc, FrameUniforms frame, PackUniforms.Inputs inputs) {
		ViewArea area = ((LevelRendererAccessor) mc.levelRenderer).afterburner$viewArea();
		if (!frame.hasShadow || area == null || mc.level == null) {
			this.valid = false;
			return;
		}
		Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
		if (!this.prepared) this.prepare(area, mc.level, camera, frame);
		this.prepared = false;
		this.remember(camera, frame, inputs);
		this.draw(mc, frame, true);
	}

	private void draw(Minecraft mc, FrameUniforms frame, boolean full) {
		this.terrainSaved = false;
		this.entitiesDrawn = false;
		boolean split = this.refreshes(this.drawnMode);
		this.drawnEachFrame = split || this.drawnMode == Shaderpacks.ShadowUpdates.EVERY_FRAME;
		Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
		if (full) {
			GpuMarks.mark("shadow clear");
			Gl.clearDepth(this.depth, 1.0F);
			for (int b : this.buffers) {
				Vector4f c = this.clearColors[b];
				if (this.clear[b]) Gl.clear(this.colors[b], this.formats[b], c.x, c.y, c.z, c.w);
			}
			GpuMarks.mark("shadow solid");
			if (this.any) this.drawLayers(frame, camera, split ? Layers.SOLID : Layers.OPAQUE);
			GpuMarks.mark("shadow solid copy");
			if (split) {
				if (this.solidCopies.isEmpty()) this.copies(this.solidCopies, false);
				for (int[] c : this.solidCopies) Gl.copy(c[0], c[1], this.resolution, this.resolution, c[2] != 0);
			}
		} else {
			GpuMarks.mark("shadow solid back");
			for (int[] c : this.solidCopies) Gl.copy(c[1], c[0], this.resolution, this.resolution, c[2] != 0);
		}
		GpuMarks.mark("shadow cutouts");
		if (split && this.any) this.drawLayers(frame, camera, Layers.CUTOUTS);
		GpuMarks.mark("shadow depth copy");
		this.translucentsDrawn = false;
		if (this.depthSolid == 0) return;
		Gl.copy(this.depth, this.depthSolid, this.resolution, this.resolution, true);
		if (!this.any || !this.anyTranslucent) return;
		GpuMarks.mark("shadow translucent");
		this.drawLayers(frame, camera, Layers.TRANSLUCENT);
		this.translucentsDrawn = true;
	}

	private enum Layers {
		SOLID, CUTOUTS, OPAQUE, TRANSLUCENT;

		boolean has(RenderType type) {
			boolean translucent = type == RenderType.translucent() || type == RenderType.tripwire();
			return switch (this) {
				case SOLID -> type == RenderType.solid();
				case CUTOUTS -> !translucent && type != RenderType.solid();
				case OPAQUE -> !translucent;
				case TRANSLUCENT -> translucent;
			};
		}
	}

	private void drawLayers(FrameUniforms frame, Vec3 camera, Layers which) {
		this.begin(PackPass.Kind.SHADOW, this.framebuffer);
		try {
			for (RenderType type : ChunkBatcher.LAYERS) {
				if (!which.has(type)) continue;
				type.setupRenderState();
				try {
					ChunkBatcher.drawShadow(type, this.sections, camera.x, camera.y, camera.z, frame.shadowView, frame.shadowProjection);
				} finally {
					type.clearRenderState();
				}
			}
		} finally {
			this.end();
		}
	}

	private int bound;

	private void begin(PackPass.Kind kind, Gl.Framebuffer target) {
		this.bound = Gl.drawFramebuffer();
		this.drawing = kind;
		target.bind();
		Gl.viewport(this.resolution, this.resolution);
	}

	private void end() {
		this.drawing = null;
		Gl.bindFramebuffer(this.bound);
		RenderSystem.enableCull();
	}

	void renderEntities(Minecraft mc, FrameUniforms frame, DeltaTracker delta, Matrix4fc view) {
		if (!frame.hasShadow || !this.valid || mc.level == null) return;
		Camera camera = mc.gameRenderer.getMainCamera();
		List<Entity> entities = this.entities(mc.level, camera);
		List<BlockEntity> blockEntities = this.blockEntities(camera);
		boolean any = !entities.isEmpty() || !blockEntities.isEmpty();
		if (!any && !this.entitiesDrawn) return;
		if (this.drawnEachFrame && !this.terrainSaved && !this.entitiesDrawn) {
		} else if (!this.terrainSaved) {
			if (this.terrainCopies.isEmpty()) this.copies(this.terrainCopies, true);
			for (int[] c : this.terrainCopies) Gl.copy(c[0], c[1], this.resolution, this.resolution, c[2] != 0);
			this.terrainSaved = true;
		} else if (this.entitiesDrawn) {
			for (int[] c : this.terrainCopies) Gl.copy(c[1], c[0], this.resolution, this.resolution, c[2] != 0);
		}
		this.entitiesDrawn = false;
		if (!any) return;

		this.drawEntities(mc, delta, view, entities, blockEntities, PackPass.Kind.SHADOW, this.framebuffer);
		this.entitiesDrawn = true;
		if (this.solidFramebuffer == null) return;
		if (!this.translucentsDrawn) {
			Gl.copy(this.depth, this.depthSolid, this.resolution, this.resolution, true);
			return;
		}
		this.drawEntities(mc, delta, view, entities, blockEntities, PackPass.Kind.SHADOW_DEPTH, this.solidFramebuffer);
	}

	private List<Entity> entities(ClientLevel level, Camera camera) {
		List<Entity> out = new ArrayList<>();
		if (this.entityRange <= 0.0) return out;
		Vec3 at = camera.getPosition();
		double reach = this.entityRange * this.entityRange;
		for (Entity entity : level.entitiesForRendering()) {
			if (entity.tickCount == 0 || entity.distanceToSqr(at) > reach) continue;
			if (entity instanceof LocalPlayer && camera.getEntity() != entity) continue;
			if (entity != camera.getEntity() && !entity.shouldRender(at.x, at.y, at.z)) continue;
			out.add(entity);
		}
		return out;
	}

	private List<BlockEntity> blockEntities(Camera camera) {
		List<BlockEntity> out = new ArrayList<>();
		if (this.entityRange <= 0.0) return out;
		Vec3 at = camera.getPosition();
		double reach = (this.entityRange + SECTION_RADIUS) * (this.entityRange + SECTION_RADIUS);
		double blockReach = this.entityRange * this.entityRange;
		for (SectionRenderDispatcher.RenderSection section : this.withBlockEntities) {
			BlockPos origin = section.getOrigin();
			if (at.distanceToSqr(origin.getX() + 8, origin.getY() + 8, origin.getZ() + 8) > reach) continue;
			for (BlockEntity be : section.getCompiled().getRenderableBlockEntities()) {
				BlockPos p = be.getBlockPos();
				if (at.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) <= blockReach) out.add(be);
			}
		}
		return out;
	}

	private void drawEntities(Minecraft mc, DeltaTracker delta, Matrix4fc view, List<Entity> entities, List<BlockEntity> blockEntities,
			PackPass.Kind kind, Gl.Framebuffer target) {
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 at = camera.getPosition();
		EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
		BlockEntityRenderDispatcher blocks = mc.getBlockEntityRenderDispatcher();
		MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
		TickRateManager ticks = mc.level.tickRateManager();
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		modelView.set(view);
		RenderSystem.applyModelViewMatrix();
		buffers.endBatch();
		dispatcher.setRenderShadow(false);
		this.begin(kind, target);
		PoseStack pose = new PoseStack();
		try {
			for (Entity entity : entities) {
				float partial = delta.getGameTimeDeltaPartialTick(!ticks.isEntityFrozen(entity));
				double x = Mth.lerp(partial, entity.xOld, entity.getX());
				double y = Mth.lerp(partial, entity.yOld, entity.getY());
				double z = Mth.lerp(partial, entity.zOld, entity.getZ());
				float yaw = Mth.lerp(partial, entity.yRotO, entity.getYRot());
				dispatcher.render(entity, x - at.x, y - at.y, z - at.z, yaw, partial, pose, buffers, dispatcher.getPackedLightCoords(entity, partial));
			}
			float partial = delta.getGameTimeDeltaPartialTick(false);
			for (BlockEntity be : blockEntities) {
				BlockPos p = be.getBlockPos();
				pose.pushPose();
				pose.translate(p.getX() - at.x, p.getY() - at.y, p.getZ() - at.z);
				blocks.render(be, partial, pose, buffers);
				pose.popPose();
			}
			buffers.endBatch();
		} catch (RuntimeException e) {
			buffers.endBatch();
			this.valid = false;
		} finally {
			this.end();
			dispatcher.setRenderShadow(true);
			modelView.popMatrix();
			RenderSystem.applyModelViewMatrix();
		}
	}

	double entityRange() {
		return this.entityRange;
	}

	private void copies(List<int[]> into, boolean solid) {
		into.add(this.copyOf(this.depth, Gl.Format.DEPTH, true));
		if (solid && this.depthSolid != 0) into.add(this.copyOf(this.depthSolid, Gl.Format.DEPTH, true));
		for (int b : this.buffers) into.add(this.copyOf(this.colors[b], this.formats[b], false));
	}

	private int[] copyOf(int texture, Gl.Format format, boolean depth) {
		int copy = this.keep(Gl.texture(format, this.resolution, this.resolution, depth, false));
		return new int[] {texture, copy, depth ? 1 : 0};
	}

	private boolean pick(ViewArea area, ClientLevel level, Vec3 camera, Matrix4fc view, Matrix4fc cameraView, Matrix4fc cameraProjection) {
		SectionPos middle = SectionPos.of(camera);
		long center = middle.asLong();
		Matrix4f toWorld = new Matrix4f(cameraView).invert();
		Vector3f forward = toWorld.transformDirection(0, 0, -1, new Vector3f()).normalize();
		Vector3f up = toWorld.transformDirection(0, 1, 0, new Vector3f()).normalize();
		double tanX = Math.abs(1.0 / cameraProjection.m00()), tanY = Math.abs(1.0 / cameraProjection.m11());
		boolean viewHolds = !this.viewCulled || forward.dot(this.pickedForward) > Math.cos(VIEW_TURN) && up.dot(this.pickedUp) > Math.cos(VIEW_TURN)
			&& tanX <= this.pickedTanX && tanY <= this.pickedTanY;
		if (this.picked && area == this.pickedArea && center == this.pickedSection && camera.distanceToSqr(this.pickedX, this.pickedY, this.pickedZ) < MOVE * MOVE
				&& turnedLittle(view, this.pickedView) && viewHolds) {
			return false;
		}
		this.pickedForward.set(forward);
		this.pickedUp.set(up);
		this.pickedTanX = tanX * 1.05;
		this.pickedTanY = tanY * 1.05;
		this.picked = true;
		this.pickedArea = area;
		this.pickedSection = center;
		this.pickedX = camera.x;
		this.pickedY = camera.y;
		this.pickedZ = camera.z;
		this.pickedView.set(view);
		this.sections.clear();

		double reach = Math.sqrt(2.0 * this.distance * this.distance + DEPTH * DEPTH);
		double margin = SECTION_RADIUS + MOVE + this.interval + 3.0 * TURN * reach;
		double side = this.distance + margin;
		double near = -0.05 + margin;
		double far = -DEPTH - margin;

		Matrix4f inverse = new Matrix4f(view).invert();
		double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
		double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
		Vector3f corner = new Vector3f();
		for (int i = 0; i < 8; i++) {
			inverse.transformPosition((float) ((i & 1) == 0 ? -side : side), (float) ((i & 2) == 0 ? -side : side), (float) ((i & 4) == 0 ? near : far), corner);
			minX = Math.min(minX, corner.x);
			minY = Math.min(minY, corner.y);
			minZ = Math.min(minZ, corner.z);
			maxX = Math.max(maxX, corner.x);
			maxY = Math.max(maxY, corner.y);
			maxZ = Math.max(maxZ, corner.z);
		}
		int volX0 = Integer.MAX_VALUE, volX1 = Integer.MIN_VALUE, volY0 = Integer.MAX_VALUE, volY1 = Integer.MIN_VALUE;
		int volZ0 = Integer.MAX_VALUE, volZ1 = Integer.MIN_VALUE;
		double[] safe = this.safe;
		if (safe != null) {
			volX0 = SectionPos.posToSectionCoord(camera.x - safe[0] - MOVE);
			volX1 = SectionPos.posToSectionCoord(camera.x + safe[0] + MOVE);
			volY0 = SectionPos.posToSectionCoord(camera.y - safe[1] - MOVE);
			volY1 = SectionPos.posToSectionCoord(camera.y + safe[1] + MOVE);
			volZ0 = SectionPos.posToSectionCoord(camera.z - safe[2] - MOVE);
			volZ1 = SectionPos.posToSectionCoord(camera.z + safe[2] + MOVE);
		}
		ViewAreaAccessor grid = (ViewAreaAccessor) area;
		int radiusX = (grid.afterburner$sizeX() - 1) / 2, radiusZ = (grid.afterburner$sizeZ() - 1) / 2;
		int x0 = Math.max(Math.min(SectionPos.posToSectionCoord(camera.x + minX), volX0), middle.x() - radiusX);
		int x1 = Math.min(Math.max(SectionPos.posToSectionCoord(camera.x + maxX), volX1), middle.x() + radiusX);
		int y0 = Math.max(Math.min(SectionPos.posToSectionCoord(camera.y + minY), volY0), level.getMinSection());
		int y1 = Math.min(Math.max(SectionPos.posToSectionCoord(camera.y + maxY), volY1), level.getMaxSection() - 1);
		int z0 = Math.max(Math.min(SectionPos.posToSectionCoord(camera.z + minZ), volZ0), middle.z() - radiusZ);
		int z1 = Math.min(Math.max(SectionPos.posToSectionCoord(camera.z + maxZ), volZ1), middle.z() + radiusZ);

		double[] hull = null;
		double lowest = 0;
		double cullRadius = SECTION_RADIUS + MOVE + this.interval;
		double axisReach = this.reachEachAxis + 8.0 + MOVE;
		double wideX = Math.atan(tanX * 1.05) + VIEW_WIDEN, wideY = Math.atan(tanY * 1.05) + VIEW_WIDEN;
		if (this.viewCulled && wideX < 1.45 && wideY < 1.45) {
			Matrix4f toShadow = new Matrix4f(view).mul(toWorld);
			double viewReach = side * 1.5;
			double fx = viewReach * Math.tan(wideX), fy = viewReach * Math.tan(wideY);
			double[] xs = new double[5], ys = new double[5];
			Vector3f p = new Vector3f();
			lowest = Double.MAX_VALUE;
			for (int i = 0; i < 5; i++) {
				if (i == 0) p.set(0, 0, 0);
				else p.set((float) ((i & 1) == 0 ? -fx : fx), (float) ((i & 2) == 0 ? -fy : fy), (float) -viewReach);
				toShadow.transformPosition(p);
				xs[i] = p.x;
				ys[i] = p.y;
				lowest = Math.min(lowest, p.z);
			}
			hull = hull(xs, ys);
		}
		float m00 = view.m00(), m01 = view.m01(), m02 = view.m02();
		float m10 = view.m10(), m11 = view.m11(), m12 = view.m12();
		float m20 = view.m20(), m21 = view.m21(), m22 = view.m22();
		float m30 = view.m30(), m31 = view.m31(), m32 = view.m32();
		for (int sx = x0; sx <= x1; sx++) {
			double cx = sx * 16 + 8 - camera.x;
			for (int sz = z0; sz <= z1; sz++) {
				double cz = sz * 16 + 8 - camera.z;
				for (int sy = y0; sy <= y1; sy++) {
					double cy = sy * 16 + 8 - camera.y;
					double vx = m00 * cx + m10 * cy + m20 * cz + m30;
					double vy = m01 * cx + m11 * cy + m21 * cz + m31;
					double vz = m02 * cx + m12 * cy + m22 * cz + m32;
					boolean inVolume = sx >= volX0 && sx <= volX1 && sy >= volY0 && sy <= volY1 && sz >= volZ0 && sz <= volZ1;
					if (!inVolume && (Math.abs(vx) > side || Math.abs(vy) > side || vz > near || vz < far)) continue;
					if (!inVolume && this.viewCulled && (Math.abs(cx) > axisReach || Math.abs(cy) > axisReach || Math.abs(cz) > axisReach)) continue;
					if (!inVolume && hull != null && (vz + cullRadius < lowest || outside(hull, vx, vy, cullRadius))) continue;
					SectionRenderDispatcher.RenderSection section = grid.afterburner$sectionAt(this.at.set(sx * 16, sy * 16, sz * 16));
					if (section != null && section.getOrigin().equals(this.at)) this.sections.add(section);
				}
			}
		}
		return true;
	}

	private static double[] hull(double[] xs, double[] ys) {
		int n = xs.length;
		Integer[] order = new Integer[n];
		for (int i = 0; i < n; i++) order[i] = i;
		Arrays.sort(order, (a, b) -> xs[a] != xs[b] ? Double.compare(xs[a], xs[b]) : Double.compare(ys[a], ys[b]));
		int[] h = new int[2 * n];
		int k = 0;
		for (int pass = 0; pass < 2; pass++) {
			int start = k;
			for (int j = 0; j < n; j++) {
				int i = order[pass == 0 ? j : n - 1 - j];
				while (k >= start + 2 && cross(xs, ys, h[k - 2], h[k - 1], i) <= 0) k--;
				h[k++] = i;
			}
			k--;
		}
		if (k < 3) return new double[0];
		double[] edges = new double[3 * k];
		for (int e = 0; e < k; e++) {
			int a = h[e], b = h[(e + 1) % k];
			double dx = xs[b] - xs[a], dy = ys[b] - ys[a];
			double len = Math.sqrt(dx * dx + dy * dy);
			if (len < 1e-9) return new double[0];
			double nx = dy / len, ny = -dx / len;
			edges[3 * e] = nx;
			edges[3 * e + 1] = ny;
			edges[3 * e + 2] = nx * xs[a] + ny * ys[a];
		}
		return edges;
	}

	private static double cross(double[] xs, double[] ys, int o, int a, int b) {
		return (xs[a] - xs[o]) * (ys[b] - ys[o]) - (ys[a] - ys[o]) * (xs[b] - xs[o]);
	}

	private static boolean outside(double[] edges, double x, double y, double radius) {
		for (int e = 0; e < edges.length; e += 3) {
			if (edges[e] * x + edges[e + 1] * y - edges[e + 2] > radius) return true;
		}
		return false;
	}

	private static boolean turnedLittle(Matrix4fc a, Matrix4fc b) {
		return Math.abs(a.m00() - b.m00()) < TURN && Math.abs(a.m01() - b.m01()) < TURN && Math.abs(a.m02() - b.m02()) < TURN
			&& Math.abs(a.m10() - b.m10()) < TURN && Math.abs(a.m11() - b.m11()) < TURN && Math.abs(a.m12() - b.m12()) < TURN
			&& Math.abs(a.m20() - b.m20()) < TURN && Math.abs(a.m21() - b.m21()) < TURN && Math.abs(a.m22() - b.m22()) < TURN;
	}

	@Override
	public void close() {
		this.terrainCopies.clear();
		this.solidCopies.clear();
		this.sections.clear();
		this.withBlockEntities.clear();
		this.summed = new Object[0];
		this.pickedArea = null;
		this.valid = false;
		this.framebuffer.close();
		if (this.solidFramebuffer != null) this.solidFramebuffer.close();
		for (int t : this.textures) Gl.deleteTexture(t);
		this.textures.clear();
	}
}
