package com.afterburner.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.lwjgl.system.MemoryUtil;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class CubeCorners {
	private final int[] slot;
	private final float[] cx, cy, cz;
	private final float[] u, v;
	private final long[] uv;
	private final int faces;
	private final int corners;

	private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);

	private static final class Scratch {
		float[] corners = new float[8 * 3];
		final Vector3f vector = new Vector3f();
		boolean busy;

		float[] corners(int n) {
			float[] t = corners;
			if (t.length < n * 3) corners = t = new float[n * 3];
			return t;
		}
	}

	private CubeCorners(int[] slot, float[] cx, float[] cy, float[] cz, float[] u, float[] v, int faces, int corners) {
		this.slot = slot;
		this.cx = cx;
		this.cy = cy;
		this.cz = cz;
		this.u = u;
		this.v = v;
		long[] uv = new long[v.length];
		for (int i = 0; i < uv.length; i++) uv[i] = (Float.floatToRawIntBits(u[i]) & 0xFFFFFFFFL) | ((long) Float.floatToRawIntBits(v[i]) << 32);
		this.uv = uv;
		this.faces = faces;
		this.corners = corners;
	}

	public static CubeCorners of(ModelPart.Polygon[] polygons) {
		int n = polygons.length;
		int[] slot = new int[n * 4];
		float[] u = new float[n * 4], v = new float[n * 4];
		float[] cx = new float[n * 4], cy = new float[n * 4], cz = new float[n * 4];
		int corners = 0;
		for (int p = 0; p < n; p++) {
			ModelPart.Vertex[] vs = polygons[p].vertices();
			if (vs.length != 4) return null;
			for (int i = 0; i < 4; i++) {
				ModelPart.Vertex vertex = vs[i];
				float x = vertex.worldX(), y = vertex.worldY(), z = vertex.worldZ();
				int found = -1;
				int xb = Float.floatToRawIntBits(x), yb = Float.floatToRawIntBits(y), zb = Float.floatToRawIntBits(z);
				for (int c = 0; c < corners; c++) {
					if (Float.floatToRawIntBits(cx[c]) == xb && Float.floatToRawIntBits(cy[c]) == yb && Float.floatToRawIntBits(cz[c]) == zb) {
						found = c;
						break;
					}
				}
				if (found < 0) {
					found = corners++;
					cx[found] = x;
					cy[found] = y;
					cz[found] = z;
				}
				slot[p * 4 + i] = found;
				u[p * 4 + i] = vertex.u();
				v[p * 4 + i] = vertex.v();
			}
		}
		return new CubeCorners(slot, cx, cy, cz, u, v, n, corners);
	}

	public void compile(ModelPart.Polygon[] polygons, PoseStack.Pose pose, VertexConsumer builder, int lightCoords, int overlayCoords, int color, boolean cull) {
		Matrix4f matrix = pose.pose();
		int n = corners;
		Scratch room = SCRATCH.get();
		boolean own = !room.busy;
		Vector3f scratch = own ? room.vector : new Vector3f();
		float[] t = own ? room.corners(n) : new float[n * 3];
		room.busy = true;
		try {
			for (int c = 0; c < n; c++) {
				matrix.transformPosition(cx[c], cy[c], cz[c], scratch);
				t[c * 3] = scratch.x();
				t[c * 3 + 1] = scratch.y();
				t[c * 3 + 2] = scratch.z();
			}
			int[] slot = this.slot;
			for (int p = 0; p < faces; p++) {
				int b = p * 4;
				int s0 = slot[b] * 3, s1 = slot[b + 1] * 3, s2 = slot[b + 2] * 3, s3 = slot[b + 3] * 3;
				if (cull && ModelCulling.facesAwayEye(t[s0], t[s0 + 1], t[s0 + 2], t[s1], t[s1 + 1], t[s1 + 2], t[s2], t[s2 + 1], t[s2 + 2], t[s3], t[s3 + 1], t[s3 + 2])) continue;
				Vector3f normal = pose.transformNormal(polygons[p].normal(), scratch);
				float nx = normal.x(), ny = normal.y(), nz = normal.z();
				builder.addVertex(t[s0], t[s0 + 1], t[s0 + 2], color, u[b], v[b], overlayCoords, lightCoords, nx, ny, nz);
				builder.addVertex(t[s1], t[s1 + 1], t[s1 + 2], color, u[b + 1], v[b + 1], overlayCoords, lightCoords, nx, ny, nz);
				builder.addVertex(t[s2], t[s2 + 1], t[s2 + 2], color, u[b + 2], v[b + 2], overlayCoords, lightCoords, nx, ny, nz);
				builder.addVertex(t[s3], t[s3 + 1], t[s3 + 2], color, u[b + 3], v[b + 3], overlayCoords, lightCoords, nx, ny, nz);
			}
		} finally {
			if (own) room.busy = false;
		}
	}
	public static final boolean ENTITY_LAYOUT = checkLayout();

	private static boolean checkLayout() {
		if (java.nio.ByteOrder.nativeOrder() != java.nio.ByteOrder.LITTLE_ENDIAN) return false;
		String arch = System.getProperty("os.arch", "");
		if (!arch.equals("amd64") && !arch.equals("x86_64") && !arch.equals("aarch64")) return false;
		var f = DefaultVertexFormat.ENTITY;
		if (f.getVertexSize() != 36) return false;
		String[] names = {"Position", "Color", "UV0", "UV1", "UV2", "Normal"};
		int[] offsets = {0, 12, 16, 24, 28, 32};
		for (int i = 0; i < names.length; i++) {
			var e = f.getElement(names[i]);
			if (e == null || e.offset() != offsets[i]) return false;
		}
		return true;
	}

	private static byte normalByte(float c) {
		return (byte) ((int) (Mth.clamp(c, -1.0F, 1.0F) * 127.0F) & 0xFF);
	}

	public boolean compileBulk(ModelPart.Polygon[] polygons, PoseStack.Pose pose, BulkTarget target, int lightCoords, int overlayCoords, int color, boolean cull) {
		int n = corners, nf = faces;
		if (!ENTITY_LAYOUT || n > 8 || nf > 32) return false;
		Matrix4f matrix = pose.pose();
		Scratch room = SCRATCH.get();
		boolean own = !room.busy;
		Vector3f scratch = own ? room.vector : new Vector3f();
		float[] t = own ? room.corners : new float[n * 3];
		for (int c = 0; c < n; c++) {
			matrix.transformPosition(cx[c], cy[c], cz[c], scratch);
			t[c * 3] = scratch.x();
			t[c * 3 + 1] = scratch.y();
			t[c * 3 + 2] = scratch.z();
		}
		int[] slot = this.slot;
		int mask = 0, count = 0;
		for (int p = 0; p < nf; p++) {
			if (cull) {
				int b = p * 4;
				int s0 = slot[b] * 3, s1 = slot[b + 1] * 3, s2 = slot[b + 2] * 3, s3 = slot[b + 3] * 3;
				if (ModelCulling.facesAwayEye(t[s0], t[s0 + 1], t[s0 + 2], t[s1], t[s1 + 1], t[s1 + 2], t[s2], t[s2 + 1], t[s2 + 2], t[s3], t[s3 + 1], t[s3 + 2])) continue;
			}
			mask |= 1 << p;
			count++;
		}
		if (count == 0) return true;
		long ptr = target.afterburner$reserveBulk(count * 4);
		if (ptr == 0L) return false;
		int abgr = ARGB.toABGR(color);
		long overlayLight = (overlayCoords & 0xFFFFFFFFL) | ((long) lightCoords << 32);
		long[] uv = this.uv;
		for (int p = 0; p < nf; p++) {
			if ((mask & (1 << p)) == 0) continue;
			Vector3f normal = pose.transformNormal(polygons[p].normal(), scratch);
			int nb = (normalByte(normal.x()) & 0xFF) | (normalByte(normal.y()) & 0xFF) << 8 | (normalByte(normal.z()) & 0xFF) << 16;
			int b = p * 4;
			for (int i = 0; i < 4; i++) {
				int s = slot[b + i] * 3;
				MemoryUtil.memPutLong(ptr, (Float.floatToRawIntBits(t[s]) & 0xFFFFFFFFL) | ((long) Float.floatToRawIntBits(t[s + 1]) << 32));
				MemoryUtil.memPutInt(ptr + 8L, Float.floatToRawIntBits(t[s + 2]));
				MemoryUtil.memPutInt(ptr + 12L, abgr);
				MemoryUtil.memPutLong(ptr + 16L, uv[b + i]);
				MemoryUtil.memPutLong(ptr + 24L, overlayLight);
				MemoryUtil.memPutInt(ptr + 32L, nb);
				ptr += 36L;
			}
		}
		return true;
	}
}
