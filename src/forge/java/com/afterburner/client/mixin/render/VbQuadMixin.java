package com.afterburner.client.mixin.render;

import com.afterburner.client.render.BulkTarget;
import com.afterburner.client.render.VertexBulk;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VertexConsumer.class)
public interface VbQuadMixin {
	@Inject(method = "putBakedQuad", at = @At("HEAD"), cancellable = true)
	private void afterburner$bulkQuad(PoseStack.Pose pose, BakedQuad quad, QuadInstance instance, CallbackInfo ci) {
		if (this instanceof BulkTarget target && VertexBulk.putBakedQuad(pose, quad, instance, target)) ci.cancel();
	}
}
