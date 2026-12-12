package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.ChunkBatcher;
import com.afterburner.client.render.RegionMesh;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.UberGpuBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(UberGpuBuffer.class)
public class SliceCacheMixin {
	@Shadow
	@Final
	private Map<Object, ?> allocationMap;

	@WrapOperation(method = "uploadStagedAllocations", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object afterburner$forgetOnUpload(Map<Object, Object> map, Object key, Object value, Operation<Object> original) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return original.call(map, key, value);
		moved(key);
		return original.call(map, key, value);
	}

	@Inject(method = "freeAllocation", at = @At("HEAD"))
	private void afterburner$forgetOnFree(Object key, CallbackInfo ci) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return;
		if (allocationMap.containsKey(key)) moved(key);
	}

	@Unique
	private static void moved(Object key) {
		if (key instanceof RegionMesh mesh) {
			mesh.afterburner$forgetSlices();
			if (mesh.afterburner$owner() != null) mesh.afterburner$owner().afterburner$meshChanged();
			ChunkBatcher.moved(mesh);
		} else {
			ChunkBatcher.changed();
		}
	}
}
