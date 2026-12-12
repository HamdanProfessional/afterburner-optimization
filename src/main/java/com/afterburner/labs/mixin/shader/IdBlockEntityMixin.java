package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackIds;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockEntityRenderDispatcher.class)
public class IdBlockEntityMixin {
	@WrapMethod(method = "submit")
	private void afterburner$blockEntityId(BlockEntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera,
			Operation<Void> original) {
		if (!PackIds.on()) {
			original.call(state, poseStack, collector, camera);
			return;
		}
		int saved = PackIds.enter(((BlockEntityStateAccessor) state).afterburner$blockState());
		try {
			original.call(state, poseStack, collector, camera);
		} finally {
			PackIds.leave(saved);
		}
	}
}
