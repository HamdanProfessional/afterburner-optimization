package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.client.render.BulkTarget;
import com.afterburner.client.render.CubeCorners;
import com.afterburner.client.render.ModelCulling;
import com.afterburner.client.render.VertexBulkCheck;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelPart.Cube.class)
public class CubeCullMixin {
	@Shadow
	@Final
	public ModelPart.Polygon[] polygons;

	@Unique
	private static final boolean afterburner$BULK = Features.VERTEX_BULK.enabled();
	@Unique
	private static final boolean afterburner$CORNERS = Features.CUBE_CORNERS.enabled() || afterburner$BULK;
	@Unique
	private CubeCorners afterburner$corners;
	@Unique
	private boolean afterburner$cornersTried;

	@Inject(method = "compile", at = @At("HEAD"), cancellable = true)
	private void afterburner$compileFacing(PoseStack.Pose pose, VertexConsumer builder, int lightCoords, int overlayCoords, int color, CallbackInfo ci) {
		if (VertexBulkCheck.vanilla()) return;
		boolean cull = ModelCulling.active == Thread.currentThread();
		if (afterburner$CORNERS && VertexBulkCheck.passed()) {
			CubeCorners corners = afterburner$corners;
			if (corners == null && !afterburner$cornersTried) {
				corners = CubeCorners.of(polygons);
				afterburner$corners = corners;
				afterburner$cornersTried = true;
			}
			if (corners != null) {
				ci.cancel();
				if (afterburner$BULK && builder instanceof BulkTarget target && corners.compileBulk(polygons, pose, target, lightCoords, overlayCoords, color, cull)) return;
				corners.compile(polygons, pose, builder, lightCoords, overlayCoords, color, cull);
				return;
			}
		}
		if (!cull) return;
		ci.cancel();
		Matrix4f matrix = pose.pose();
		Vector3f scratch = new Vector3f();
		for (ModelPart.Polygon polygon : polygons) {
			ModelPart.Vertex[] corners = polygon.vertices();
			if (corners.length != 4) {
				afterburner$writeAll(pose, builder, lightCoords, overlayCoords, color, polygon, matrix, scratch);
				continue;
			}
			ModelPart.Vertex v0 = corners[0], v1 = corners[1], v2 = corners[2], v3 = corners[3];
			matrix.transformPosition(v0.worldX(), v0.worldY(), v0.worldZ(), scratch);
			float x0 = scratch.x(), y0 = scratch.y(), z0 = scratch.z();
			matrix.transformPosition(v1.worldX(), v1.worldY(), v1.worldZ(), scratch);
			float x1 = scratch.x(), y1 = scratch.y(), z1 = scratch.z();
			matrix.transformPosition(v2.worldX(), v2.worldY(), v2.worldZ(), scratch);
			float x2 = scratch.x(), y2 = scratch.y(), z2 = scratch.z();
			matrix.transformPosition(v3.worldX(), v3.worldY(), v3.worldZ(), scratch);
			float x3 = scratch.x(), y3 = scratch.y(), z3 = scratch.z();
			if (ModelCulling.facesAwayEye(x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3)) continue;
			Vector3f normal = pose.transformNormal(polygon.normal(), scratch);
			float nx = normal.x(), ny = normal.y(), nz = normal.z();
			builder.addVertex(x0, y0, z0, color, v0.u(), v0.v(), overlayCoords, lightCoords, nx, ny, nz);
			builder.addVertex(x1, y1, z1, color, v1.u(), v1.v(), overlayCoords, lightCoords, nx, ny, nz);
			builder.addVertex(x2, y2, z2, color, v2.u(), v2.v(), overlayCoords, lightCoords, nx, ny, nz);
			builder.addVertex(x3, y3, z3, color, v3.u(), v3.v(), overlayCoords, lightCoords, nx, ny, nz);
		}
	}

	@Unique
	private static void afterburner$writeAll(PoseStack.Pose pose, VertexConsumer builder, int lightCoords, int overlayCoords, int color,
			ModelPart.Polygon polygon, Matrix4f matrix, Vector3f scratch) {
		Vector3f normal = pose.transformNormal(polygon.normal(), scratch);
		float nx = normal.x(), ny = normal.y(), nz = normal.z();
		for (ModelPart.Vertex vertex : polygon.vertices()) {
			Vector3f pos = matrix.transformPosition(vertex.worldX(), vertex.worldY(), vertex.worldZ(), scratch);
			builder.addVertex(pos.x(), pos.y(), pos.z(), color, vertex.u(), vertex.v(), overlayCoords, lightCoords, nx, ny, nz);
		}
	}
}
