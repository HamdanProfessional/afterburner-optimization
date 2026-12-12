package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.ModelCulling;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ModelFeatureRenderer.class)
public class ModelCullSubmitMixin {
	@WrapMethod(method = "prepareModel")
	private <S> void afterburner$mayCull(ModelFeatureRenderer.Submit<S> submit, Operation<Void> original) {
		if (MixinFailures.failed(Features.MODEL_FACE_CULLING) || !ModelCulling.begin(submit.renderType())) {
			original.call(submit);
			return;
		}
		ModelCulling.active = Thread.currentThread();
		try {
			original.call(submit);
		} finally {
			ModelCulling.active = null;
		}
	}
}
