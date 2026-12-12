package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackIds;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(EntityRenderDispatcher.class)
public class IdEntityMixin {
	@WrapMethod(method = "submit")
	private void afterburner$entityId(EntityRenderState renderState, CameraRenderState camera, double x, double y, double z, PoseStack poseStack,
			SubmitNodeCollector collector, Operation<Void> original) {
		if (!PackIds.on()) {
			original.call(renderState, camera, x, y, z, poseStack, collector);
			return;
		}
		int saved = PackIds.enter(renderState);
		try {
			original.call(renderState, camera, x, y, z, poseStack, collector);
		} finally {
			PackIds.leave(saved);
		}
	}
}
