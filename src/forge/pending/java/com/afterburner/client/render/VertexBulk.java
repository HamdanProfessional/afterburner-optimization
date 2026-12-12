package com.afterburner.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.resources.model.geometry.BakedQuad;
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
		if (f.getVertexSize() != 28) return false;
		String[] names = {"Position", "Color", "UV0", "UV2"};
		int[] offsets = {0, 12, 16, 24};
		for (int i = 0; i < names.length; i++) {
			var e = f.getElement(names[i]);
			if (e == null || e.offset() != offsets[i]) return false;
		}
		return DefaultVertexFormat.BLOCK.getElement("Normal") == null && DefaultVertexFormat.BLOCK.getElement("UV1") == null;
	}

	private static int normalByte(float c) {
		return (int) (Mth.clamp(c, -1.0F, 1.0F) * 127.0F) & 0xFF;
	}

	public static boolean putBakedQuad(PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, BulkTarget target) {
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
		int emission = quad.materialInfo().lightEmission();
		int overlay = instance.overlayCoords();
		for (int i = 0; i < 4; i++) {
			Vector3fc position = quad.position(i);
			long uv = Long.rotateLeft(quad.packedUV(i), 32);
			int color = ARGB.toABGR(instance.getColor(i));
			int light = instance.getLightCoordsWithEmission(i, emission);
			matrix.transformPosition(position.x(), position.y(), position.z(), scratch);
			MemoryUtil.memPutLong(ptr, (Float.floatToRawIntBits(scratch.x()) & 0xFFFFFFFFL) | ((long) Float.floatToRawIntBits(scratch.y()) << 32));
			MemoryUtil.memPutInt(ptr + 8L, Float.floatToRawIntBits(scratch.z()));
			MemoryUtil.memPutInt(ptr + 12L, color);
			MemoryUtil.memPutLong(ptr + 16L, uv);
			if (entity) {
				MemoryUtil.memPutLong(ptr + 24L, (overlay & 0xFFFFFFFFL) | ((long) light << 32));
				MemoryUtil.memPutInt(ptr + 32L, nb);
				ptr += 36L;
			} else {
				MemoryUtil.memPutInt(ptr + 24L, light);
				ptr += 28L;
			}
		}
		return true;
	}
}
