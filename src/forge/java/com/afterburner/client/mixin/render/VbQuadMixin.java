package com.afterburner.client.mixin.render;

import com.afterburner.client.render.BulkTarget;
import com.afterburner.client.render.VertexBulk;
import com.afterburner.client.render.VertexBulkCheck;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexConsumer.class)
public interface VbQuadMixin {
	@Inject(method = "putBulkData(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lnet/minecraft/client/renderer/block/model/BakedQuad;[FFFFF[II)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$bulkQuad(PoseStack.Pose pose, BakedQuad quad, float[] brightness, float red, float green, float blue, float alpha, int[] lights, int overlay,
			CallbackInfo ci) {
		if (this instanceof BulkTarget target && !VertexBulkCheck.vanilla() && VertexBulkCheck.passed()
				&& VertexBulk.putBakedQuad(pose, quad, brightness, red, green, blue, alpha, lights, overlay, target)) {
			ci.cancel();
		}
	}
}
