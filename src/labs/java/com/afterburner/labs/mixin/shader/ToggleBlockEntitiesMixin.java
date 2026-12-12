package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.ShadowEntities;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class ToggleBlockEntitiesMixin {
	@WrapOperation(method = "submitBlockEntities", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderDispatcher;submit(Lnet/minecraft/client/renderer/blockentity/state/BlockEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"))
	private void afterburner$blockEntityOrders(BlockEntityRenderDispatcher dispatcher, BlockEntityRenderState state, PoseStack poseStack,
			SubmitNodeCollector collector, CameraRenderState camera, Operation<Void> original) {
		original.call(dispatcher, state, poseStack, ShadowEntities.blockEntities(collector), camera);
	}
}
