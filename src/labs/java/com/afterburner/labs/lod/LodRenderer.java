package com.afterburner.labs.lod;

import com.afterburner.Mobile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;

final class LodRenderer {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	static final VertexFormat FORMAT = VertexFormat.builder(0)
			.addAttribute("Position", GpuFormat.R32_UINT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM)
			.build();
	private static final int VERTEX_BYTES = 8;
	private static final int DETAIL = LodShadowPick.DETAIL;
	private static final long UPLOAD_BUDGET = (Mobile.ACTIVE ? 1L : 2L) << 19;
	private static final long REBUILD_AFTER = 2_000_000_000L;
	private static final double STALE_PENALTY = 1e6;
	private static final long KEEP_NANOS = 10_000_000_000L;
	private static final int MASK = 256;
	private static final Comparator<Node> BY_DISTANCE = Comparator.comparingDouble(n -> n.distance);
	private static final int MASK_ROWS = 64;
	private static final int COPIES_PER_FRAME = 4;
	private static final long WATCH_AFTER_FADE = 1000;
	private static final double PACK_UNDER = 0.35;
	private static final boolean POOL = Boolean.getBoolean("afterburner.lod.pool");
	private static final boolean COUNTERS = Boolean.getBoolean("afterburner.lod.counters");
	private static final long POOL_BYTES = (Mobile.ACTIVE ? 8L : 24L) << 20;
	private static final int VIEW_BYTES = 80;
	private static @Nullable RenderPipeline pipeline, waterPipeline, floorPipeline;
	private static boolean failed;
	static final int ALL = 0, SOLID = 1, WATER = 2;

	private static final class Node {
		final int level, nx, nz;
		int version = -1, quads, waterQuads;
		long builtAt, usedAt;
		int minY, maxY;
		double distance;
		@Nullable GpuBuffer vertices, info;
		long capacity;

		Node(int level, int nx, int nz) {
			this.level = level;
			this.nx = nx;
			this.nz = nz;
		}

		void close() {
			if (vertices != null) vertices.close();
			if (info != null) info.close();
			vertices = info = null;
			capacity = 0;
		}
	}

	final LodWorld world;
	private final LodWorker worker;
	private final Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
	private final ArrayList<Node> draws = new ArrayList<>();
	private final byte[] mask = new byte[MASK * MASK];
	private final byte[] compiled = new byte[MASK * MASK], top = new byte[MASK * MASK], ground = new byte[MASK * MASK];
	private final ByteBuffer maskData = MemoryUtil.memAlloc(MASK * MASK);
	private final ByteBuffer infoData = MemoryUtil.memAlloc(32);
	private final ByteBuffer viewData = MemoryUtil.memCalloc(VIEW_BYTES);
	private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
	private @Nullable GpuBuffer maskBuffer, viewBuffer;
	private final LodShadowPick<Node> shadowPick = new LodShadowPick<>();
	private final LodShadowPick.Setup shadowSetup = new LodShadowPick.Setup();
	private final ShadowHost shadowHost = new ShadowHost();
	private final ByteBuffer shadowViewData = MemoryUtil.memCalloc(VIEW_BYTES);
	private @Nullable GpuBuffer shadowViewBuffer;
	private boolean maskChanged = true, viewChanged = true, closed;
	private int viewDistance = -1, viewX, viewZ;
	private int bandLo, bandHi;
	private final LongOpenHashSet copied = new LongOpenHashSet();
	private final LongLinkedOpenHashSet toCopy = new LongLinkedOpenHashSet();
	private int frame, maxQuads, lodBlocks;
	private final Int2ObjectOpenHashMap<ArrayDeque<GpuBuffer>> pool = new Int2ObjectOpenHashMap<>();
	private long pooledBytes;
	private long cFrames, cDraws, cUniformSets, cMaxDraws, cCreatedVertex, cCreatedInfo, cReused, cPoolHits, cUploadedBytes, cLastLog;
	private int cFrameDraws;
	private long now;
	private int vMinX, vMaxX, vMinZ, vMaxZ;
	private boolean hasSquare;
	private final LongArrayList changedChunks = new LongArrayList();
	private final Long2LongOpenHashMap watched = new Long2LongOpenHashMap();
	private double camX, camZ;
	private @Nullable Frustum frustum;
	private boolean forPack;

