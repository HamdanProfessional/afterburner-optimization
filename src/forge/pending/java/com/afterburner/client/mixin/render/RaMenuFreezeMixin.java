package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.render.MenuFreeze;
import com.afterburner.client.render.MenuFreezeRule;
import com.afterburner.client.render.SingleClear;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class RaMenuFreezeMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	@Final
	GuiRenderState guiRenderState;

	@Unique
	private MenuFreezeRule.Verdict afterburner$verdict = MenuFreezeRule.Verdict.LIVE;
	@Unique
	private boolean afterburner$levelRan;

	@Unique
	private static boolean afterburner$on() {
		return !MixinFailures.failed(Features.MENU_FREEZE) && Features.MENU_FREEZE.enabled() && !MenuFreeze.failed();
	}

	@Unique
	private boolean afterburner$blocked() {
		return Addons.shaderPackActive() || this.minecraft.getOverlay() != null || this.minecraft.screen instanceof LevelLoadingScreen;
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$decide(DeltaTracker tracker, boolean renderLevel, CallbackInfo ci) {
		this.afterburner$levelRan = false;
		MenuFreezeRule.Verdict verdict = MenuFreezeRule.Verdict.LIVE;
		if (afterburner$on()) {
			Minecraft mc = this.minecraft;
			verdict = MenuFreeze.RULE.early(true, this.afterburner$blocked(), mc.screen, mc.level, mc.level == null ? null : mc.level.dimension(),
				mc.getWindow().getWidth(), mc.getWindow().getHeight(), System.nanoTime());
		}
		if (!MenuFreeze.RULE.valid()) MenuFreeze.release();
		this.afterburner$verdict = verdict;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
	private void afterburner$level(GameRenderer self, DeltaTracker tracker, Operation<Void> original) {
		this.afterburner$levelRan = true;
		original.call(self, tracker);
	}

	@WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V"))
	private void afterburner$world(LevelRenderer self, GraphicsResourceAllocator allocator, DeltaTracker tracker, boolean renderBlockOutline, Camera camera,
			Matrix4f frustumMatrix, Matrix4f projectionMatrix, Matrix4f cullingProjection, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean shouldRenderSky,
			Operation<Void> original) {
		if (this.afterburner$verdict == MenuFreezeRule.Verdict.FROZEN) return;
		original.call(self, allocator, tracker, renderBlockOutline, camera, frustumMatrix, projectionMatrix, cullingProjection, fogBuffer, fogColor, shouldRenderSky);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;doEntityOutline()V"))
	private void afterburner$outline(LevelRenderer self, Operation<Void> original) {
		if (this.afterburner$verdict != MenuFreezeRule.Verdict.FROZEN) original.call(self);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
	private void afterburner$effects(PostChain chain, RenderTarget target, GraphicsResourceAllocator allocator, Operation<Void> original) {
		if (this.afterburner$verdict != MenuFreezeRule.Verdict.FROZEN) original.call(chain, target, allocator);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
	private void afterburner$restoreOrKeep(FogRenderer self, Operation<Void> original) {
		MenuFreezeRule.Verdict verdict = this.afterburner$verdict;
		if (this.afterburner$levelRan && verdict == MenuFreezeRule.Verdict.FROZEN) {
			RenderTarget main = this.minecraft.getMainRenderTarget();
			if (MenuFreeze.restore(main)) {
				SingleClear.drop();
			} else {
				MenuFreeze.RULE.invalidate();
			}
		}
		original.call(self);
		if (this.afterburner$levelRan && verdict == MenuFreezeRule.Verdict.CAPTURE) {
			Minecraft mc = this.minecraft;
			RenderTarget main = mc.getMainRenderTarget();
			if (MenuFreeze.capture(main)) {
				MenuFreeze.RULE.captured(mc.level, mc.level == null ? null : mc.level.dimension(), main.width, main.height, System.nanoTime());
			} else {
				MenuFreeze.RULE.invalidate();
			}
		}
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V"))
	private void afterburner$learn(GuiRenderer self, GpuBufferSlice fogBuffer, Operation<Void> original) {
		if (afterburner$on()) {
			boolean blur = ((RaBlurAccessor) this.guiRenderState).afterburner$firstStratumAfterBlur() != Integer.MAX_VALUE;
			MenuFreeze.RULE.learn(blur && this.afterburner$levelRan, this.minecraft.screen);
		}
		original.call(self, fogBuffer);
	}
}
