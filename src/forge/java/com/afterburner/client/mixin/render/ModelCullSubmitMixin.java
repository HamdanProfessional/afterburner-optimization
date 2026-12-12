package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.ModelCulling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelFeatureRenderer.class)
public class ModelCullSubmitMixin {
	@WrapOperation(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/Model;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V", ordinal = 0))
	private void afterburner$mayCull(Model<?> model, PoseStack poseStack, VertexConsumer buffer, int light, int overlay, int color, Operation<Void> original,
			@Local(argsOnly = true) RenderType type) {
		if (MixinFailures.failed(Features.MODEL_FACE_CULLING) || !ModelCulling.begin(type)) {
			original.call(model, poseStack, buffer, light, overlay, color);
			return;
		}
		ModelCulling.active = Thread.currentThread();
		try {
			original.call(model, poseStack, buffer, light, overlay, color);
		} finally {
			ModelCulling.active = null;
		}
	}
}
