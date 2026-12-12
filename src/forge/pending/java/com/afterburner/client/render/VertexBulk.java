package com.afterburner.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.lwjgl.system.MemoryUtil;

public final class VertexBulk {
	private VertexBulk() {
	}

	public static final boolean LAYOUT = checkLayout();

	private static boolean checkLayout() {
		if (!CubeCorners.ENTITY_LAYOUT) return false;
		var f = DefaultVertexFormat.BLOCK;
		return f.getVertexSize() == 32 && f.getOffset(VertexFormatElement.POSITION) == 0 && f.getOffset(VertexFormatElement.COLOR) == 12
				&& f.getOffset(VertexFormatElement.UV0) == 16 && f.getOffset(VertexFormatElement.UV2) == 24 && f.getOffset(VertexFormatElement.NORMAL) == 28
				&& !f.contains(VertexFormatElement.UV1);
	}

	private static int normalByte(float c) {
		return (int) (Mth.clamp(c, -1.0F, 1.0F) * 127.0F) & 0xFF;
	}

	public static boolean putBakedQuad(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, float alpha, int[] lights, int overlay,
			BulkTarget target) {
		if (!LAYOUT) return false;
		Vector3f scratch = new Vector3f();
		Vector3fc dir = quad.direction().getUnitVec3f();
		Matrix4f matrix = pose.pose();
		long ptr = target.afterburner$reserveBulk(4);
		boolean entity = ptr != 0L;
		if (!entity) {
			ptr = target.afterburner$reserveBulkBlock(4);
			if (ptr == 0L) return false;
		}
		pose.transformNormal(dir, scratch);
		int nb = normalByte(scratch.x()) | normalByte(scratch.y()) << 8 | normalByte(scratch.z()) << 16;
		int emission = quad.lightEmission();
		for (int i = 0; i < 4; i++) {
			Vector3fc position = quad.position(i);
			long uv = quad.packedUV(i);
			float b = brightness[i];
			int color = ARGB.toABGR(ARGB.colorFromFloat(alpha, b * red, b * green, b * blue));
			int light = LightTexture.lightCoordsWithEmission(lights[i], emission);
			matrix.transformPosition(position.x(), position.y(), position.z(), scratch);
			MemoryUtil.memPutLong(ptr, (Float.floatToRawIntBits(scratch.x()) & 0xFFFFFFFFL) | ((long) Float.floatToRawIntBits(scratch.y()) << 32));
			MemoryUtil.memPutInt(ptr + 8L, Float.floatToRawIntBits(scratch.z()));
			MemoryUtil.memPutInt(ptr + 12L, color);
			MemoryUtil.memPutInt(ptr + 16L, Float.floatToRawIntBits(UVPair.unpackU(uv)));
			MemoryUtil.memPutInt(ptr + 20L, Float.floatToRawIntBits(UVPair.unpackV(uv)));
			if (entity) {
				MemoryUtil.memPutLong(ptr + 24L, (overlay & 0xFFFFFFFFL) | ((long) light << 32));
				MemoryUtil.memPutInt(ptr + 32L, nb);
				ptr += 36L;
			} else {
				MemoryUtil.memPutInt(ptr + 24L, light);
				MemoryUtil.memPutInt(ptr + 28L, nb);
				ptr += 32L;
			}
		}
		return true;
	}
}
