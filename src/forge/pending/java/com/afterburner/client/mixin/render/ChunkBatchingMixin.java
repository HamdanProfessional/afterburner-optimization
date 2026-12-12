package com.afterburner.client.mixin.render;

import com.afterburner.client.render.ChunkBatcher;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class ChunkBatchingMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	private @Nullable SectionRenderDispatcher sectionRenderDispatcher;
	@Shadow
	@Final
	private SectionOcclusionGraph sectionOcclusionGraph;

	@Inject(method = "renderSectionLayer", cancellable = true, at = @At(value = "INVOKE_STRING",
			target = "Lnet/minecraft/util/profiling/ProfilerFiller;push(Ljava/lang/String;)V", args = "ldc=filterempty"))
	private void afterburner$drawBatched(RenderType renderType, double x, double y, double z, Matrix4f modelView, Matrix4f projection,
			CallbackInfo ci) {
		ProfilerFiller profiler = minecraft.getProfiler();
		profiler.push("afterburner_batched");
		ChunkBatcher.world(sectionRenderDispatcher);
		ChunkBatcher.occlusionGraph(sectionOcclusionGraph);
		ChunkBatcher.draw(renderType, visibleSections, x, y, z, modelView, projection);
		profiler.pop();
		renderType.clearRenderState();
		ci.cancel();
	}

	@Inject(method = "allChanged", at = @At("HEAD"))
	private void afterburner$allChanged(CallbackInfo ci) {
		ChunkBatcher.worldChanged();
	}

	@Inject(method = "prepareCullFrustum", at = @At("HEAD"))
	private void afterburner$cullFrustum(Vec3 pos, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
		ChunkBatcher.cullFrustum(pos.x(), pos.y(), pos.z(), view, projection);
	}

	@Inject(method = "setupRender", at = @At("HEAD"))
	private void afterburner$frustumCaptured(Camera camera, Frustum frustum, boolean captured, boolean spectator, CallbackInfo ci) {
		ChunkBatcher.frustumCaptured(captured);
	}

	@WrapOperation(method = "setupRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;consumeFrustumUpdate()Z"))
	private boolean afterburner$wideGraphChanged(SectionOcclusionGraph graph, Operation<Boolean> original) {
		boolean changed = original.call(graph);
		if (changed) ChunkBatcher.wideGraphChanged();
		return changed;
	}
}
