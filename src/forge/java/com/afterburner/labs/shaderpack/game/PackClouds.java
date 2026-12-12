package com.afterburner.labs.shaderpack.game;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PackClouds {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	static final boolean ENABLED = !"false".equalsIgnoreCase(System.getProperty("afterburner.labs.packClouds"));
	private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/environment/clouds.png");
	private static final Identifier SHADER = Identifier.withDefaultNamespace("core/position_tex_color");

	private static @Nullable RenderPipeline fancy, flat;

	private static @Nullable GpuBuffer vertices;
	private static int quads;
	private static @Nullable CloudMesh mesh;
	private static long @Nullable [] builtCells;
	private static @Nullable Object builtFor;
	private static boolean builtFancy;
	private static CloudMesh.@Nullable Level builtLevel;
	private static int builtCellX = Integer.MIN_VALUE, builtCellZ = Integer.MIN_VALUE, builtRadius = -1, builtColor;
	private static int textureWidth, textureHeight;
	private static boolean ready, readyFancy;
	private static float offsetX, offsetY, offsetZ;
	private static boolean failed;

	private PackClouds() {
	}

	private static RenderPipeline pipeline(boolean fancyStyle) {
		RenderPipeline p = fancyStyle ? fancy : flat;
		if (p == null) {
			p = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withLocation(Identifier.fromNamespaceAndPath("afterburner", fancyStyle ? "pipeline/pack_clouds" : "pipeline/pack_flat_clouds"))
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withBindGroupLayout(BindGroupLayouts.FOG)
				.withBindGroupLayout(BindGroupLayouts.SAMPLER0)
				.withVertexShader(SHADER)
				.withFragmentShader(SHADER)
				.withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL)
				.withPrimitiveTopology(PrimitiveTopology.QUADS)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withDepthStencilState(DepthStencilState.DEFAULT)
				.withCull(fancyStyle)
				.build();
			if (fancyStyle) fancy = p;
			else flat = p;
		}
		return p;
	}

	public static boolean prepare(long[] cells, int width, int height, int color, CloudStatus status, float bottomY, int range, Vec3 camera, long gameTime,
			float partialTicks) {
		ready = false;
		if (!ENABLED || failed) return false;
		PackRenderer r = Shaderpacks.packRenderer();
		if (r == null || !r.frameStarted()) return false;
		PackToggles.Values toggles = PackToggles.of(r.pack);
		if (toggles.clouds() == PackToggles.Clouds.OFF) return true;
		if (r.pack.get("gbuffers_clouds") == null) return false;
		try {
			boolean fancyStyle = switch (toggles.clouds()) {
				case FAST -> false;
				case FANCY -> true;
				default -> status == CloudStatus.FANCY;
			};
			int radius = Mth.ceil(range * 16 / 12.0F);
			float relativeBottom = (float) (bottomY - camera.y);
			float relativeTop = relativeBottom + CloudMesh.CELL_Y;
			CloudMesh.Level level = relativeTop < 0.0F ? CloudMesh.Level.ABOVE_CLOUDS
				: relativeBottom > 0.0F ? CloudMesh.Level.BELOW_CLOUDS : CloudMesh.Level.INSIDE_CLOUDS;
			float cloudOffset = (float) (gameTime % (width * 400L)) + partialTicks;
			double cloudX = camera.x + cloudOffset * 0.030000001F;
			double cloudZ = camera.z + 3.96F;
			double textureBlocksX = width * 12.0, textureBlocksZ = height * 12.0;
			cloudX -= Mth.floor(cloudX / textureBlocksX) * textureBlocksX;
			cloudZ -= Mth.floor(cloudZ / textureBlocksZ) * textureBlocksZ;
			int cellX = Mth.floor(cloudX / 12.0);
			int cellZ = Mth.floor(cloudZ / 12.0);
			offsetX = (float) (cloudX - cellX * 12.0F) * -1.0F;
			offsetY = relativeBottom;
			offsetZ = (float) (cloudZ - cellZ * 12.0F) * -1.0F;

			boolean rebuild = mesh == null || builtCells != cells || builtFor != r.pack || builtFancy != fancyStyle || builtRadius != radius
				|| cellX != builtCellX || cellZ != builtCellZ || (fancyStyle && level != builtLevel);
			boolean recolor = !rebuild && colorMoved(color, builtColor);
			if (rebuild) {
				mesh = CloudMesh.build(cells, width, height, level, cellX, cellZ, fancyStyle, radius);
				builtCells = cells;
				builtFor = r.pack;
				builtFancy = fancyStyle;
				builtLevel = level;
				builtCellX = cellX;
				builtCellZ = cellZ;
				builtRadius = radius;
				textureWidth = width;
				textureHeight = height;
			}
			if (rebuild || recolor) {
				upload(mesh, color);
				builtColor = color;
			}
			ready = quads > 0 && vertices != null;
			readyFancy = fancyStyle;
			if (ready) RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).requestIndexCount(6 * quads);
			return true;
		} catch (RuntimeException e) {
			failed = true;
			LOGGER.error("[Afterburner] Shader pack clouds failed, the game's are left as they were", e);
			release();
			return false;
		}
	}

	private static boolean colorMoved(int a, int b) {
		for (int shift = 0; shift <= 24; shift += 8) {
			if (Math.abs((a >>> shift & 255) - (b >>> shift & 255)) >= 2) return true;
		}
		return false;
	}

	private static void upload(CloudMesh m, int color) {
		GpuBuffer old = vertices;
		quads = m.faces();
		if (quads == 0) {
			vertices = null;
		} else {
			ByteBuffer data = MemoryUtil.memAlloc(m.bytes()).order(ByteOrder.nativeOrder());
			try {
				m.write(data, color, textureWidth, textureHeight);
				data.flip();
				vertices = RenderSystem.getDevice().createBuffer(() -> "Afterburner pack clouds", GpuBuffer.USAGE_VERTEX, data);
			} finally {
				MemoryUtil.memFree(data);
			}
		}
		if (old != null) old.close();
	}

	public static boolean render(RenderPass pass) {
		PackRenderer r = Shaderpacks.packRenderer();
		if (!ENABLED || failed || r == null || !(pass instanceof PackPass packPass)) return false;
		PackPass.Kind kind = packPass.afterburner$packKind();
		if (kind == null) return false;
		if (!ready) return PackToggles.of(r.pack).clouds() == PackToggles.Clouds.OFF || r.pack.get("gbuffers_clouds") != null;
		ready = false;
		try {
			RenderPipeline source = pipeline(readyFancy);
			CompiledRenderPipeline compiled = r.pipelines.world(source, kind);
			if (compiled == null) return true;
			GpuTextureView texture = Minecraft.getInstance().getTextureManager().getTexture(TEXTURE).getTextureView();
			Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrixCopy());
			modelView.translate(offsetX, offsetY, offsetZ);
			GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView);
			RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
			GpuBuffer vertexBuffer = vertices;
			if (vertexBuffer == null) return true;
			pass.pushDebugGroup(() -> "Afterburner pack clouds");
			try {
				RenderSystem.bindDefaultUniforms(pass);
				pass.setPipeline(compiled);
				r.bindStage(pass, source, kind, Shaderpacks.SkyStage.NONE);
				pass.setUniform("DynamicTransforms", transforms);
				pass.setUniform("Sampler0", texture, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
				pass.setIndexBuffer(indices.getBuffer(), indices.type());
				pass.setVertexBuffer(0, vertexBuffer.slice());
				pass.drawIndexed(6 * quads, 1, 0, 0, 0);
			} finally {
				pass.popDebugGroup();
			}
			return true;
		} catch (RuntimeException e) {
			failed = true;
			LOGGER.error("[Afterburner] Shader pack clouds failed, the game's are left as they were", e);
			release();
			return false;
		}
	}

	static void reset() {
		release();
		failed = false;
	}

	private static void release() {
		if (vertices != null) vertices.close();
		vertices = null;
		quads = 0;
		mesh = null;
		builtCells = null;
		builtFor = null;
		ready = false;
	}
}