	LodRenderer(LodWorld world, LodWorker worker) {
		this.world = world;
		this.worker = worker;
	}

	static RenderPipeline pipeline() {
		if (pipeline == null) {
			pipeline = terrain("far_terrain")
					.withDepthStencilState(DepthStencilState.DEFAULT)
					.withColorTargetState(ColorTargetState.DEFAULT)
					.build();
		}
		return pipeline;
	}

	static RenderPipeline waterPipeline() {
		if (waterPipeline == null) {
			waterPipeline = terrain("far_water")
					.withDepthStencilState(DepthStencilState.DEFAULT)
					.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
					.build();
		}
		return waterPipeline;
	}

	private static RenderPipeline.Builder terrain(String name) {
		Identifier shader = Identifier.fromNamespaceAndPath("afterburner", "core/far_terrain");
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(Identifier.fromNamespaceAndPath("afterburner", "pipeline/" + name))
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER2)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.TERRAIN_INFO)
				.withBindGroupLayout(BindGroupLayout.builder()
						.withUniform("LodNode", UniformType.UNIFORM_BUFFER)
						.withUniform("LodView", UniformType.UNIFORM_BUFFER)
						.withUniform("LodMask", UniformType.TEXEL_BUFFER, GpuFormat.R8_UINT)
						.build())
				.withVertexShader(shader)
				.withFragmentShader(shader)
				.withVertexBinding(0, FORMAT)
				.withPrimitiveTopology(PrimitiveTopology.QUADS);
	}

	static RenderPipeline floorPipeline() {
		if (floorPipeline == null) {
			Identifier shader = Identifier.fromNamespaceAndPath("afterburner", "core/far_water_floor");
			floorPipeline = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
					.withLocation(Identifier.fromNamespaceAndPath("afterburner", "pipeline/far_water_floor"))
					.withBindGroupLayout(BindGroupLayouts.TERRAIN_INFO)
					.withBindGroupLayout(BindGroupLayout.builder()
							.withUniform("LodNode", UniformType.UNIFORM_BUFFER)
							.withUniform("LodView", UniformType.UNIFORM_BUFFER)
							.build())
					.withVertexShader(shader)
					.withFragmentShader(shader)
					.withVertexBinding(0, FORMAT)
					.withPrimitiveTopology(PrimitiveTopology.QUADS)
					.withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN, true))
					.build();
		}
		return floorPipeline;
	}

	void prepare(Minecraft mc, LevelRenderer levelRenderer, ClientLevel level, CameraRenderState camera, @Nullable Matrix4fc packProjection) {
		frame++;
		now = System.nanoTime();
		if (COUNTERS) countFrame();
		draws.clear();
		maxQuads = 0;
		if (failed || closed) return;
		receive();
		Vec3 pos = camera.pos;
		camX = pos.x;
		camZ = pos.z;
		forPack = packProjection != null;
		if (packProjection != null) {
			frustum = new Frustum(camera.viewRotationMatrix, new Matrix4f(packProjection));
			frustum.prepare(pos.x, pos.y, pos.z);
		} else {
			frustum = camera.cullFrustum;
		}
		lodBlocks = LodSettings.drawn() * 16;
		int rd = mc.options.getEffectiveRenderDistance();
		int cx = Mth.floor(pos.x) >> 4, cz = Mth.floor(pos.z) >> 4;
		updateMask(mc, levelRenderer, level, cx, Mth.floor(pos.y) >> 4, cz, rd);
		copyLoaded(level);

		int root = LodMesher.NODE << LodWorld.MAX_LEVEL;
		int minX = Math.floorDiv(Mth.floor(pos.x) - lodBlocks, root), maxX = Math.floorDiv(Mth.floor(pos.x) + lodBlocks, root);
		int minZ = Math.floorDiv(Mth.floor(pos.z) - lodBlocks, root), maxZ = Math.floorDiv(Mth.floor(pos.z) + lodBlocks, root);
		for (int nz = minZ; nz <= maxZ; nz++) {
			for (int nx = minX; nx <= maxX; nx++) visit(LodWorld.MAX_LEVEL, nx, nz);
		}
		draws.sort(BY_DISTANCE);
		int thisFrame = frame;
		worker.requests.values().removeIf(r -> r.world == world && r.frame != thisFrame && !r.taken.get());
		if (frame % 60 == 0) evict();

		if (maxQuads > 0) RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxQuads * 6);
		if (maskBuffer == null) {
			maskBuffer = RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain mask",
					GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, MASK * MASK);
			maskChanged = true;
		}
		if (maskChanged) {
			maskData.clear();
			maskData.put(mask).flip();
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(maskBuffer.slice(), maskData);
			maskChanged = false;
		}
		if (viewBuffer == null) {
			viewBuffer = RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain view",
					GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, VIEW_BYTES);
			viewChanged = true;
		}
		if (viewChanged || packProjection != null) {
			viewData.clear();
			viewData.putInt(world.minY + bandLo * 16).putInt(world.minY + bandHi * 16).putInt(0).putInt(0);
			if (packProjection != null) packProjection.get(16, viewData);
			viewData.clear();
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(viewBuffer.slice(), viewData);
			viewChanged = false;
		}
		if (!forPack && !draws.isEmpty() && RenderSystem.getCompiledPipelineNullable(pipeline()) == null) {
			LOGGER.error("[Afterburner] The far terrain shader didn't load; far terrain is off until restart");
			failed = true;
			draws.clear();
		}
	}

	boolean pickShadow(double cx, double cy, double cz, Matrix4fc view, Matrix4fc projection) {
		LodShadowPick<Node> pick = shadowPick;
		pick.picked.clear();
		pick.maxQuads = 0;
		pick.signature = 0L;
		if (failed || closed || !forPack || !hasSquare || viewDistance < 0) return false;
		LodShadowPick.Setup s = shadowSetup;
		s.camX = cx;
		s.camY = cy;
		s.camZ = cz;
		s.lodBlocks = LodSettings.drawn() * 16;
		s.unit = LodMesher.NODE;
		s.maxLevel = LodWorld.MAX_LEVEL;
		s.minY = world.minY;
		s.height = world.height;
		s.volume = new LodShadowPick.Volume(columns(projection), columns(view), 2.0);
		pick.pick(shadowHost, s);
		if (pick.picked.isEmpty()) return false;
		RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(pick.maxQuads * 6);
		if (shadowViewBuffer == null) {
			shadowViewBuffer = RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain shadow view",
					GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, VIEW_BYTES);
		}
		shadowViewData.clear();
		shadowViewData.putInt(world.minY + bandLo * 16).putInt(world.minY + bandHi * 16).putInt(0).putInt(0);
		projection.get(16, shadowViewData);
		shadowViewData.clear();
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(shadowViewBuffer.slice(), shadowViewData);
		return true;
	}

	private static double[] columns(Matrix4fc m) {
		float[] f = new float[16];
		m.get(f);
		double[] d = new double[16];
		for (int i = 0; i < 16; i++) d[i] = f[i];
		return d;
	}

	long shadowSignature() {
		return shadowPick.signature;
	}

	boolean hasShadowWater() {
		for (Node n : shadowPick.picked) {
			if (n.waterQuads > 0) return true;
		}
		return false;
	}

	void drawShadow(RenderPass pass, CompiledRenderPipeline compiled, GpuBufferSlice terrainUniform, int part) {
		if (shadowViewBuffer == null || shadowPick.picked.isEmpty()) return;
		drawNodes(pass, compiled, terrainUniform, false, part, shadowPick.picked, shadowViewBuffer);
	}

	private final class ShadowHost implements LodShadowPick.Host<Node> {
		@Override
		public @Nullable Node node(int level, int nx, int nz) {
			return nodes.get(LodWorld.key(level, nx, nz));
		}

		@Override
		public boolean built(Node n) {
			return n.version >= 0;
		}

		@Override
		public boolean drawable(Node n) {
			return n.quads > 0 && n.vertices != null;
		}

		@Override
		public int quads(Node n) {
			return n.quads;
		}

		@Override
		public int minY(Node n) {
			return n.minY;
		}

		@Override
		public int maxY(Node n) {
			return n.maxY;
		}

		@Override
		public boolean upToDate(Node n, int level, int nx, int nz) {
			return n.version == world.version(level, nx, nz);
		}

		@Override
		public boolean overlapsSquare(int x0, int z0, int size) {
			return LodRenderer.this.overlapsSquare(x0, z0, size);
		}

		@Override
		public boolean skipped(int level, int x0, int z0, int size, double farthest) {
			return covered(x0, z0, size) && deepInside(x0, z0, size) && farthest < PACK_UNDER * viewDistance * 16;
		}

		@Override
		public long stamp(Node n) {
			return n.builtAt;
		}
	}

	boolean hasDraws() {
		return !draws.isEmpty() && maskBuffer != null && viewBuffer != null;
	}

	boolean hasWater() {
		if (!hasDraws()) return false;
		for (Node n : draws) {
			if (n.waterQuads > 0) return true;
		}
		return false;
	}

	void draw(RenderPass pass, GpuBufferSlice terrainUniform) {
		CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(pipeline());
		if (compiled != null && hasDraws()) drawNodes(pass, compiled, terrainUniform, true, ALL, draws, viewBuffer);
	}

	void drawWith(RenderPass pass, CompiledRenderPipeline compiled, GpuBufferSlice terrainUniform, int part) {
		if (hasDraws()) drawNodes(pass, compiled, terrainUniform, false, part, draws, viewBuffer);
	}

	private void drawNodes(RenderPass pass, CompiledRenderPipeline compiled, GpuBufferSlice terrainUniform, boolean game, int part,
			ArrayList<Node> list, GpuBuffer view) {
		pass.pushDebugGroup(() -> "Afterburner far terrain");
		try {
			pass.setPipeline(compiled);
			pass.setUniform("TerrainUniform", terrainUniform);
			pass.setUniform("Sampler2", Minecraft.getInstance().gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
			if (game) pass.setUniform("LodMask", maskBuffer);
			pass.setUniform("LodView", view);
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			pass.setIndexBuffer(indices.getBuffer(), indices.type());
			for (Node n : list) {
				if (n.vertices == null || n.info == null) continue;
				int solid = n.quads - n.waterQuads;
				int count = part == ALL ? n.quads : part == SOLID ? solid : n.waterQuads;
				if (count == 0) continue;
				pass.setUniform("LodNode", n.info);
				pass.setVertexBuffer(0, n.vertices.slice());
				pass.drawIndexed(count * 6, 1, part == WATER ? solid * 6 : 0, 0, 0);
				if (COUNTERS) {
					cDraws++;
					cUniformSets++;
					cFrameDraws++;
				}
			}
		} finally {
			pass.popDebugGroup();
		}
	}

	private void visit(int level, int nx, int nz) {
		int size = LodMesher.NODE << level;
		int x0 = nx * size, z0 = nz * size;
		double distance = distance(x0, z0, size);
		if (distance > lodBlocks) return;
		long key = LodWorld.key(level, nx, nz);
		Node node = nodes.get(key);
		boolean built = node != null && node.version >= 0;
		double minY = world.minY, maxY = world.minY + world.height;
		if (built && node.quads > 0) {
			minY = node.minY;
			maxY = node.maxY;
		}
		if (!frustum.isVisible(new AABB(x0, minY, z0, x0 + size, maxY, z0 + size))) {
			if (node != null) node.usedAt = now;
			return;
		}
		boolean coarse = level >= 2 && overlapsSquare(x0, z0, size);
		boolean split = level > 0 && (distance < (double) (DETAIL << level) || coarse);
		if (!split) {
			use(level, nx, nz, x0, z0, size, distance);
			return;
		}
		if (built && node.quads == 0 && node.version == world.version(level, nx, nz)) {
			node.usedAt = now;
			return;
		}
		int half = size >> 1;
		boolean ready = true;
		for (int i = 0; i < 4; i++) {
			int cx = nx * 2 + (i & 1), cz = nz * 2 + (i >> 1);
			if (distance(cx * half, cz * half, half) > lodBlocks) continue;
			Node child = nodes.get(LodWorld.key(level - 1, cx, cz));
			if (child == null || child.version < 0) {
				ready = false;
				break;
			}
		}
		if (ready || !built || coarse) {
			for (int i = 0; i < 4; i++) visit(level - 1, nx * 2 + (i & 1), nz * 2 + (i >> 1));
			return;
		}
		use(level, nx, nz, x0, z0, size, distance);
		for (int i = 0; i < 4; i++) {
			int cx = nx * 2 + (i & 1), cz = nz * 2 + (i >> 1);
			double d = distance(cx * half, cz * half, half);
			if (d <= lodBlocks) request(level - 1, cx, cz, d);
		}
	}

	private void use(int level, int nx, int nz, int x0, int z0, int size, double distance) {
		long key = LodWorld.key(level, nx, nz);
		Node node = nodes.get(key);
		if (level <= 1 && covered(x0, z0, size) && deepInside(x0, z0, size)
				&& (!forPack || farthest(x0, z0, size) < PACK_UNDER * viewDistance * 16)) {
			if (node != null) node.usedAt = now;
			return;
		}
		if (node == null) {
			node = new Node(level, nx, nz);
			nodes.put(key, node);
		}
		node.usedAt = now;
		node.distance = distance;
		if (node.version != world.version(level, nx, nz)) {
			if (node.version < 0) request(level, nx, nz, distance);
			else if (now - node.builtAt > REBUILD_AFTER << Math.min(level, 3)) request(level, nx, nz, distance + STALE_PENALTY);
		}
		if (node.quads > 0 && node.vertices != null) {
			draws.add(node);
			maxQuads = Math.max(maxQuads, node.quads);
		}
	}

	private void request(int level, int nx, int nz, double priority) {
		long key = LodWorld.key(level, nx, nz);
		LodWorker.Request r = worker.requests.get(key);
		if (r == null || r.world != world) {
			if (r != null && r.taken.get()) return;
			r = new LodWorker.Request(world, level, nx, nz);
			worker.requests.put(key, r);
			worker.wake();
		}
		r.priority = priority;
		r.frame = frame;
	}

	private double distance(int x0, int z0, int size) {
		double dx = Math.max(0, Math.max(x0 - camX, camX - (x0 + size)));
		double dz = Math.max(0, Math.max(z0 - camZ, camZ - (z0 + size)));
		return Math.sqrt(dx * dx + dz * dz);
	}

	private double farthest(int x0, int z0, int size) {
		double dx = Math.max(Math.abs(x0 - camX), Math.abs(x0 + size - camX));
		double dz = Math.max(Math.abs(z0 - camZ), Math.abs(z0 + size - camZ));
		return Math.sqrt(dx * dx + dz * dz);
	}

	private boolean overlapsSquare(int x0, int z0, int size) {
		if (!hasSquare) return false;
		int a = x0 >> 4, b = (x0 + size - 1) >> 4, c = z0 >> 4, d = (z0 + size - 1) >> 4;
		return b >= vMinX && a <= vMaxX && d >= vMinZ && c <= vMaxZ;
	}

	private boolean covered(int x0, int z0, int size) {
		if (!hasSquare) return false;
		int a = x0 >> 4, b = (x0 + size - 1) >> 4, c = z0 >> 4, d = (z0 + size - 1) >> 4;
		if (a < vMinX || b > vMaxX || c < vMinZ || d > vMaxZ) return false;
		for (int z = c; z <= d; z++) {
			for (int x = a; x <= b; x++) {
				if (mask[(z & 255) << 8 | (x & 255)] != 1) return false;
			}
		}
		return true;
	}

	private void updateMask(Minecraft mc, LevelRenderer levelRenderer, ClientLevel level, int cx, int cy, int cz, int rd) {
		int r = rd + 2;
		int minX = cx - r, maxX = cx + r, minZ = cz - r, maxZ = cz + r;
		if (hasSquare && (minX != vMinX || minZ != vMinZ || maxX != vMaxX || maxZ != vMaxZ)) {
			for (int z = vMinZ; z <= vMaxZ; z++) {
				for (int x = vMinX; x <= vMaxX; x++) {
					if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) continue;
					int i = (z & 255) << 8 | (x & 255);
					compiled[i] = top[i] = ground[i] = 0;
					copied.remove(chunkKey(x, z));
					if (mask[i] != 0) {
						mask[i] = 0;
						maskChanged = true;
					}
				}
			}
		}
		vMinX = minX;
		vMaxX = maxX;
		vMinZ = minZ;
		vMaxZ = maxZ;
		boolean first = !hasSquare;
		hasSquare = true;
		int minSection = world.minY >> 4;
		int lo = Mth.clamp(cy - rd - minSection, 0, 255), hi = Mth.clamp(cy + rd + 1 - minSection, 0, 255);
		boolean moved = false, bandMoved = false;
		if (lo != bandLo || hi != bandHi) {
			bandLo = lo;
			bandHi = hi;
			viewChanged = moved = bandMoved = true;
		}
		int oldX = viewX, oldZ = viewZ;
		boolean sameDistance = rd == viewDistance;
		if (rd != viewDistance || cx != viewX || cz != viewZ) {
			viewDistance = rd;
			viewX = cx;
			viewZ = cz;
			moved = true;
		}
		if (moved && !first) {
			if (LodMaskRows.ON && sameDistance && !bandMoved) {
				LodMaskRows.changed(oldX, oldZ, cx, cz, rd, minX, maxX, minZ, maxZ, this::refresh);
			} else {
				for (int z = minZ; z <= maxZ; z++) {
					for (int x = minX; x <= maxX; x++) refresh(x, z);
				}
			}
		}
		long fade = Util.toMillis(mc.options.chunkSectionFadeInTime().get());
		long millis = Util.getMillis();
		synchronized (changedChunks) {
			for (int k = 0; k < changedChunks.size(); k++) watched.put(changedChunks.getLong(k), millis + fade + WATCH_AFTER_FADE);
			changedChunks.clear();
		}
		for (ObjectIterator<Long2LongMap.Entry> it = watched.long2LongEntrySet().fastIterator(); it.hasNext(); ) {
			Long2LongMap.Entry e = it.next();
			int x = (int) (e.getLongKey() >> 32), z = (int) e.getLongKey();
			if (x < minX || x > maxX || z < minZ || z > maxZ || ask(levelRenderer, level, x, z, fade) || millis > e.getLongValue()) it.remove();
		}
		boolean all = first && (long) (maxX - minX + 1) * (maxZ - minZ + 1) <= 1024;
		int z0 = all ? minZ : minZ + Math.floorMod(frame - minZ, MASK_ROWS), step = all ? 1 : MASK_ROWS;
		for (int z = z0; z <= maxZ; z += step) {
			for (int x = minX; x <= maxX; x++) ask(levelRenderer, level, x, z, fade);
		}
	}

	private boolean ask(LevelRenderer levelRenderer, ClientLevel level, int x, int z, long fade) {
		byte has = 0;
		int i = (z & 255) << 8 | (x & 255);
		LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
		if (chunk != null) {
			Heightmap.Types surface = Heightmap.Types.WORLD_SURFACE;
			int y = chunk.getHeight(surface, 8, 8);
			int low = Math.min(Math.min(y, Math.min(chunk.getHeight(surface, 0, 0), chunk.getHeight(surface, 15, 0))),
					Math.min(chunk.getHeight(surface, 0, 15), chunk.getHeight(surface, 15, 15)));
			top[i] = (byte) Mth.clamp(chunk.getHighestFilledSectionIndex() + 1, 0, 255);
			ground[i] = (byte) Mth.clamp((low - world.minY) >> 4, 0, 255);
			y = Math.min(Math.max(y, world.minY + bandLo * 16), world.minY + bandHi * 16 - 1);
			y = Mth.clamp(y, level.getMinY(), level.getMaxY());
			if (levelRenderer.isSectionCompiledAndVisible(probe.set(x * 16 + 8, y, z * 16 + 8), fade)) has = 1;
		}
		compiled[i] = has;
		refresh(x, z);
		if (chunk != null && (mask[i] != 1 || forPack || !deepInside(x, z))) {
			long key = chunkKey(x, z);
			if (!copied.contains(key)) toCopy.add(key);
		}
		return has != 0;
	}

	private int maskValue(int i, int x, int z) {
		if (compiled[i] == 0 || !inCircle(x, z)) return 0;
		return (top[i] & 255) > bandHi || (ground[i] & 255) < bandLo ? 2 : 1;
	}

	private static final int EDGE = 3;

	private boolean deepInside(int x, int z) {
		return ChunkTrackingView.isInViewDistance(viewX, viewZ, viewDistance - EDGE, x, z);
	}

	private boolean deepInside(int x0, int z0, int size) {
		int a = x0 >> 4, b = (x0 + size - 1) >> 4, c = z0 >> 4, d = (z0 + size - 1) >> 4;
		return deepInside(a, c) && deepInside(a, d) && deepInside(b, c) && deepInside(b, d);
	}

	private boolean inCircle(int x, int z) {
		return ChunkTrackingView.isInViewDistance(viewX, viewZ, viewDistance, x, z);
	}

	private void refresh(int x, int z) {
		int i = (z & 255) << 8 | (x & 255);
		byte value = (byte) maskValue(i, x, z), old = mask[i];
		if (old == value) return;
		mask[i] = value;
		maskChanged = true;
		if (value != 1 && old != 0) {
			long key = chunkKey(x, z);
			copied.remove(key);
			toCopy.add(key);
		}
	}

	private void copyLoaded(ClientLevel level) {
		for (int n = 0; n < COPIES_PER_FRAME && !toCopy.isEmpty() && worker.hasRoom(); n++) {
			long key = toCopy.removeFirstLong();
			int x = (int) (key >> 32), z = (int) key;
			if (x < vMinX || x > vMaxX || z < vMinZ || z > vMaxZ || copied.contains(key)) continue;
			LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
			if (chunk == null || !Lod.lit(level, chunk)) continue;
			worker.add(new LodSnapshot(world, level, chunk));
			copied.add(key);
		}
	}

	private static long chunkKey(int x, int z) {
		return (long) x << 32 | z & 0xFFFFFFFFL;
	}

	void sectionChanged(int x, int z) {
		synchronized (changedChunks) {
			if (changedChunks.size() < 1 << 16) changedChunks.add(chunkKey(x, z));
		}
	}

	void chunkGone(int x, int z) {
		long key = chunkKey(x, z);
		copied.remove(key);
		toCopy.remove(key);
		if (!hasSquare || x < vMinX || x > vMaxX || z < vMinZ || z > vMaxZ) return;
		int i = (z & 255) << 8 | (x & 255);
		compiled[i] = 0;
		if (mask[i] != 0) {
			mask[i] = 0;
			maskChanged = true;
		}
	}

	private void receive() {
		long budget = UPLOAD_BUDGET;
		while (budget > 0) {
			LodWorker.Result result = worker.results.poll();
			if (result == null) break;
			LodMesher.Mesh mesh = result.mesh();
			try {
				if (result.request().world == world) budget -= upload(mesh);
			} finally {
				mesh.free();
			}
		}
	}

	private long upload(LodMesher.Mesh mesh) {
		long key = LodWorld.key(mesh.level(), mesh.nx(), mesh.nz());
		Node node = nodes.get(key);
		if (node == null) {
			node = new Node(mesh.level(), mesh.nx(), mesh.nz());
			node.usedAt = now;
			nodes.put(key, node);
		}
		if (!POOL) node.close();
		int scale = 1 << mesh.level();
		node.version = mesh.version();
		node.builtAt = now;
		node.quads = mesh.quads();
		node.waterQuads = mesh.waterQuads();
		node.minY = world.minY + mesh.minY() * scale;
		node.maxY = world.minY + mesh.maxY() * scale;
		if (mesh.quads() == 0) {
			if (POOL) release(node);
			return 0;
		}
		long bytes = (long) mesh.quads() * 4 * VERTEX_BYTES;
		ByteBuffer data = MemoryUtil.memByteBuffer(mesh.vertices(), (int) bytes);
		if (POOL) {
			long capacity = capacityFor(bytes);
			if (node.vertices != null && node.capacity == capacity) {
				if (COUNTERS) cReused++;
			} else {
				release(node);
				node.vertices = acquire(capacity);
				node.capacity = capacity;
			}
			RenderSystem.getDevice().createCommandEncoder().writeToBuffer(node.vertices.slice(0L, bytes), data);
		} else {
			node.vertices = RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain", GpuBuffer.USAGE_VERTEX, data);
			if (COUNTERS) cCreatedVertex++;
		}
		if (COUNTERS) cUploadedBytes += bytes;
		if (node.info == null) {
			int size = LodMesher.NODE * scale;
			infoData.clear();
			infoData.putInt(mesh.nx() * size).putInt(world.minY).putInt(mesh.nz() * size).putInt(scale);
			infoData.putInt(mesh.level() <= 1 ? 1 : 0).putInt(0).putInt(0).putInt(0);
			infoData.flip();
			node.info = RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain node", GpuBuffer.USAGE_UNIFORM, infoData);
			if (COUNTERS) cCreatedInfo++;
		}
		return bytes;
	}

	private static long capacityFor(long bytes) {
		long need = Math.max(bytes, 4096);
		int shift = Math.max(0, 63 - Long.numberOfLeadingZeros(need) - 3);
		long step = 1L << shift;
		return (need + step - 1) / step * step;
	}

	private GpuBuffer acquire(long capacity) {
		ArrayDeque<GpuBuffer> list = pool.get((int) (capacity >> 3));
		GpuBuffer buffer = list == null ? null : list.pollLast();
		if (buffer != null) {
			pooledBytes -= capacity;
			if (COUNTERS) cPoolHits++;
			return buffer;
		}
		if (COUNTERS) cCreatedVertex++;
		return RenderSystem.getDevice().createBuffer(() -> "Afterburner far terrain", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_COPY_DST, capacity);
	}

	private void release(Node node) {
		GpuBuffer buffer = node.vertices;
		if (buffer == null) return;
		long capacity = node.capacity;
		node.vertices = null;
		node.capacity = 0;
		if (pooledBytes + capacity > POOL_BYTES) {
			buffer.close();
			return;
		}
		pool.computeIfAbsent((int) (capacity >> 3), k -> new ArrayDeque<>()).addLast(buffer);
		pooledBytes += capacity;
	}

	private void countFrame() {
		cFrames++;
		cMaxDraws = Math.max(cMaxDraws, cFrameDraws);
		cFrameDraws = 0;
		if (cLastLog == 0) cLastLog = now;
		if (now - cLastLog >= 5_000_000_000L && cFrames > 0) {
			LOGGER.info("[Afterburner] Far terrain counters (pool {}): {} frames, {} draws ({} a frame, most {}), {} uniform sets, "
					+ "buffers made: {} vertex + {} node, reused in place {}, from pool {}, {} KB uploaded, pooled now {} KB, nodes {}",
					POOL, cFrames, cDraws, cDraws / cFrames, cMaxDraws, cUniformSets, cCreatedVertex, cCreatedInfo, cReused, cPoolHits,
					cUploadedBytes >> 10, pooledBytes >> 10, nodes.size());
			cFrames = cDraws = cUniformSets = cMaxDraws = cCreatedVertex = cCreatedInfo = cReused = cPoolHits = cUploadedBytes = 0;
			cLastLog = now;
		}
	}

	private void evict() {
		long before = now - KEEP_NANOS;
		var it = nodes.values().iterator();
		while (it.hasNext()) {
			Node n = it.next();
			if (n.usedAt < before) {
				if (POOL) release(n);
				n.close();
				it.remove();
			}
		}
	}

	void close() {
		if (closed) return;
		closed = true;
		for (Node n : nodes.values()) n.close();
		nodes.clear();
		for (ArrayDeque<GpuBuffer> list : pool.values()) {
			for (GpuBuffer b : list) b.close();
		}
		pool.clear();
		pooledBytes = 0;
		draws.clear();
		worker.requests.values().removeIf(r -> r.world == world && !r.taken.get());
		if (maskBuffer != null) maskBuffer.close();
		if (viewBuffer != null) viewBuffer.close();
		if (shadowViewBuffer != null) shadowViewBuffer.close();
		maskBuffer = viewBuffer = shadowViewBuffer = null;
		shadowPick.picked.clear();
		MemoryUtil.memFree(maskData);
		MemoryUtil.memFree(infoData);
		MemoryUtil.memFree(viewData);
		MemoryUtil.memFree(shadowViewData);
	}
}
