package com.afterburner.client.render;

import com.afterburner.Afterburner;
import com.afterburner.Features;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChunkBatcher {
	public static final boolean ENABLED = Features.CHUNK_BATCHING.enabled();
	private static final boolean FACES = Features.FACE_CULLING.enabled();
	public static final List<RenderType> LAYERS = RenderType.chunkBufferLayers();
	public static boolean viewAreaSections;
	private static final int TRANSLUCENT_LAYER = LAYERS.indexOf(RenderType.translucent());
	private static final String[] TIMER_LABELS = new String[LAYERS.size()];

	static {
		for (int i = 0; i < LAYERS.size(); i++) {
			RenderType type = LAYERS.get(i);
			TIMER_LABELS[i] = "terrain layer " + (type == RenderType.solid() ? "solid" : type == RenderType.cutoutMipped() ? "cutout_mipped"
					: type == RenderType.cutout() ? "cutout" : type == RenderType.translucent() ? "translucent" : type == RenderType.tripwire() ? "tripwire" : i);
		}
	}
	public static final int VANILLA = 0, COMPACT = 1, EXTENDED = 2, FORMATS = 3;
	private static final long ALIGN = 32;
	private static final long FIRST_VERTEX_BYTES = 256 * 1024, FIRST_INDEX_BYTES = 32 * 1024;
	private static final boolean REUSE = !"false".equals(System.getProperty("afterburner.frameReuse"));
	private static final int RESORT_EVERY = 30;
	private static final boolean TRANSLUCENT_IN_PLACE = Boolean.getBoolean("afterburner.translucentInPlace");
	private static final boolean MOVING_FILL = !"false".equals(System.getProperty("afterburner.movingFill"));
	private static final boolean WIDE = Boolean.getBoolean("afterburner.wideSections");

	private static final boolean PERF_LOG = Boolean.getBoolean("afterburner.perfLog");
	private static long perfFrames, perfNanos, perfPicks, perfFalls, perfLastDraws, perfLastSections, perfLastBuilds, perfLastUpdates;
	private static boolean perfAway;
	private static long perfSetup, perfPrepare, perfMark, perfFill, perfDraw, perfOcclusion, perfWide, perfWideFrames;
	private static final double WIDE_MARGIN = Math.toRadians(15.0);
	private static final double WIDE_MAX_HALF = Math.toRadians(85.0);
	private static final int WIDE_BACK_OFF = 20;
	static final int SWAPPING = -2;

	public static long drawCalls, sectionDraws, builds, updates;

	private static final Long2ObjectOpenHashMap<Region> REGIONS = new Long2ObjectOpenHashMap<>();
	private static final LayerFrame[] FRAMES = new LayerFrame[LAYERS.size()];
	private static final ConcurrentLinkedQueue<SectionRenderDispatcher.RenderSection> CHANGED = new ConcurrentLinkedQueue<>();
	private static final AtomicInteger changedCount = new AtomicInteger();
	private static final AtomicBoolean changedOverflow = new AtomicBoolean();
	private static final ConcurrentLinkedQueue<SectionRenderDispatcher.RenderSection> SPLITS = new ConcurrentLinkedQueue<>();
	private static final AtomicInteger splitCount = new AtomicInteger();
	private static final int MAX_CHANGED = 4096;
	private static SectionRenderDispatcher.RenderSection[] changedNow = new SectionRenderDispatcher.RenderSection[64];
	private static int changedThisFrame;
	private static boolean changedOverflowed;
	private static SectionRenderDispatcher.RenderSection[] splitsNow = new SectionRenderDispatcher.RenderSection[64];
	private static int splitsThisFrame;
	private static Object[] lastVisible = new Object[0];
	private static int lastVisibleCount, listGeneration;
	private static int buildStamps, listStamps;
	private static SectionRenderDispatcher.RenderSection[] listAdded = new SectionRenderDispatcher.RenderSection[64];
	private static SectionRenderDispatcher.RenderSection[] listRemoved = new SectionRenderDispatcher.RenderSection[64];
	private static int listAddedCount, listRemovedCount;
	private static int lastListStamp = -1;
	private static @Nullable SectionRenderDispatcher lastDispatcher;
	private static boolean frameWide;
	private static int frameVersion = 1, frameListVersion, frameWideVersion;
	private static int wideSourceVersion = 1;
	private static boolean occlusion;

	private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> wideSections = new ObjectArrayList<>();
	private static @Nullable SectionOcclusionGraph occlusionGraph;
	private static final Matrix4f cullView = new Matrix4f(), cullProjection = new Matrix4f();
	private static double cullX, cullY, cullZ;
	private static boolean cullValid, frustumCaptured;
	private static boolean widePicked, wideGraph;
	private static int wideBackOff;
	private static Object[] wideLast = new Object[0];
	private static int quadIndices, quadIndexCount;
	private static PointerBuffer offsets = MemoryUtil.memAllocPointer(256);
	private static IntBuffer counts = MemoryUtil.memAllocInt(256), baseVertices = MemoryUtil.memAllocInt(256);
	private static ByteBuffer widened = MemoryUtil.memAlloc(64 * 1024);
	private static int drawing = -1;

	private ChunkBatcher() {
	}

	public static final class SectionMesh {
		static final SectionMesh OWN = new SectionMesh(null, VANILLA, 0, 0, 0, 0, -1, 0, null, null);
		final @Nullable Region region;
		final int format;
		final long vertexOffset, vertexBytes;
		final int baseVertex, indexCount;
		final long indexOffset, indexBytes;
		final int @Nullable [] faces;
		final MeshData.@Nullable SortState sortState;
		int frontIndices, pointOfView = TranslucentCulling.NO_PARTITION;

		SectionMesh(@Nullable Region region, int format, long vertexOffset, long vertexBytes, int baseVertex, int indexCount, long indexOffset,
				long indexBytes, int @Nullable [] faces, MeshData.@Nullable SortState sortState) {
			this.region = region;
			this.format = format;
			this.vertexOffset = vertexOffset;
			this.vertexBytes = vertexBytes;
			this.baseVertex = baseVertex;
			this.indexCount = indexCount;
			this.indexOffset = indexOffset;
			this.indexBytes = indexBytes;
			this.faces = faces;
			this.sortState = sortState;
		}

		void split(BuildStamp stamp) {
			boolean fits = stamp.split() >= 0 && stamp.frontIndices() <= indexCount;
			frontIndices = fits ? stamp.frontIndices() : 0;
			pointOfView = fits ? stamp.pointOfView() : TranslucentCulling.NO_PARTITION;
		}
	}

	public static @Nullable Runnable prepare(MeshData mesh, VertexBuffer buffer) {
		SectionRenderDispatcher.RenderSection section = ((BatchedBuffer) buffer).afterburner$section();
		int layer = ((BatchedBuffer) buffer).afterburner$layer();
		if (section == null || layer < 0) return null;
		BuildStamp stamp = ((Stamped) mesh).afterburner$stamp();
		MeshData.DrawState state = mesh.drawState();
		int count = state.vertexCount();
		if (stamp == null || state.format() != DefaultVertexFormat.BLOCK || state.mode() != VertexFormat.Mode.QUADS || count % 4 != 0) {
			return () -> storeOwn(section, layer, mesh, buffer);
		}
		if (stamp.cancelled().get()) return mesh::close;
		long pos = stamp.section();
		int sx = SectionPos.x(pos), sy = SectionPos.y(pos), sz = SectionPos.z(pos);
		ByteBuffer vertices = mesh.vertexBuffer();
		boolean sorted = mesh.indexBuffer() != null;
		int[] runs = ((TerrainExtras.Holder) mesh).afterburner$blockRuns();
		int[] moved = runs != null ? new int[count / 4] : null;
		int[] faces = FACES && !sorted ? SectionFaces.sort(vertices, count, CompactVertices.BLOCK_SIZE, moved) : null;
		if (faces != null && runs != null) runs = TerrainExtras.moveRuns(runs, moved);
		int slot = ChunkRegions.slot(sx, sy, sz);
		int format = runs != null && CompactVertices.extendedAppliesTo(layer) && CompactVertices.convertExtended(vertices, count, slot, runs) ? EXTENDED
				: CompactVertices.appliesTo(layer) && CompactVertices.convert(vertices, count, slot) ? COMPACT : VANILLA;
		if (format == VANILLA) moveToRegion(vertices, count, (sx & 7) * 16, (sy & 3) * 16, (sz & 7) * 16);
		return () -> {
			try (mesh) {
				if (stamp.cancelled().get() || buffer.isInvalid()) return;
				store(section, layer, stamp, sx, sy, sz, format, vertices, count, faces, mesh.indexBuffer(), state.indexType(), state.indexCount());
			}
		};
	}

	public static @Nullable Runnable prepareIndices(ByteBufferBuilder.Result result, VertexBuffer buffer) {
		SectionRenderDispatcher.RenderSection section = ((BatchedBuffer) buffer).afterburner$section();
		int layer = ((BatchedBuffer) buffer).afterburner$layer();
		if (section == null || layer < 0) return null;
		BuildStamp stamp = ((Stamped) result).afterburner$stamp();
		return () -> {
			try (result) {
				if (stamp != null && stamp.cancelled().get() || buffer.isInvalid()) return;
				SectionMesh mesh = ((BatchedSection) section).afterburner$meshes()[layer];
				if (mesh == null) return;
				if (mesh.region == null) {
					buffer.bind();
					buffer.uploadIndexBuffer(result);
					VertexBuffer.unbind();
					return;
				}
				if (stamp == null || mesh.indexOffset < 0 || mesh.sortState != stamp.sortState()) return;
				ByteBuffer indices = result.byteBuffer();
				int n = indices.remaining() / stamp.indexType().bytes;
				if (n != mesh.indexCount) return;
				mesh.region.indices().upload(mesh.indexOffset, asInts(indices, stamp.indexType(), n));
				mesh.split(stamp);
				((BatchedSection) section).afterburner$meshChanged(layer);
				splitChanged(section);
			}
		};
	}

	public static long[] bufferStats() {
		long[] stats = new long[5];
		stats[0] = REGIONS.size();
		for (Region region : REGIONS.values()) {
			stats[1] += region.vertices.capacity;
			stats[2] += region.vertices.capacity - region.vertices.freeBytes();
			if (region.indices != null) {
				stats[3] += region.indices.capacity;
				stats[4] += region.indices.capacity - region.indices.freeBytes();
			}
		}
		return stats;
	}

	public static int regionIndices(SectionRenderDispatcher.RenderSection section, int layer) {
		SectionMesh mesh = ((BatchedSection) section).afterburner$meshes()[layer];
		return mesh == null ? 0 : mesh.region == null ? -1 : mesh.indexCount;
	}

	private static void moveToRegion(ByteBuffer v, int vertexCount, float dx, float dy, float dz) {
		if (dx == 0 && dy == 0 && dz == 0) return;
		int end = vertexCount * CompactVertices.BLOCK_SIZE;
		for (int at = 0; at < end; at += CompactVertices.BLOCK_SIZE) {
			v.putFloat(at, v.getFloat(at) + dx);
			v.putFloat(at + 4, v.getFloat(at + 4) + dy);
			v.putFloat(at + 8, v.getFloat(at + 8) + dz);
		}
	}

	private static void store(SectionRenderDispatcher.RenderSection section, int layer, BuildStamp stamp, int sx, int sy, int sz, int format,
			ByteBuffer vertices, int vertexCount, int @Nullable [] faces, @Nullable ByteBuffer indices, VertexFormat.IndexType indexType, int indexCount) {
		BlockPos origin = section.getOrigin();
		if (origin.getX() >> 4 != sx || origin.getY() >> 4 != sy || origin.getZ() >> 4 != sz) return;
		SectionMesh[] meshes = ((BatchedSection) section).afterburner$meshes();
		release(meshes, layer);
		long key = ChunkRegions.key(sx, sy, sz);
		Region region = REGIONS.get(key);
		if (region == null) REGIONS.put(key, region = new Region(key, sx >> 3 << 7, sy >> 2 << 6, sz >> 3 << 7));
		int stride = stride(format);
		long bytes = (long) vertexCount * stride;
		long at = region.vertices.alloc(bytes);
		region.vertices.upload(at, vertices.slice(0, (int) bytes));
		SectionMesh mesh;
		if (indices != null) {
			long indexBytes = indexCount * 4L;
			Arena arena = region.indices();
			long indexAt = arena.alloc(indexBytes);
			arena.upload(indexAt, asInts(indices, indexType, indexCount));
			mesh = new SectionMesh(region, format, at, bytes, (int) (at / stride), indexCount, indexAt, indexBytes, null, stamp.sortState());
			mesh.split(stamp);
		} else {
			int quads = vertexCount / 4 * 6;
			growQuadIndices(quads);
			mesh = new SectionMesh(region, format, at, bytes, (int) (at / stride), quads, -1, 0, faces, null);
		}
		meshes[layer] = mesh;
		region.meshes++;
		meshChanged(section, layer);
	}

	private static int stride(int format) {
		return format == COMPACT ? CompactVertices.SIZE : format == EXTENDED ? CompactVertices.EXTENDED_SIZE : CompactVertices.BLOCK_SIZE;
	}

	private static void storeOwn(SectionRenderDispatcher.RenderSection section, int layer, MeshData mesh, VertexBuffer buffer) {
		if (buffer.isInvalid()) {
			mesh.close();
			return;
		}
		SectionMesh[] meshes = ((BatchedSection) section).afterburner$meshes();
		release(meshes, layer);
		buffer.bind();
		buffer.upload(mesh);
		VertexBuffer.unbind();
		meshes[layer] = SectionMesh.OWN;
		meshChanged(section, layer);
	}

	private static void meshChanged(SectionRenderDispatcher.RenderSection section, int layer) {
		((BatchedSection) section).afterburner$meshChanged(layer);
		changed(section);
	}

	public static void changed(SectionRenderDispatcher.RenderSection section) {
		if (changedCount.incrementAndGet() > MAX_CHANGED) {
			changedCount.decrementAndGet();
			changedOverflow.set(true);
			return;
		}
		CHANGED.add(section);
	}

	public static void splitChanged(SectionRenderDispatcher.RenderSection section) {
		if (splitCount.incrementAndGet() > MAX_CHANGED) {
			splitCount.decrementAndGet();
			changedOverflow.set(true);
			return;
		}
		SPLITS.add(section);
	}

	private static void takeChanged() {
		changedOverflowed = changedOverflow.getAndSet(false);
		int n = 0;
		SectionRenderDispatcher.RenderSection section;
		while (n < MAX_CHANGED && (section = CHANGED.poll()) != null) {
			changedCount.decrementAndGet();
			if (n == changedNow.length) changedNow = Arrays.copyOf(changedNow, n * 2);
			changedNow[n++] = section;
		}
		changedThisFrame = n;
		n = 0;
		while (n < MAX_CHANGED && (section = SPLITS.poll()) != null) {
			splitCount.decrementAndGet();
			if (n == splitsNow.length) splitsNow = Arrays.copyOf(splitsNow, n * 2);
			splitsNow[n++] = section;
		}
		splitsThisFrame = n;
	}

	public static int release(SectionMesh @Nullable [] meshes) {
		if (meshes == null) return 0;
		int released = 0;
		for (int layer = 0; layer < meshes.length; layer++) {
			if (meshes[layer] == null) continue;
			released |= 1 << layer;
			release(meshes, layer);
		}
		return released;
	}

	private static void release(SectionMesh[] meshes, int layer) {
		SectionMesh mesh = meshes[layer];
		if (mesh == null) return;
		meshes[layer] = null;
		Region region = mesh.region;
		if (region == null) return;
		region.vertices.free(mesh.vertexOffset, mesh.vertexBytes);
		if (mesh.indexOffset >= 0) region.indices().free(mesh.indexOffset, mesh.indexBytes);
		if (--region.meshes == 0) {
			region.delete();
			REGIONS.remove(region.key, region);
		}
	}

	private static ByteBuffer asInts(ByteBuffer indices, VertexFormat.IndexType type, int count) {
		if (type == VertexFormat.IndexType.INT) return indices.slice(0, count * 4);
		if (widened.capacity() < count * 4) {
			MemoryUtil.memFree(widened);
			widened = MemoryUtil.memAlloc(Math.max(count * 4, widened.capacity() * 2));
		}
		for (int i = 0; i < count; i++) widened.putInt(i * 4, indices.getShort(i * 2) & 0xFFFF);
		return widened.slice(0, count * 4);
	}

	private static void growQuadIndices(int indexCount) {
		if (indexCount <= quadIndexCount) return;
		int quads = Math.max(Math.max(indexCount / 6, quadIndexCount / 6 * 2), 4096);
		IntBuffer pattern = MemoryUtil.memAllocInt(quads * 6);
		for (int q = 0; q < quads; q++) {
			int v = q * 4;
			pattern.put(v).put(v + 1).put(v + 2).put(v + 2).put(v + 3).put(v);
		}
		pattern.flip();
		if (quadIndices == 0) quadIndices = GlStateManager._glGenBuffers();
		GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, quadIndices);
		GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, pattern, GL15C.GL_STATIC_DRAW);
		MemoryUtil.memFree(pattern);
		quadIndexCount = quads * 6;
	}

	public static void world(@Nullable SectionRenderDispatcher dispatcher) {
		if (dispatcher == lastDispatcher) return;
		lastDispatcher = dispatcher;
		resetAll();
	}

	public static void worldChanged() {
		resetAll();
	}

	private static void resetAll() {
		Arrays.fill(FRAMES, null);
		for (Region region : REGIONS.values()) region.delete();
		REGIONS.clear();
		if (lastVisibleCount > 0) Arrays.fill(lastVisible, 0, lastVisibleCount, null);
		lastVisibleCount = 0;
		listGeneration++;
		Arrays.fill(listAdded, null);
		Arrays.fill(listRemoved, null);
		listAddedCount = 0;
		listRemovedCount = 0;
		lastListStamp = -1;
		frameWide = false;
		frameVersion++;
		wideSections.clear();
		Arrays.fill(wideLast, null);
		widePicked = false;
		wideGraph = false;
		wideBackOff = 0;
		wideSourceVersion++;
		frustumCaptured = false;
		cullValid = false;
		occlusion = false;
		CHANGED.clear();
		changedCount.set(0);
		SPLITS.clear();
		splitCount.set(0);
		changedOverflow.set(false);
		if (changedThisFrame > 0) Arrays.fill(changedNow, 0, changedThisFrame, null);
		if (splitsThisFrame > 0) Arrays.fill(splitsNow, 0, splitsThisFrame, null);
		changedThisFrame = 0;
		splitsThisFrame = 0;
		changedOverflowed = false;
	}

	public static void occlusionGraph(@Nullable SectionOcclusionGraph graph) {
		occlusionGraph = graph;
	}

	public static void cullFrustum(double x, double y, double z, Matrix4f view, Matrix4f projection) {
		cullX = x;
		cullY = y;
		cullZ = z;
		cullView.set(view);
		cullProjection.set(projection);
		cullValid = true;
	}

	public static void wideGraphChanged() {
		wideGraph = true;
	}

	public static void frustumCaptured(boolean captured) {
		frustumCaptured = captured;
	}

	public static void draw(RenderType type, ObjectArrayList<SectionRenderDispatcher.RenderSection> visible, double camX, double camY, double camZ,
			Matrix4f modelView, Matrix4f projection) {
		long perfStart = PERF_LOG ? System.nanoTime() : 0L;
		int layer = LAYERS.indexOf(type);
		if (layer < 0) return;
		boolean first = type == RenderType.solid();
		if (first && PERF_LOG) perfFrame();
		long perfT = perfStart;
		if (first) Probe.get().chunksInView(visible, camX, camY, camZ, projection, modelView);
		Probe.get().mark(TIMER_LABELS[layer]);
		if (first) {
			occlusion = OcclusionCulling.ENABLED && OcclusionCulling.beginFrame(modelView, projection, camX, camY, camZ);
			checkList(visible);
			takeChanged();
			chooseSource(visible);
			if (PERF_LOG) {
				perfSetup += System.nanoTime() - perfT;
				perfT = System.nanoTime();
				if (frameWide) {
					perfWide += wideSections.size();
					perfWideFrames++;
				}
			}
		}
		boolean occluding = first ? occlusion : OcclusionCulling.ENABLED && OcclusionCulling.on();
		LayerFrame frame = FRAMES[layer];
		if (frame == null) FRAMES[layer] = frame = new LayerFrame(layer, type);
		ObjectArrayList<SectionRenderDispatcher.RenderSection> source = frameWide ? wideSections : visible;
		frame.prepare(source, frameVersion, changedThisFrame);
		if (PERF_LOG) {
			perfPrepare += System.nanoTime() - perfT;
			perfT = System.nanoTime();
		}
		if (frameWide) {
			if (!frame.markInView(visible)) {
				if (first) {
					pickWide();
					if (widePicked && wideSourceVersion != frameWideVersion) {
						frameWideVersion = wideSourceVersion;
						frameVersion++;
						frame.prepare(wideSections, frameVersion, changedThisFrame);
					}
					if (!widePicked || !frame.markInView(visible)) {
						wideBackOff = WIDE_BACK_OFF;
						frameWide = false;
						frameVersion++;
						frame.prepare(visible, frameVersion, changedThisFrame);
						frame.drawAll();
						if (PERF_LOG) perfFalls++;
					}
				} else {
					wideBackOff = WIDE_BACK_OFF;
					frame.drawAll();
					if (PERF_LOG) perfFalls++;
				}
			}
		} else {
			frame.drawAll();
		}
		if (PERF_LOG) {
			perfMark += System.nanoTime() - perfT;
			perfT = System.nanoTime();
		}
		frame.fill(camX, camY, camZ, occluding);
		if (PERF_LOG) {
			perfFill += System.nanoTime() - perfT;
			perfT = System.nanoTime();
		}
		frame.draw(camX, camY, camZ, modelView, projection);
		if (PERF_LOG) perfDraw += System.nanoTime() - perfT;
		if (type == RenderType.cutout()) {
			long perfO = PERF_LOG ? System.nanoTime() : 0L;
			if (occluding) OcclusionCulling.test(visible, camX, camY, camZ);
			if (PERF_LOG) perfOcclusion += System.nanoTime() - perfO;
			Probe.get().opaqueDrawn();
		}
		if (PERF_LOG) perfNanos += System.nanoTime() - perfStart;
	}

	private static void perfFrame() {
		if (!Minecraft.getInstance().isWindowActive()) perfAway = true;
		if (++perfFrames % 100 != 0) return;
		if (perfAway) {
			perfAway = false;
			perfLastDraws = drawCalls;
			perfLastSections = sectionDraws;
			perfLastBuilds = ChunkBatcher.builds;
			perfLastUpdates = ChunkBatcher.updates;
			OcclusionCulling.resetStats();
			RegionFrustum.nanos = RegionFrustum.passCount = RegionFrustum.fastPasses = RegionFrustum.walked = 0;
			perfSetup = perfPrepare = perfMark = perfFill = perfDraw = perfOcclusion = perfWide = perfWideFrames = 0;
			perfNanos = 0;
			return;
		}
		long draws = drawCalls - perfLastDraws, sections = sectionDraws - perfLastSections;
		long builds = ChunkBatcher.builds - perfLastBuilds, updates = ChunkBatcher.updates - perfLastUpdates;
		perfLastDraws = drawCalls;
		perfLastSections = sectionDraws;
		perfLastBuilds = ChunkBatcher.builds;
		perfLastUpdates = ChunkBatcher.updates;
		double ms = 1e6 * 100.0;
		int rd = Minecraft.getInstance().options.getEffectiveRenderDistance();
		OcclusionCulling.measuring = true;
		long tested = OcclusionCulling.testedSections, hidden = OcclusionCulling.hiddenSections;
		OcclusionCulling.resetStats();
		Afterburner.LOGGER.info("[Afterburner] perf: {} fps rd{}, batcher {} ms [setup {}, prep {}, mark {}, fill {}, draw {}, occlusion {}], {} draws ({} sections of {} in view), wide {}, picks {}, falls {}, builds {}, updates {}, culling {} ({}% of {} hidden), view check {} ms x{} ({} fast, {} sections a pass)",
				Minecraft.getInstance().getFps(), rd, String.format("%.2f", perfNanos / ms),
				String.format("%.2f", perfSetup / ms), String.format("%.2f", perfPrepare / ms), String.format("%.2f", perfMark / ms),
				String.format("%.2f", perfFill / ms), String.format("%.2f", perfDraw / ms),
				String.format("%.2f", perfOcclusion / ms), draws / 100, sections / 100, lastVisibleCount, perfWideFrames == 0 ? 0 : perfWide / perfWideFrames, perfPicks, perfFalls, builds, updates,
				OcclusionCulling.on() ? "on" : "off", tested == 0 ? 0 : hidden * 100 / tested, tested == 0 ? 0 : tested / 100,
				String.format("%.2f", RegionFrustum.passCount == 0 ? 0.0 : RegionFrustum.nanos / 1e6 / RegionFrustum.passCount), RegionFrustum.passCount,
				RegionFrustum.fastPasses, RegionFrustum.fastPasses == 0 ? 0 : RegionFrustum.walked / RegionFrustum.fastPasses);
		RegionFrustum.fastPasses = RegionFrustum.walked = 0;
		RegionFrustum.nanos = RegionFrustum.passCount = 0;
		perfSetup = perfPrepare = perfMark = perfFill = perfDraw = perfOcclusion = perfWide = perfWideFrames = 0;
		perfNanos = 0;
	}

	private static void checkList(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
		Object[] elements = visible.elements();
		int n = visible.size();
		if (n == lastVisibleCount && Arrays.equals(elements, 0, n, lastVisible, 0, n)) {
			listAddedCount = 0;
			listRemovedCount = 0;
			return;
		}
		int stamp = ++listStamps;
		int added = 0, removed = 0;
		for (int k = 0; k < n; k++) {
			BatchedSection built = (BatchedSection) elements[k];
			if (built.afterburner$listStamp() != lastListStamp) {
				if (added == listAdded.length) listAdded = Arrays.copyOf(listAdded, added * 2);
				listAdded[added++] = (SectionRenderDispatcher.RenderSection) elements[k];
			}
			built.afterburner$listStamp(stamp);
		}
		for (int k = 0; k < lastVisibleCount; k++) {
			BatchedSection built = (BatchedSection) lastVisible[k];
			if (built.afterburner$listStamp() != stamp) {
				if (removed == listRemoved.length) listRemoved = Arrays.copyOf(listRemoved, removed * 2);
				listRemoved[removed++] = (SectionRenderDispatcher.RenderSection) lastVisible[k];
			}
		}
		listAddedCount = added;
		listRemovedCount = removed;
		lastListStamp = stamp;
		if (lastVisible.length < n) lastVisible = new Object[Math.max(n, lastVisible.length * 2)];
		System.arraycopy(elements, 0, lastVisible, 0, n);
		if (lastVisibleCount > n) Arrays.fill(lastVisible, n, lastVisibleCount, null);
		lastVisibleCount = n;
		listGeneration++;
	}

	private static void chooseSource(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
		boolean wide = false;
		if (WIDE && !frustumCaptured && occlusionGraph != null && cullValid) {
			if (wideBackOff > 0) {
				wideBackOff--;
			} else {
				if (!widePicked || wideGraph) pickWide();
				wide = widePicked;
			}
		}
		if (wide != frameWide) {
			frameWide = wide;
			frameVersion++;
		}
		if (wide && wideSourceVersion != frameWideVersion) {
			frameWideVersion = wideSourceVersion;
			frameVersion++;
		}
		if (listGeneration != frameListVersion) {
			frameListVersion = listGeneration;
			if (!wide) frameVersion++;
		}
	}

	private static void pickWide() {
		boolean wasPicked = widePicked;
		int before = wideSections.size();
		if (wideLast.length < before) wideLast = new Object[Math.max(before, wideLast.length * 2)];
		System.arraycopy(wideSections.elements(), 0, wideLast, 0, before);
		wideSections.clear();
		widePicked = false;
		wideGraph = false;
		if (cullValid && occlusionGraph != null) {
			float m00 = Math.abs(cullProjection.m00()), m11 = Math.abs(cullProjection.m11());
			if (m00 > 0.0F && m11 > 0.0F && Float.isFinite(m00) && Float.isFinite(m11)) {
				double tanHalfY = 1.0 / m11, tanHalfX = 1.0 / m00;
				double halfY = Math.atan(tanHalfY), halfX = Math.atan(tanHalfX);
				double wideY = Math.min(halfY + WIDE_MARGIN, WIDE_MAX_HALF), wideX = Math.min(halfX + WIDE_MARGIN, WIDE_MAX_HALF);
				Matrix4f wide = new Matrix4f(cullProjection)
						.mul(new Matrix4f().scale((float) (tanHalfX / Math.tan(wideX)), (float) (tanHalfY / Math.tan(wideY)), 1.0F));
				Frustum frustum = new Frustum(cullView, wide);
				frustum.prepare(cullX, cullY, cullZ);
				frustum.offsetToFullyIncludeCameraCube(8);
				occlusionGraph.addSectionsInFrustum(frustum, wideSections);
				widePicked = true;
			}
		}
		int n = wideSections.size();
		boolean same = wasPicked && n == before && Arrays.equals(wideSections.elements(), 0, n, wideLast, 0, before);
		if (wideLast.length < n) wideLast = new Object[Math.max(n, wideLast.length * 2)];
		System.arraycopy(wideSections.elements(), 0, wideLast, 0, n);
		if (!same) wideSourceVersion++;
		if (PERF_LOG) perfPicks++;
	}

	public static int drawingFormat() {
		return drawing;
	}

	public static void drawShadow(RenderType type, List<SectionRenderDispatcher.RenderSection> sections, double camX, double camY, double camZ,
			Matrix4f modelView, Matrix4f projection) {
		int layer = LAYERS.indexOf(type);
		if (layer < 0) return;
		Window window = Minecraft.getInstance().getWindow();
		BufferUploader.invalidate();
		for (int format = VANILLA; format < FORMATS; format++) {
			ShaderInstance shader = format == VANILLA ? RenderSystem.getShader() : CompactVertices.shader(layer);
			if (shader == null) continue;
			drawing = format;
			shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, window);
			shader.apply();
			Uniform offset = shader.CHUNK_OFFSET;
			for (SectionRenderDispatcher.RenderSection section : sections) {
				SectionMesh mesh = ((BatchedSection) section).afterburner$meshes()[layer];
				if (mesh == null || mesh.format != format || ((BatchedSection) section).afterburner$isEmpty(layer)) continue;
				if (mesh.region == null) {
					BlockPos origin = section.getOrigin();
					if (offset != null) {
						offset.set((float) (origin.getX() - camX), (float) (origin.getY() - camY), (float) (origin.getZ() - camZ));
						offset.upload();
					}
					VertexBuffer buffer = section.getBuffer(type);
					buffer.bind();
					buffer.draw();
					drawCalls++;
					continue;
				}
				Region region = mesh.region;
				if (region.deleted) continue;
				if (offset != null) {
					offset.set((float) (region.x - camX), (float) (region.y - camY), (float) (region.z - camZ));
					offset.upload();
				}
				GlStateManager._glBindVertexArray(region.array(format, mesh.indexOffset >= 0));
				GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, mesh.indexCount, GL11C.GL_UNSIGNED_INT, Math.max(mesh.indexOffset, 0), mesh.baseVertex);
				drawCalls++;
				sectionDraws++;
			}
			if (offset != null) offset.set(0.0F, 0.0F, 0.0F);
			shader.clear();
			drawing = -1;
		}
		VertexBuffer.unbind();
	}

	private static final class LayerFrame {
		private static final int HOLDS = 10;
		private static final int PLAIN = 0, FACES = 1, SORTED = 2, OWN = 3;

		private final int layer;
		private final RenderType type;
		private final boolean farFirst;
		private final ArrayList<Region> regions = new ArrayList<>();
		private final ArrayList<Batch> refills = new ArrayList<>();

		SectionRenderDispatcher.RenderSection[] sections = new SectionRenderDispatcher.RenderSection[64];
		int[] sectionOrigin = new int[64 * 3], sectionFirstDraw = new int[64];
		boolean[] dead = new boolean[64];
		int sectionCount, deadCount, appendedCount;
		boolean built;
		boolean builtWide;
		int stamp, builtSourceVersion = -1;

		int draws;
		Batch[] drawBatch = new Batch[256];
		SectionMesh[] drawMesh = new SectionMesh[256];
		long[] drawOffset = new long[256];
		int[] drawCount = new int[256], drawBase = new int[256], drawSection = new int[256], drawPov = new int[256];
		byte[] drawKind = new byte[256];
		boolean[] drawMoves = new boolean[256], drawAlive = new boolean[256];
		float[] drawHolds = new float[256 * HOLDS];
		int[] drawShown = new int[256], drawQuads = new int[256];
		SectionRenderDispatcher.RenderSection[] addingSections = new SectionRenderDispatcher.RenderSection[64];

		boolean occlusion;
		boolean[] early = new boolean[64], filledEarly = new boolean[64];
		boolean filtered;
		int maskedListGeneration = -1;
		boolean[] inView = new boolean[64], filledInView = new boolean[64];
		boolean filled, filledOcclusion, filledFiltered;
		double filledX, filledY, filledZ;
		int fillStamp;
		int ownDraws;
		long shownFaces, allFaces, shownWater, allWater;

		int outOfOrder = -1;

		private boolean settled() {
			return listAddedCount == 0 && listRemovedCount == 0;
		}

		LayerFrame(int layer, RenderType type) {
			this.layer = layer;
			this.type = type;
			this.farFirst = layer == TRANSLUCENT_LAYER;
		}

		void prepare(ObjectArrayList<SectionRenderDispatcher.RenderSection> source, int sourceVersion, int changes) {
			if (!built || !REUSE) {
				rebuild(source, sourceVersion);
				return;
			}
			boolean sourceChanged = builtSourceVersion != sourceVersion;
			if (!sourceChanged && changes == 0) return;
			if (changedOverflowed) {
				rebuild(source, sourceVersion);
				return;
			}
			if (farFirst) {
				boolean changed = sourceChanged || anyChangedMatters(changes);
				if (!TRANSLUCENT_IN_PLACE) {
					if (changed) {
						rebuild(source, sourceVersion);
						return;
					}
					if (splitsThisFrame > 0) refillSplits(splitsThisFrame);
					return;
				}
				if (changed && outOfOrder < 0) outOfOrder = 0;
				if (outOfOrder >= 0 && (++outOfOrder > RESORT_EVERY || frameWide || builtWide || !changed && outOfOrder > 1 && settled())) {
					rebuild(source, sourceVersion);
					return;
				}
				if (changed) {
					if (sourceChanged) update(source, sourceVersion, changes);
					else updateChanged(source, sourceVersion, changes);
					if (!built || builtSourceVersion != sourceVersion) return;
				}
				if (splitsThisFrame > 0) refillSplits(splitsThisFrame);
				return;
			}
			if (sourceChanged) {
				if (frameWide || builtWide) {
					rebuild(source, sourceVersion);
					return;
				}
				update(source, sourceVersion, changes);
			} else {
				updateChanged(source, sourceVersion, changes);
			}
		}

		private boolean anyChangedMatters(int changes) {
			for (int k = 0; k < changes; k++) {
				BatchedSection built = (BatchedSection) changedNow[k];
				if (built.afterburner$frameAt(layer) == stamp && built.afterburner$builtVersion(layer) != built.afterburner$meshVersion(layer)) return true;
			}
			return false;
		}

		private boolean tooMuchLeftOut() {
			return deadCount > Math.max(1024, sectionCount / 2);
		}

		private void refillSplits(int splits) {
			for (int k = 0; k < splits; k++) {
				BatchedSection built = (BatchedSection) splitsNow[k];
				if (built.afterburner$frameAt(layer) != stamp) continue;
				int t = built.afterburner$frameIndex(layer);
				if (t < 0 || t >= sectionCount) continue;
				int first = sectionFirstDraw[t], end = t + 1 < sectionCount ? sectionFirstDraw[t + 1] : draws;
				for (int d = first; d < end; d++) {
					if (drawBatch[d] != null) refill(drawBatch[d]);
				}
			}
		}

		private void rebuild(ObjectArrayList<SectionRenderDispatcher.RenderSection> source, int sourceVersion) {
			builds++;
			outOfOrder = -1;
			stamp = ++buildStamps;
			Arrays.fill(sections, 0, sectionCount, null);
			Arrays.fill(drawMesh, 0, draws, null);
			Arrays.fill(drawBatch, 0, draws, null);
			sectionCount = 0;
			draws = 0;
			deadCount = 0;
			appendedCount = 0;
			ownDraws = 0;
			regions.clear();
			Object[] list = source.elements();
			int n = source.size();
			for (int k = 0; k < n; k++) {
				lookUp((SectionRenderDispatcher.RenderSection) list[farFirst ? n - 1 - k : k]);
			}
			builtSourceVersion = sourceVersion;
			built = true;
			builtWide = frameWide;
			filtered = false;
			filled = false;
		}

		private void update(ObjectArrayList<SectionRenderDispatcher.RenderSection> source, int sourceVersion, int changes) {
			updates++;
			int adding = 0;
			for (int k = 0; k < listRemovedCount; k++) {
				BatchedSection built = (BatchedSection) listRemoved[k];
				if (built.afterburner$frameAt(layer) != stamp) continue;
				int t = built.afterburner$frameIndex(layer);
				built.afterburner$inFrame(layer, 0, -1);
				if (t >= 0 && t < sectionCount && !dead[t]) leaveOut(t);
			}
			for (int k = 0; k < listAddedCount; k++) {
				BatchedSection built = (BatchedSection) listAdded[k];
				if (built.afterburner$frameAt(layer) == stamp) continue;
				built.afterburner$inFrame(layer, stamp, SWAPPING);
				adding = adding(listAdded[k], adding);
			}
			for (int k = 0; k < changes; k++) {
				SectionRenderDispatcher.RenderSection section = changedNow[k];
				BatchedSection built = (BatchedSection) section;
				if (built.afterburner$frameAt(layer) != stamp) continue;
				if (built.afterburner$builtVersion(layer) == built.afterburner$meshVersion(layer)) continue;
				int t = built.afterburner$frameIndex(layer);
				if (t == SWAPPING) continue;
				built.afterburner$inFrame(layer, stamp, SWAPPING);
				if (t >= 0) leaveOut(t);
				adding = adding(section, adding);
			}
			if (tooMuchLeftOut()) {
				rebuild(source, sourceVersion);
				return;
			}
			if (adding > 0) lookUpAdded(adding);
			builtSourceVersion = sourceVersion;
			maskedListGeneration = -1;
			if (!MOVING_FILL) filled = false;
		}

		private void updateChanged(ObjectArrayList<SectionRenderDispatcher.RenderSection> source, int sourceVersion, int changes) {
			updates++;
			int adding = 0;
			for (int k = 0; k < changes; k++) {
				SectionRenderDispatcher.RenderSection section = changedNow[k];
				BatchedSection built = (BatchedSection) section;
				if (built.afterburner$frameAt(layer) != stamp) continue;
				if (built.afterburner$builtVersion(layer) == built.afterburner$meshVersion(layer)) continue;
				int t = built.afterburner$frameIndex(layer);
				if (t == SWAPPING) continue;
				built.afterburner$inFrame(layer, stamp, SWAPPING);
				if (t >= 0) leaveOut(t);
				adding = adding(section, adding);
			}
			if (adding == 0) return;
			if (tooMuchLeftOut()) {
				rebuild(source, sourceVersion);
				return;
			}
			lookUpAdded(adding);
			maskedListGeneration = -1;
			if (!MOVING_FILL) filled = false;
		}

		boolean markInView(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible) {
			if (filtered && maskedListGeneration == listGeneration) return true;
			Arrays.fill(inView, 0, sectionCount, false);
			Object[] list = visible.elements();
			int n = visible.size();
			for (int k = 0; k < n; k++) {
				BatchedSection built = (BatchedSection) list[k];
				if (built.afterburner$frameAt(layer) != stamp) return false;
				int t = built.afterburner$frameIndex(layer);
				if (t >= 0 && t < sectionCount) inView[t] = true;
			}
			filtered = true;
			maskedListGeneration = listGeneration;
			return true;
		}

		void drawAll() {
			filtered = false;
		}

		private void lookUpAdded(int n) {
			for (int k = 0; k < n; k++) {
				lookUp(addingSections[k]);
				addingSections[k] = null;
			}
			appendedCount += n;
		}

		private int adding(SectionRenderDispatcher.RenderSection section, int n) {
			if (n == addingSections.length) addingSections = Arrays.copyOf(addingSections, n * 2);
			addingSections[n] = section;
			return n + 1;
		}

		private int lookUp(SectionRenderDispatcher.RenderSection section) {
			BatchedSection built = (BatchedSection) section;
			int version = built.afterburner$meshVersion(layer);
			SectionMesh mesh = built.afterburner$meshes()[layer];
			if (mesh == null || built.afterburner$isEmpty(layer)) {
				built.afterburner$built(layer, version);
				built.afterburner$inFrame(layer, stamp, -1);
				return -1;
			}
			int index = addSection(section);
			Region region = mesh.region;
			if (region == null) {
				record(null, 0, 0, 0, OWN, index, mesh);
			} else {
				touchRegion(region);
				if (mesh.indexOffset >= 0) record(region.batch(layer, mesh.format, true), mesh.indexOffset, mesh.indexCount, mesh.baseVertex, SORTED, index, mesh);
				else if (mesh.faces != null) record(region.batch(layer, mesh.format, false), 0, mesh.indexCount, mesh.baseVertex, FACES, index, mesh);
				else record(region.batch(layer, mesh.format, false), 0, mesh.indexCount, mesh.baseVertex, PLAIN, index, mesh);
			}
			built.afterburner$built(layer, version);
			built.afterburner$inFrame(layer, stamp, index);
			return index;
		}

		private int addSection(SectionRenderDispatcher.RenderSection section) {
			if (sectionCount == sections.length) {
				int n = sectionCount * 2;
				sections = Arrays.copyOf(sections, n);
				sectionOrigin = Arrays.copyOf(sectionOrigin, n * 3);
				sectionFirstDraw = Arrays.copyOf(sectionFirstDraw, n);
				dead = Arrays.copyOf(dead, n);
				early = Arrays.copyOf(early, n);
				filledEarly = Arrays.copyOf(filledEarly, n);
				inView = Arrays.copyOf(inView, n);
				filledInView = Arrays.copyOf(filledInView, n);
			}
			int i = sectionCount++;
			sections[i] = section;
			BlockPos origin = section.getOrigin();
			sectionOrigin[i * 3] = origin.getX();
			sectionOrigin[i * 3 + 1] = origin.getY();
			sectionOrigin[i * 3 + 2] = origin.getZ();
			sectionFirstDraw[i] = draws;
			dead[i] = false;
			early[i] = true;
			return i;
		}

		private void touchRegion(Region region) {
			if (region.usedAt[layer] != stamp) {
				region.usedAt[layer] = stamp;
				region.clearBatches(layer);
				regions.add(region);
			}
		}

		private void record(@Nullable Batch batch, long indexOffset, int indexCount, int baseVertex, int kind, int section, SectionMesh mesh) {
			if (draws == drawBatch.length) growDraws();
			int i = draws++;
			drawBatch[i] = batch;
			drawMesh[i] = mesh;
			drawOffset[i] = indexOffset;
			drawCount[i] = indexCount;
			drawBase[i] = baseVertex;
			drawKind[i] = (byte) kind;
			drawSection[i] = section;
			drawMoves[i] = false;
			drawAlive[i] = false;
			drawPov[i] = TranslucentCulling.NO_PARTITION;
			drawShown[i] = drawQuads[i] = 0;
			if (batch != null) refill(batch);
			else ownDraws++;
		}

		private void growDraws() {
			int n = draws * 2;
			drawBatch = Arrays.copyOf(drawBatch, n);
			drawMesh = Arrays.copyOf(drawMesh, n);
			drawOffset = Arrays.copyOf(drawOffset, n);
			drawCount = Arrays.copyOf(drawCount, n);
			drawBase = Arrays.copyOf(drawBase, n);
			drawSection = Arrays.copyOf(drawSection, n);
			drawPov = Arrays.copyOf(drawPov, n);
			drawKind = Arrays.copyOf(drawKind, n);
			drawMoves = Arrays.copyOf(drawMoves, n);
			drawAlive = Arrays.copyOf(drawAlive, n);
			drawHolds = Arrays.copyOf(drawHolds, n * HOLDS);
			drawShown = Arrays.copyOf(drawShown, n);
			drawQuads = Arrays.copyOf(drawQuads, n);
		}

		private void leaveOut(int t) {
			dead[t] = true;
			deadCount++;
			int first = sectionFirstDraw[t], end = t + 1 < sectionCount ? sectionFirstDraw[t + 1] : draws;
			for (int d = first; d < end; d++) {
				drawMesh[d] = null;
				drawAlive[d] = false;
				if (drawBatch[d] != null) refill(drawBatch[d]);
				else ownDraws--;
				uncount(d);
			}
		}

		private void refill(Batch batch) {
			if (!filled || batch.refill) return;
			batch.refill = true;
			refills.add(batch);
		}

		void fill(double cx, double cy, double cz, boolean occlusion) {
			this.occlusion = occlusion;
			int bx = Mth.floor(cx), by = Mth.floor(cy), bz = Mth.floor(cz);
			if (occlusion) sortOut(cx, cy, cz);
			int fill = ++fillStamp;
			boolean moved = cx != filledX || cy != filledY || cz != filledZ;
			boolean partial = filled && (MOVING_FILL || !moved) && occlusion == filledOcclusion && filtered == filledFiltered;
			boolean dirty = !partial;
			if (ownDraws > 0) dirty = true;
			for (int k = 0; k < refills.size(); k++) {
				Batch batch = refills.get(k);
				batch.refill = false;
				if (partial) {
					batch.dirtyAt = fill;
					dirty = true;
				}
			}
			refills.clear();
			if (partial && (occlusion || filtered || moved)) {
				for (int i = 0; i < draws; i++) {
					Batch batch = drawBatch[i];
					if (batch == null || batch.dirtyAt == fill) continue;
					int t = drawSection[i];
					if (deadCount > 0 && dead[t]) continue;
					if (occlusion && early[t] != filledEarly[t] || filtered && inView[t] != filledInView[t]
							|| moved && drawMoves[i] && !holds(i, cx, cy, cz, bx, by, bz)) {
						batch.dirtyAt = fill;
						dirty = true;
					}
				}
			}
			long faceTotal = SectionFaces.totalQuads, faceDrawn = SectionFaces.drawnQuads;
			long waterTotal = TranslucentCulling.totalQuads, waterDrawn = TranslucentCulling.drawnQuads;
			if (!partial) shownFaces = allFaces = shownWater = allWater = 0;
			if (dirty) {
				for (int i = 0; i < draws; i++) fillOne(i, partial, fill, cx, cy, cz, bx, by, bz);
			}
			SectionFaces.totalQuads = faceTotal + allFaces;
			SectionFaces.drawnQuads = faceDrawn + shownFaces;
			TranslucentCulling.totalQuads = waterTotal + allWater;
			TranslucentCulling.drawnQuads = waterDrawn + shownWater;
			filled = true;
			filledX = cx;
			filledY = cy;
			filledZ = cz;
			filledOcclusion = occlusion;
			filledFiltered = filtered;
			if (occlusion) {
				if (filledEarly.length < sectionCount) filledEarly = Arrays.copyOf(filledEarly, sections.length);
				System.arraycopy(early, 0, filledEarly, 0, sectionCount);
			}
			if (filtered) {
				if (filledInView.length < sectionCount) filledInView = new boolean[inView.length];
				System.arraycopy(inView, 0, filledInView, 0, sectionCount);
			}
		}

		private void fillOne(int i, boolean partial, int fill, double cx, double cy, double cz, int bx, int by, int bz) {
			int t = drawSection[i];
			if (drawKind[i] == OWN) {
				drawAlive[i] = !(deadCount > 0 && dead[t]) && (!filtered || inView[t]) && (!occlusion || early[t]);
				return;
			}
			Batch batch = drawBatch[i];
			if (partial && batch.dirtyAt != fill) return;
			if (batch.filledAt != fill) {
				batch.size = 0;
				batch.filledAt = fill;
			}
			if (partial) uncount(i);
			if (deadCount > 0 && dead[t] || filtered && !inView[t] || occlusion && !early[t]) {
				drawMoves[i] = false;
				return;
			}
			fillDraw(i, batch, cx, cy, cz, bx, by, bz);
		}

		private void fillDraw(int i, Batch batch, double cx, double cy, double cz, int bx, int by, int bz) {
			drawMoves[i] = false;
			int t = drawSection[i] * 3;
			switch (drawKind[i]) {
				case FACES -> {
					double x = cx - sectionOrigin[t], y = cy - sectionOrigin[t + 1], z = cz - sectionOrigin[t + 2];
					long drawn = SectionFaces.drawnQuads, total = SectionFaces.totalQuads;
					SectionFaces.addVisible(batch, drawMesh[i].faces, drawBase[i], x, y, z);
					drawShown[i] = (int) (SectionFaces.drawnQuads - drawn);
					drawQuads[i] = (int) (SectionFaces.totalQuads - total);
					shownFaces += drawShown[i];
					allFaces += drawQuads[i];
					drawMoves[i] = MOVING_FILL && SectionFaces.holds(drawMesh[i].faces, x, y, z, drawHolds, i * HOLDS);
				}
				case SORTED -> {
					SectionMesh mesh = drawMesh[i];
					int count = mesh.indexCount;
					if (mesh.pointOfView != TranslucentCulling.NO_PARTITION) {
						int pov = TranslucentCulling.pointOfView(bx, by, bz, sectionOrigin[t], sectionOrigin[t + 1], sectionOrigin[t + 2]);
						if (TranslucentCulling.holds(mesh.pointOfView, pov)) count = mesh.frontIndices;
						drawPov[i] = pov;
						drawMoves[i] = MOVING_FILL;
					}
					TranslucentCulling.totalQuads += mesh.indexCount / 6;
					TranslucentCulling.drawnQuads += count / 6;
					drawShown[i] = count / 6;
					drawQuads[i] = mesh.indexCount / 6;
					shownWater += drawShown[i];
					allWater += drawQuads[i];
					if (count > 0) batch.add(mesh.indexOffset, count, mesh.baseVertex);
				}
				default -> batch.add(drawOffset[i], drawCount[i], drawBase[i]);
			}
		}

		private boolean holds(int i, double cx, double cy, double cz, int bx, int by, int bz) {
			int t = drawSection[i] * 3;
			if (drawKind[i] == SORTED) {
				SectionMesh mesh = drawMesh[i];
				if (mesh.pointOfView == TranslucentCulling.NO_PARTITION) return true;
				return drawPov[i] == TranslucentCulling.pointOfView(bx, by, bz, sectionOrigin[t], sectionOrigin[t + 1], sectionOrigin[t + 2]);
			}
			double x = cx - sectionOrigin[t], y = cy - sectionOrigin[t + 1], z = cz - sectionOrigin[t + 2];
			return SectionFaces.holdsAt(drawHolds, i * HOLDS, x, y, z);
		}

		private void uncount(int i) {
			if (drawKind[i] == FACES) {
				shownFaces -= drawShown[i];
				allFaces -= drawQuads[i];
			} else if (drawKind[i] == SORTED) {
				shownWater -= drawShown[i];
				allWater -= drawQuads[i];
			}
		}

		private void sortOut(double cx, double cy, double cz) {
			int leftOut = 0;
			for (int t = 0; t < sectionCount; t++) {
				boolean early = !OcclusionCulling.leftOut(sections[t], cx, cy, cz);
				this.early[t] = early;
				if (!early) leftOut++;
			}
			if (OcclusionCulling.measuring) OcclusionCulling.leftOutSections += leftOut;
		}

		void draw(double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection) {
			Window window = Minecraft.getInstance().getWindow();
			BufferUploader.invalidate();
			for (int format = VANILLA; format < FORMATS; format++) {
				ShaderInstance shader = format == VANILLA ? RenderSystem.getShader() : CompactVertices.shader(layer);
				if (shader == null) continue;
				Uniform offset = null;
				boolean applied = false;
				for (int r = 0; r < regions.size(); r++) {
					Region region = regions.get(r);
					if (region.deleted) continue;
					for (int sorted = 0; sorted < 2; sorted++) {
						Batch batch = region.batchOrNull(layer, format, sorted == 1);
						if (batch == null || batch.size == 0) continue;
						if (!applied) {
							drawing = format;
							shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, window);
							shader.apply();
							offset = shader.CHUNK_OFFSET;
							applied = true;
						}
						if (offset != null) {
							offset.set((float) (region.x - camX), (float) (region.y - camY), (float) (region.z - camZ));
							offset.upload();
						}
						GlStateManager._glBindVertexArray(region.array(format, sorted == 1));
						batch.draw();
					}
				}
				if (applied) {
					if (offset != null) offset.set(0.0F, 0.0F, 0.0F);
					shader.clear();
					drawing = -1;
				}
			}
			drawOwn(camX, camY, camZ, modelView, projection, window);
			VertexBuffer.unbind();
		}

		private void drawOwn(double camX, double camY, double camZ, Matrix4f modelView, Matrix4f projection, Window window) {
			if (ownDraws == 0) return;
			boolean any = false;
			for (int i = 0; i < draws && !any; i++) any = drawKind[i] == OWN && drawAlive[i];
			if (!any) return;
			ShaderInstance shader = RenderSystem.getShader();
			if (shader == null) return;
			shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, window);
			shader.apply();
			Uniform offset = shader.CHUNK_OFFSET;
			for (int i = 0; i < draws; i++) {
				if (drawKind[i] != OWN || !drawAlive[i]) continue;
				SectionRenderDispatcher.RenderSection section = sections[drawSection[i]];
				BlockPos origin = section.getOrigin();
				if (offset != null) {
					offset.set((float) (origin.getX() - camX), (float) (origin.getY() - camY), (float) (origin.getZ() - camZ));
					offset.upload();
				}
				VertexBuffer buffer = section.getBuffer(type);
				buffer.bind();
				buffer.draw();
				drawCalls++;
			}
			if (offset != null) offset.set(0.0F, 0.0F, 0.0F);
			shader.clear();
		}
	}

	static final class Batch implements SectionFaces.Sink {
		int size;
		int filledAt = -1, dirtyAt = -1;
		boolean refill;
		int[] indexCounts = new int[16], baseVertex = new int[16];
		long[] indexOffsets = new long[16];

		@Override
		public void add(int indexCount, int baseVertex) {
			add(0, indexCount, baseVertex);
		}

		void add(long indexOffset, int indexCount, int base) {
			if (size == indexCounts.length) {
				indexCounts = java.util.Arrays.copyOf(indexCounts, size * 2);
				baseVertex = java.util.Arrays.copyOf(baseVertex, size * 2);
				indexOffsets = java.util.Arrays.copyOf(indexOffsets, size * 2);
			}
			indexCounts[size] = indexCount;
			indexOffsets[size] = indexOffset;
			baseVertex[size] = base;
			size++;
		}

		void draw() {
			if (size == 0) return;
			drawCalls++;
			sectionDraws += size;
			if (size == 1) {
				GL32C.glDrawElementsBaseVertex(GL11C.GL_TRIANGLES, indexCounts[0], GL11C.GL_UNSIGNED_INT, indexOffsets[0], baseVertex[0]);
				return;
			}
			if (counts.capacity() < size) {
				int capacity = Math.max(size, counts.capacity() * 2);
				MemoryUtil.memFree(offsets);
				MemoryUtil.memFree(counts);
				MemoryUtil.memFree(baseVertices);
				offsets = MemoryUtil.memAllocPointer(capacity);
				counts = MemoryUtil.memAllocInt(capacity);
				baseVertices = MemoryUtil.memAllocInt(capacity);
			}
			for (int i = 0; i < size; i++) {
				offsets.put(i, indexOffsets[i]);
				counts.put(i, indexCounts[i]);
				baseVertices.put(i, baseVertex[i]);
			}
			offsets.position(0).limit(size);
			counts.position(0).limit(size);
			baseVertices.position(0).limit(size);
			GL32C.glMultiDrawElementsBaseVertex(GL11C.GL_TRIANGLES, counts, GL11C.GL_UNSIGNED_INT, offsets, baseVertices);
			offsets.clear();
			counts.clear();
			baseVertices.clear();
		}
	}

	static final class Region {
		final long key;
		final int x, y, z;
		final Arena vertices = new Arena(FIRST_VERTEX_BYTES);
		private @Nullable Arena indices;
		int meshes;
		private final int[] arrays = new int[FORMATS * 2], madeForVertices = new int[FORMATS * 2], madeForIndices = new int[FORMATS * 2];
		private final Batch[] batches = new Batch[LAYERS.size() * FORMATS * 2];
		final int[] usedAt = new int[LAYERS.size()];
		boolean deleted;

		Region(long key, int x, int y, int z) {
			this.key = key;
			this.x = x;
			this.y = y;
			this.z = z;
		}

		private static int batchIndex(int layer, int format, boolean sorted) {
			return (layer * FORMATS + format) * 2 + (sorted ? 1 : 0);
		}

		Batch batch(int layer, int format, boolean sorted) {
			int i = batchIndex(layer, format, sorted);
			Batch batch = batches[i];
			if (batch == null) batches[i] = batch = new Batch();
			return batch;
		}

		@Nullable Batch batchOrNull(int layer, int format, boolean sorted) {
			return batches[batchIndex(layer, format, sorted)];
		}

		void clearBatches(int layer) {
			for (int format = 0; format < FORMATS; format++) {
				for (int sorted = 0; sorted < 2; sorted++) {
					Batch batch = batchOrNull(layer, format, sorted == 1);
					if (batch == null) continue;
					batch.size = 0;
					batch.filledAt = batch.dirtyAt = -1;
					batch.refill = false;
				}
			}
		}

		Arena indices() {
			if (indices == null) indices = new Arena(FIRST_INDEX_BYTES);
			return indices;
		}

		int array(int format, boolean sorted) {
			int i = format * 2 + (sorted ? 1 : 0);
			Arena index = sorted ? indices() : null;
			if (arrays[i] == 0 || madeForVertices[i] != vertices.generation || index != null && madeForIndices[i] != index.generation) {
				if (arrays[i] != 0) RenderSystem.glDeleteVertexArrays(arrays[i]);
				arrays[i] = makeArray(format, vertices.buffer, index != null ? index.buffer : quadIndices);
				madeForVertices[i] = vertices.generation;
				madeForIndices[i] = index != null ? index.generation : 0;
			}
			return arrays[i];
		}

		void delete() {
			for (int i = 0; i < arrays.length; i++) {
				if (arrays[i] != 0) RenderSystem.glDeleteVertexArrays(arrays[i]);
				arrays[i] = 0;
			}
			vertices.delete();
			if (indices != null) indices.delete();
			deleted = true;
		}
	}

	private static int makeArray(int format, int vertexBuffer, int indexBuffer) {
		int array = GlStateManager._glGenVertexArrays();
		GlStateManager._glBindVertexArray(array);
		GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, vertexBuffer);
		if (format != VANILLA) {
			int stride = stride(format);
			GlStateManager._enableVertexAttribArray(0);
			GlStateManager._vertexAttribIPointer(0, 4, GL11C.GL_UNSIGNED_SHORT, stride, 0);
			GlStateManager._enableVertexAttribArray(1);
			GlStateManager._vertexAttribPointer(1, 4, GL11C.GL_UNSIGNED_BYTE, true, stride, 8);
			GlStateManager._enableVertexAttribArray(2);
			GlStateManager._vertexAttribPointer(2, 2, GL11C.GL_UNSIGNED_SHORT, true, stride, 12);
			if (format == EXTENDED) {
				GlStateManager._enableVertexAttribArray(3);
				GlStateManager._vertexAttribPointer(3, 2, GL11C.GL_UNSIGNED_SHORT, true, stride, 16);
				GlStateManager._enableVertexAttribArray(4);
				GlStateManager._vertexAttribPointer(4, 4, GL11C.GL_BYTE, true, stride, 20);
				GlStateManager._enableVertexAttribArray(5);
				GlStateManager._vertexAttribIPointer(5, 2, GL11C.GL_UNSIGNED_SHORT, stride, 24);
			}
		} else {
			DefaultVertexFormat.BLOCK.setupBufferState();
		}
		GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
		return array;
	}

	static final class Arena {
		int buffer;
		long capacity;
		int generation = 1;
		private final TreeMap<Long, Long> free = new TreeMap<>();

		Arena(long capacity) {
			this.capacity = capacity;
			buffer = make(capacity);
			free.put(0L, capacity);
		}

		private static int make(long bytes) {
			int buffer = GlStateManager._glGenBuffers();
			GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, buffer);
			GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, bytes, GL15C.GL_STATIC_DRAW);
			return buffer;
		}

		private static long align(long bytes) {
			return (bytes + ALIGN - 1) & -ALIGN;
		}

		long alloc(long bytes) {
			long size = align(bytes);
			while (true) {
				for (Map.Entry<Long, Long> piece : free.entrySet()) {
					long length = piece.getValue();
					if (length < size) continue;
					long at = piece.getKey();
					free.remove(at);
					if (length > size) free.put(at + size, length - size);
					return at;
				}
				grow(size);
			}
		}

		void free(long at, long bytes) {
			long start = at, length = align(bytes);
			Map.Entry<Long, Long> before = free.floorEntry(at);
			if (before != null && before.getKey() + before.getValue() == at) {
				start = before.getKey();
				length += before.getValue();
			}
			Long after = free.remove(at + align(bytes));
			if (after != null) length += after;
			free.put(start, length);
		}

		private void grow(long need) {
			long bigger = Math.max(capacity * 2, align(capacity + need));
			int replacement = make(bigger);
			GlStateManager._glBindBuffer(GL31C.GL_COPY_READ_BUFFER, buffer);
			GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, 0, 0, capacity);
			RenderSystem.glDeleteBuffers(buffer);
			buffer = replacement;
			generation++;
			long old = capacity;
			capacity = bigger;
			free(old, bigger - old);
		}

		long freeBytes() {
			long bytes = 0;
			for (long length : free.values()) bytes += length;
			return bytes;
		}

		void upload(long at, ByteBuffer data) {
			GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, buffer);
			GL15C.glBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, at, data);
		}

		void delete() {
			if (buffer != 0) RenderSystem.glDeleteBuffers(buffer);
			buffer = 0;
		}
	}
}
