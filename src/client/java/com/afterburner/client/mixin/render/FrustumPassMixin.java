package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.RegionFrustum;
import com.afterburner.client.render.RegionList;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Mixin(SectionOcclusionGraph.class)
public class FrustumPassMixin {
	@Shadow
	@Final
	private AtomicReference<?> currentGraph;

	@Inject(method = "addSectionsInFrustum", at = @At("HEAD"), cancellable = true)
	private void afterburner$beginPass(Frustum frustum, List<SectionRenderDispatcher.RenderSection> list, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		RegionFrustum.begin(frustum);
		Object state = currentGraph.get();
		if (state == null) return;
		SectionOcclusionGraph.GraphStorage storage = ((GraphStateAccessor) state).afterburner$storage();
		if (RegionFrustum.pass((RegionList) storage, storage.renderSections.size(), frustum, list)) {
			RegionFrustum.end();
			ci.cancel();
		}
	}

	@Inject(method = "addSectionsInFrustum", at = @At("RETURN"))
	private void afterburner$endPass(Frustum frustum, List<SectionRenderDispatcher.RenderSection> list, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		RegionFrustum.end();
	}

	@WrapOperation(method = "addSectionsInFrustum", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/culling/Frustum;isVisible(Lnet/minecraft/world/phys/AABB;)Z"))
	private boolean afterburner$byRegion(Frustum frustum, AABB box, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return original.call(frustum, box);
		int region = RegionFrustum.region(box);
		return region == RegionFrustum.PARTLY ? original.call(frustum, box) : region == RegionFrustum.INSIDE;
	}

	@WrapOperation(method = "runUpdates", at = @At(value = "INVOKE", target = "Ljava/util/LinkedHashSet;add(Ljava/lang/Object;)Z"))
	private boolean afterburner$joined(LinkedHashSet<Object> set, Object node, Operation<Boolean> original,
			@Local(argsOnly = true) SectionOcclusionGraph.GraphStorage storage, @Local SectionRenderDispatcher.RenderSection section) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return original.call(set, node);
		boolean added = original.call(set, node);
		if (added) ((RegionList) storage).afterburner$append(section);
		return added;
	}
}
