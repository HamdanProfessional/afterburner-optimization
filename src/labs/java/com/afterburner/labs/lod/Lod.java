package com.afterburner.labs.lod;

import com.afterburner.labs.LabsFeatures;
import com.afterburner.labs.mixin.lod.BiomeSeedAccessor;
import com.afterburner.labs.mixin.lod.ChunkSectionsAccessor;
import com.afterburner.labs.shaderpack.PackPrograms;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.storage.LevelResource;
import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class Lod {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static @Nullable LodWorker worker;
	private static @Nullable LodWorld world;
	private static @Nullable ClientLevel worldLevel;
	private static volatile @Nullable LodRenderer renderer;
	private static boolean fogHides;
	private static boolean prepared, failed;
	private static boolean shadowFailed;
	private static boolean throughPack;
	private static @Nullable GpuBufferSlice terrainUniform;
	private static boolean waterPending;
	private static boolean unseenLand = LodSettings.unseenLand();

	private Lod() {
	}

	public static void init() {
		if (!LabsFeatures.FAR_TERRAIN) return;
		ClientChunkEvents.CHUNK_UNLOAD.register(Lod::chunkUnloaded);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> stop());
	}

	private static boolean recording() {
		return LabsFeatures.FAR_TERRAIN && !failed && LodSettings.distance() > 0;
	}

	public static boolean forPacks() {
		return recording();
	}

	public static boolean available() {
		return recording() && (!Shaderpacks.active() || Shaderpacks.drawsFarTerrain());
	}

	public static float packDistance() {
		return Shaderpacks.active() && active() && !fogHides ? blocks() : 0.0F;
	}

	public static boolean active() {
		return available() && LodSettings.drawn() > 0 && Minecraft.getInstance().level != null;
	}

	private static float blocks() {
		return LodSettings.drawn() * 16.0F;
	}

	private static LodWorker worker() {
		if (worker == null) worker = new LodWorker();
		return worker;
	}

	private static LodWorld world(ClientLevel level) {
		if (level == worldLevel && world != null) return world;
		closeWorld();
		Minecraft mc = Minecraft.getInstance();
		Identifier dimension = level.dimension().identifier();
		Path folder = mc.gameDirectory.toPath().resolve("afterburner").resolve("lod").resolve(worldName(mc))
				.resolve(clean(dimension.getNamespace() + "_" + dimension.getPath()));
		long identity = ((BiomeSeedAccessor) level.getBiomeManager()).afterburner$biomeZoomSeed();
		boolean sky = level.dimensionType().hasSkyLight();
		world = worker().reopen(folder, identity, level.getMinY(), level.getHeight(), sky);
		if (world == null) {
			world = new LodWorld(folder, identity, level.getMinY(), level.getHeight(), sky,
					level.registryAccess().lookupOrThrow(Registries.BIOME));
		}
		world.generator = LodGenerator.create(worker(), world, level);
		worldLevel = level;
		return world;
	}

	private static String worldName(Minecraft mc) {
		IntegratedServer server = mc.getSingleplayerServer();
		if (server != null) {
			Path root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			Path name = root.getFileName();
			return "sp-" + clean(name != null ? name.toString() : "world");
		}
		ServerData data = mc.getCurrentServer();
		if (data != null) return "mp-" + clean(data.ip);
		return "unknown";
	}

	private static String clean(String name) {
		StringBuilder out = new StringBuilder(name.length());
		for (int i = 0; i < name.length() && out.length() < 80; i++) {
			char c = name.charAt(i);
			out.append(c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == '-' || c == '.' ? c : '_');
		}
		return out.isEmpty() ? "_" : out.toString();
	}

	private static void closeWorld() {
		if (renderer != null) renderer.close();
		renderer = null;
		LodGenerator generator = world != null ? world.generator : null;
		if (generator != null) generator.stop();
		if (world != null && worker != null) worker.close(world);
		world = null;
		worldLevel = null;
	}

	private static void chunkUnloaded(ClientLevel level, LevelChunk chunk) {
		if (!recording()) return;
		try {
			if (renderer != null && level == worldLevel) renderer.chunkGone(chunk.getPos().x(), chunk.getPos().z());
			LodWorker wk = worker();
			if (wk.hasRoom() && lit(level, chunk)) wk.add(new LodSnapshot(world(level), level, chunk));
		} catch (RuntimeException e) {
			fail("copying a chunk", e);
		}
	}

	static boolean lit(ClientLevel level, LevelChunk chunk) {
		return level.getLightEngine().lightOnInColumn(SectionPos.getZeroNode(chunk.getPos().x(), chunk.getPos().z()));
	}

	public static void sectionChanged(long sectionNode) {
		LodRenderer r = renderer;
		if (r != null) r.sectionChanged(SectionPos.x(sectionNode), SectionPos.z(sectionNode));
	}

	public static void leave(ClientLevel level) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (recording() && mc.player != null) {
				LodWorld w = world(level);
				LodWorker wk = worker();
				ChunkPos center = mc.player.chunkPosition();
				int r = mc.options.getEffectiveRenderDistance() + 3;
				for (int d = 0; d <= r && wk.hasRoom(); d++) {
					for (int dz = -d; dz <= d && wk.hasRoom(); dz++) {
						int step = Math.abs(dz) == d ? 1 : Math.max(1, 2 * d);
						for (int dx = -d; dx <= d && wk.hasRoom(); dx += step) {
							LevelChunk chunk = level.getChunkSource().getChunk(center.x() + dx, center.z() + dz, ChunkStatus.FULL, false);
							if (chunk != null && lit(level, chunk)) wk.add(new LodSnapshot(w, level, chunk));
						}
					}
				}
			}
		} catch (RuntimeException e) {
			fail("keeping the loaded chunks", e);
		}
		closeWorld();
	}

	private static void stop() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) leave(mc.level);
		closeWorld();
		if (worker != null) worker.stop(5000);
	}

	public static void prepare(LevelRenderer levelRenderer, CameraRenderState camera, ChunkSectionsToRender sections) {
		prepared = false;
		waterPending = false;
		terrainUniform = null;
		if (failed && renderer != null) closeQuietly();
		if (!failed && world != null && !recording()) closeWorld();
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || !active() || fogHides) return;
		try {
			boolean reloaded = LodColors.refresh(mc);
			LodWorld w = world(level);
			if (reloaded) w.epoch++;
			if (LodSettings.unseenLand() && !unseenLand) w.epoch++;
			unseenLand = LodSettings.unseenLand();
			if (renderer == null) renderer = new LodRenderer(w, worker());
			throughPack = Shaderpacks.active();
			terrainUniform = ((ChunkSectionsAccessor) sections).afterburner$terrainTransformUBO();
			renderer.prepare(mc, levelRenderer, level, camera, throughPack ? Shaderpacks.farTerrainProjection() : null);
			prepared = true;
		} catch (RuntimeException e) {
			fail("preparing", e);
		}
	}

	public static void draw(RenderPass pass, ChunkSectionsToRender sections) {
		if (!prepared || renderer == null || throughPack) return;
		prepared = false;
		try {
			renderer.draw(pass, ((ChunkSectionsAccessor) sections).afterburner$terrainTransformUBO());
		} catch (RuntimeException e) {
			failed = true;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	public static RenderPipeline packPipeline() {
		return LodRenderer.pipeline();
	}

	public static RenderPipeline packWaterPipeline() {
		return LodRenderer.waterPipeline();
	}

	public static RenderPipeline packFloorPipeline() {
		return LodRenderer.floorPipeline();
	}

	public static boolean drawsForPack() {
		LodRenderer r = renderer;
		return prepared && throughPack && r != null && terrainUniform != null && r.hasDraws();
	}

	public static boolean hasWaterForPack() {
		LodRenderer r = renderer;
		return drawsForPack() && r.hasWater();
	}

	public static void drawForPack(RenderPass pass, CompiledRenderPipeline pipeline, boolean withoutWater) {
		LodRenderer r = renderer;
		GpuBufferSlice terrain = terrainUniform;
		if (!prepared || !throughPack || r == null || terrain == null) return;
		prepared = false;
		waterPending = withoutWater;
		try {
			r.drawWith(pass, pipeline, terrain, withoutWater ? LodRenderer.SOLID : LodRenderer.ALL);
		} catch (RuntimeException e) {
			failed = true;
			waterPending = false;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	public static boolean waterPendingForPack() {
		return waterPending && !failed && renderer != null && terrainUniform != null;
	}

	public static void drawWaterForPack(RenderPass pass, CompiledRenderPipeline pipeline, boolean last) {
		LodRenderer r = renderer;
		GpuBufferSlice terrain = terrainUniform;
		if (!waterPendingForPack() || r == null || terrain == null) return;
		if (last) waterPending = false;
		try {
			r.drawWith(pass, pipeline, terrain, LodRenderer.WATER);
		} catch (RuntimeException e) {
			failed = true;
			waterPending = false;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	private static boolean shadowReady() {
		return PackPrograms.DH_SHADOW && !shadowFailed && !failed && renderer != null && Shaderpacks.active() && active() && !fogHides;
	}

	public static boolean pickShadowForPack(double camX, double camY, double camZ, Matrix4fc view, Matrix4fc projection) {
		LodRenderer r = renderer;
		if (!shadowReady() || r == null) return false;
		try {
			return r.pickShadow(camX, camY, camZ, view, projection);
		} catch (RuntimeException e) {
			shadowFailed = true;
			LOGGER.error("[Afterburner] The far terrain's shadow failed while picking; it's off until restart", e);
			return false;
		}
	}

	public static long shadowSignature() {
		LodRenderer r = renderer;
		return r != null ? r.shadowSignature() : 0L;
	}

	public static boolean hasShadowWater() {
		LodRenderer r = renderer;
		return r != null && r.hasShadowWater();
	}

	public static void drawShadowForPack(RenderPass pass, CompiledRenderPipeline pipeline, GpuBufferSlice terrain, boolean water) {
		LodRenderer r = renderer;
		if (!shadowReady() || r == null) return;
		try {
			r.drawShadow(pass, pipeline, terrain, water ? LodRenderer.WATER : LodRenderer.SOLID);
		} catch (RuntimeException e) {
			shadowFailed = true;
			LOGGER.error("[Afterburner] The far terrain's shadow failed while drawing; it's off until restart", e);
		}
	}

	public static float depthFar(float far) {
		return active() && !fogHides && !Shaderpacks.active() ? Math.max(far, blocks() * 1.5F) : far;
	}

	public static void adjustFog(FogData fog, Camera camera, int renderDistanceChunks) {
		fogHides = false;
		if (!active()) return;
		float lod = blocks(), vanilla = renderDistanceChunks * 16.0F;
		if (lod <= vanilla || camera.getFluidInCamera() != FogType.NONE || fog.environmentalEnd <= vanilla) {
			fogHides = true;
			return;
		}
		if (Shaderpacks.active()) return;
		float span = Mth.clamp(lod / 10.0F, 4.0F, 64.0F);
		fog.renderDistanceStart = lod - span;
		fog.renderDistanceEnd = lod;
		if (fog.environmentalEnd >= 256.0F && lod > 1024.0F) {
			float scale = lod / 1024.0F;
			fog.environmentalStart *= scale;
			fog.environmentalEnd *= scale;
		}
	}

	private static void fail(String what, RuntimeException e) {
		if (failed) return;
		failed = true;
		LOGGER.error("[Afterburner] Far terrain failed while {}; it's off until restart", what, e);
		closeQuietly();
	}

	private static void closeQuietly() {
		try {
			closeWorld();
		} catch (RuntimeException ignored) {
		}
	}
}
