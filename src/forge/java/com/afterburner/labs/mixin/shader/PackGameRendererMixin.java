package com.afterburner.labs.mixin.shader;

import com.afterburner.labs.shaderpack.game.PackHand;
import com.afterburner.labs.shaderpack.game.Shaderpacks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class PackGameRendererMixin {
	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0, target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;"))
	private Matrix4f afterburner$bobOutOfProjection(Matrix4f projection, Matrix4fc bob, Operation<Matrix4f> original) {
		return Shaderpacks.movesBob(Minecraft.getInstance()) ? projection : original.call(projection, bob);
	}

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;rotation(Lorg/joml/Quaternionfc;)Lorg/joml/Matrix4f;"))
	private Matrix4f afterburner$bobIntoView(Matrix4f view, Quaternionfc rotation, Operation<Matrix4f> original, @Local PoseStack bob) {
		Matrix4f m = original.call(view, rotation);
		if (Shaderpacks.movesBob(Minecraft.getInstance())) bob.last().pose().mul(m, m);
		return m;
	}

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
	private void afterburner$handDepth(int mask, boolean checkError, Operation<Void> original) {
		if (!Shaderpacks.beforeHand()) original.call(mask, checkError);
	}

	@WrapOperation(method = "renderItemInHand", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V"))
	private void afterburner$translucentHand(ItemInHandRenderer hands, float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers,
			LocalPlayer player, int light, Operation<Void> original) {
		if (Shaderpacks.handDrawn()) PackHand.drawLate(hands, () -> original.call(hands, partialTick, pose, buffers, player, light));
		else original.call(hands, partialTick, pose, buffers, player, light);
	}

	@Inject(method = "renderItemInHand", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;renderScreenEffect(Lnet/minecraft/client/Minecraft;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
	private void afterburner$finishBeforeOverlays(Camera camera, float partialTick, Matrix4f view, CallbackInfo ci) {
		Shaderpacks.finish(Minecraft.getInstance());
	}

	@Inject(method = "renderLevel", at = @At("TAIL"))
	private void afterburner$finish(DeltaTracker delta, CallbackInfo ci) {
		Shaderpacks.finish(Minecraft.getInstance());
	}
}
