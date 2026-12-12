package com.afterburner.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.EnumSet;

public final class VertexBulkCheck {
	private static final Logger LOGGER = LoggerFactory.getLogger("afterburner");
	private static final ThreadLocal<Boolean> VANILLA = new ThreadLocal<>();
	private static int state;

	private VertexBulkCheck() {
	}

	public static boolean vanilla() {
		return VANILLA.get() != null;
	}

	public static synchronized boolean passed() {
		if (state == 0) {
			state = 2;
			boolean ok = false;
			try {
				ok = run();
			} catch (Throwable e) {
				LOGGER.warn("[Afterburner] bulk vertex check could not run, the game's own vertex code is used", e);
			}
			state = ok ? 1 : 2;
			if (ok) LOGGER.info("[Afterburner] bulk vertex check passed: the fast writes store the same bytes as the game's");
		}
		return state == 1;
	}

	private static boolean run() {
		if (!CubeCorners.ENTITY_LAYOUT || !VertexBulk.LAYOUT) {
			LOGGER.warn("[Afterburner] the vertex formats are not the ones the bulk writes expect, the game's own vertex code is used");
			return false;
		}
		PoseStack stack = new PoseStack();
		stack.translate(0.37F, -1.25F, 2.5F);
		stack.mulPose(Axis.YP.rotationDegrees(33.0F));
		stack.mulPose(Axis.XP.rotationDegrees(-17.0F));
		stack.scale(1.0F, 0.9F, 1.1F);
		PoseStack.Pose pose = stack.last();
		int light = 0x00F000A0, overlay = 0x000A0003, color = 0xFF80C0E0;
		EnumSet<Direction> all = EnumSet.allOf(Direction.class);
		ModelPart.Cube[] cubes = {
				new ModelPart.Cube(0, 0, -2.0F, -3.0F, -4.0F, 4.0F, 6.0F, 8.0F, 0.0F, 0.0F, 0.0F, false, 64.0F, 32.0F, all),
				new ModelPart.Cube(16, 8, -1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F, 0.25F, 0.5F, 0.25F, true, 64.0F, 64.0F, all),
				new ModelPart.Cube(0, 0, 0.0F, 0.0F, 0.0F, 3.0F, 0.0F, 5.0F, 0.0F, 0.0F, 0.0F, false, 32.0F, 32.0F, EnumSet.of(Direction.UP, Direction.DOWN)),
		};
		for (ModelPart.Cube cube : cubes) {
			byte[] game = box(cube, pose, light, overlay, color, 0);
			if (!same(game, box(cube, pose, light, overlay, color, 1), "corner boxes") || !same(game, box(cube, pose, light, overlay, color, 2), "bulk boxes")) return false;
		}
		BakedQuad quad = new BakedQuad(new Vector3f(0.0F, 0.0F, 0.0F), new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(1.0F, 1.0F, 0.5F), new Vector3f(1.0F, 0.0F, 0.5F),
				UVPair.pack(0.125F, 0.25F), UVPair.pack(0.125F, 0.5F), UVPair.pack(0.375F, 0.5F), UVPair.pack(0.375F, 0.25F), -1, Direction.SOUTH, null, true, 5);
		float[] brightness = {1.0F, 0.8F, 0.6F, 0.9F};
		int[] lights = {0x00F000F0, 0x00A00010, 0x00300070, 0x00000000};
		for (int format = 0; format < 2; format++) {
			byte[] game = quadBytes(format == 0 ? DefaultVertexFormat.NEW_ENTITY : DefaultVertexFormat.BLOCK, pose, quad, brightness, lights, overlay, false);
			byte[] bulk = quadBytes(format == 0 ? DefaultVertexFormat.NEW_ENTITY : DefaultVertexFormat.BLOCK, pose, quad, brightness, lights, overlay, true);
			if (!same(game, bulk, format == 0 ? "bulk quads (entity format)" : "bulk quads (block format)")) return false;
		}
		return true;
	}

	private static byte[] box(ModelPart.Cube cube, PoseStack.Pose pose, int light, int overlay, int color, int mode) {
		try (ByteBufferBuilder memory = new ByteBufferBuilder(4096)) {
			BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
			if (mode == 0) {
				VANILLA.set(Boolean.TRUE);
				try {
					cube.compile(pose, builder, light, overlay, color);
				} finally {
					VANILLA.remove();
				}
			} else {
				CubeCorners corners = CubeCorners.of(cube.polygons);
				if (corners == null) return new byte[0];
				if (mode == 1) {
					corners.compile(cube.polygons, pose, builder, light, overlay, color, false);
				} else if (!corners.compileBulk(cube.polygons, pose, (BulkTarget) builder, light, overlay, color, false)) {
					return new byte[0];
				}
			}
			return bytes(builder);
		}
	}

	private static byte[] quadBytes(VertexFormat format, PoseStack.Pose pose, BakedQuad quad, float[] brightness, int[] lights, int overlay, boolean bulk) {
		try (ByteBufferBuilder memory = new ByteBufferBuilder(1024)) {
			BufferBuilder builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, format);
			if (bulk) {
				if (!VertexBulk.putBakedQuad(pose, quad, brightness, 0.9F, 0.8F, 0.7F, 0.95F, lights, overlay, (BulkTarget) builder)) return new byte[0];
			} else {
				VANILLA.set(Boolean.TRUE);
				try {
					builder.putBulkData(pose, quad, brightness, 0.9F, 0.8F, 0.7F, 0.95F, lights, overlay);
				} finally {
					VANILLA.remove();
				}
			}
			return bytes(builder);
		}
	}

	private static byte[] bytes(BufferBuilder builder) {
		try (MeshData mesh = builder.buildOrThrow()) {
			ByteBuffer data = mesh.vertexBuffer();
			int size = mesh.drawState().format().getVertexSize();
			int count = mesh.drawState().vertexCount();
			byte[] out = new byte[4 + count * size];
			out[0] = (byte) count;
			out[1] = (byte) (count >> 8);
			for (int i = 0; i < count * size; i++) {
				byte b = data.get(data.position() + i);
				out[4 + i] = i % size == size - 1 ? 0 : b;
			}
			return out;
		}
	}

	private static boolean same(byte[] game, byte[] fast, String what) {
		if (game.length == 0 || java.util.Arrays.equals(game, fast)) {
			if (game.length == 0) LOGGER.warn("[Afterburner] bulk vertex check: nothing was written for {}", what);
			return game.length != 0;
		}
		int at = 0;
		while (at < game.length && at < fast.length && game[at] == fast[at]) at++;
		LOGGER.warn("[Afterburner] bulk vertex check: {} differ from the game's at byte {} ({} against {} bytes), the game's own vertex code is used", what, at, fast.length, game.length);
		return false;
	}
}
