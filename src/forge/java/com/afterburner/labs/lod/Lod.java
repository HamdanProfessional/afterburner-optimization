package com.afterburner.labs.lod;

import com.afterburner.labs.LabsFeatures;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.event.level.ChunkEvent;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

public final class Lod {
	public static final String[] PACK_ATTRIBUTES = {"Position", "Color"};
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static @Nullable LodWorker worker;
	private static @Nullable LodWorld world;
	private static @Nullable ClientLevel worldLevel;
	private static volatile @Nullable LodRenderer renderer;
	private static boolean fogHides;
	private static boolean prepared, failed;
	private static boolean throughPack;
	private static boolean waterPending;
	private static boolean unseenLand = LodSettings.unseenLand();

	private Lod() {
	}

	public static void init() {
		if (!LabsFeatures.FAR_TERRAIN) return;
		MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
			if (event.getLevel() instanceof ClientLevel level && event.getChunk() instanceof LevelChunk chunk) chunkUnloaded(level, chunk);
		});
		MinecraftForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> stop());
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
		if (worker == null) {
			LodPacing.detect();
			worker = new LodWorker();
		}
		return worker;
	}

	private static LodWorld world(ClientLevel level) {
		if (level == worldLevel && world != null) return world;
		closeWorld();
		Minecraft mc = Minecraft.getInstance();
		ResourceLocation dimension = level.dimension().location();
		Path folder = mc.gameDirectory.toPath().resolve("afterburner").resolve("lod").resolve(worldName(mc))
				.resolve(clean(dimension.getNamespace() + "_" + dimension.getPath()));
		world = new LodWorld(folder, level.getMinBuildHeight(), level.getHeight(), level.dimensionType().hasSkyLight(),
				level.registryAccess().registryOrThrow(Registries.BIOME));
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
			if (renderer != null && level == worldLevel) renderer.chunkGone(chunk.getPos().x, chunk.getPos().z);
			LodWorker wk = worker();
			if (wk.hasRoom() && lit(level, chunk)) wk.add(new LodSnapshot(world(level), level, chunk));
		} catch (RuntimeException e) {
			fail("copying a chunk", e);
		}
	}

	static boolean lit(ClientLevel level, LevelChunk chunk) {
		return level.getLightEngine().lightOnInSection(SectionPos.of(chunk.getPos(), 0));
	}

	public static void sectionChanged(int chunkX, int chunkZ) {
		LodRenderer r = renderer;
		if (r != null) r.sectionChanged(chunkX, chunkZ);
	}

	public static void leave(ClientLevel level) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (recording() && mc.player != null) {
				LodWorld w = world(level);
				LodWorker wk = worker();
				ChunkPos center = mc.player.chunkPosition();
				int r = mc.options.getEffectiveRenderDistance() + 3;
				for (int z = center.z - r; z <= center.z + r && wk.hasRoom(); z++) {
					for (int x = center.x - r; x <= center.x + r && wk.hasRoom(); x++) {
						LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
						if (chunk != null && lit(level, chunk)) wk.add(new LodSnapshot(w, level, chunk));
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

	public static void prepare(LevelRenderer levelRenderer, Camera camera, Matrix4f modelView, Matrix4f projection) {
		prepared = false;
		waterPending = false;
		if (failed && renderer != null) closeQuietly();
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || !active() || fogHides) return;
		try {
			LodColors.refresh(mc);
			LodWorld w = world(level);
			if (LodSettings.unseenLand() && !unseenLand) w.epoch++;
			unseenLand = LodSettings.unseenLand();
			if (renderer == null) renderer = new LodRenderer(w, worker());
			throughPack = Shaderpacks.active();
			renderer.prepare(mc, levelRenderer, level, camera, modelView, projection, throughPack ? Shaderpacks.farTerrainProjection() : null);
			prepared = true;
		} catch (RuntimeException e) {
			fail("preparing", e);
		}
		if (prepared && throughPack) Shaderpacks.farTerrain();
	}

	public static void draw() {
		if (!prepared || renderer == null || throughPack) return;
		prepared = false;
		try {
			renderer.draw();
		} catch (RuntimeException e) {
			failed = true;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	public static boolean drawsForPack() {
		LodRenderer r = renderer;
		return prepared && throughPack && r != null && r.hasDraws();
	}

	public static boolean hasWaterForPack() {
		LodRenderer r = renderer;
		return drawsForPack() && r.hasWater();
	}

	public static void drawForPack(int program, boolean withoutWater) {
		LodRenderer r = renderer;
		if (!prepared || !throughPack || r == null) return;
		prepared = false;
		waterPending = withoutWater;
		try {
			r.drawWith(program, withoutWater ? LodRenderer.SOLID : LodRenderer.ALL);
		} catch (RuntimeException e) {
			failed = true;
			waterPending = false;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	public static boolean waterPendingForPack() {
		return waterPending && !failed && renderer != null;
	}

	public static int floorProgram() {
		return LodRenderer.floorProgram();
	}

	public static void drawWaterForPack(int program, boolean last) {
		LodRenderer r = renderer;
		if (!waterPendingForPack() || r == null) return;
		if (last) waterPending = false;
		if (program == 0) return;
		try {
			r.drawWith(program, LodRenderer.WATER);
		} catch (RuntimeException e) {
			failed = true;
			waterPending = false;
			LOGGER.error("[Afterburner] Far terrain failed while drawing; it's off until restart", e);
		}
	}

	public static float depthFar(float far) {
		return active() && !fogHides && !Shaderpacks.active() ? Math.max(far, blocks() * 1.5F) : far;
	}

	public static void adjustFog(Camera camera, FogRenderer.FogMode mode, float renderDistance, boolean thickFog) {
		if (mode != FogRenderer.FogMode.FOG_TERRAIN) return;
		fogHides = false;
		if (!active()) return;
		float lod = blocks();
		if (lod <= renderDistance || camera.getFluidInCamera() != FogType.NONE || thickFog || RenderSystem.getShaderFogEnd() < renderDistance) {
			fogHides = true;
			return;
		}
		if (Shaderpacks.active()) return;
		float span = Mth.clamp(lod / 10.0F, 4.0F, 64.0F);
		RenderSystem.setShaderFogStart(lod - span);
		RenderSystem.setShaderFogEnd(lod);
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
