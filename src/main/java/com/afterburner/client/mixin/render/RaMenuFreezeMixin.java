package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.Addons;
import com.afterburner.client.render.MenuFreeze;
import com.afterburner.client.render.MenuFreezeRule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.GameRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class RaMenuFreezeMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private GameRenderState gameRenderState;
	@Shadow @Final private RenderTarget mainRenderTarget;

	@Unique private boolean afterburner$skippedExtract;
	@Unique private MenuFreezeRule.Verdict afterburner$verdict = MenuFreezeRule.Verdict.LIVE;

	@Unique
	private static boolean afterburner$on() {
		return !MixinFailures.failed(Features.MENU_FREEZE) && Features.MENU_FREEZE.enabled() && !MenuFreeze.failed();
	}

	@Unique
	private boolean afterburner$blocked() {
		return Addons.shaderPackActive() || this.minecraft.gui.overlay() != null || this.minecraft.gui.screen() instanceof LevelLoadingScreen;
	}

	@WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/extract/LevelExtractor;extract(Lnet/minecraft/client/DeltaTracker;Lnet/minecraft/client/Camera;F)V"))
	private void afterburner$extract(LevelExtractor self, DeltaTracker tracker, Camera camera, float partial, Operation<Void> original) {
		this.afterburner$skippedExtract = false;
		if (afterburner$on()) {
			Minecraft mc = this.minecraft;
			if (MenuFreeze.RULE.skipExtract(true, mc.gui.screen(), mc.level, mc.level == null ? null : mc.level.dimension(), this.afterburner$blocked(),
				this.gameRenderState.windowRenderState.width, this.gameRenderState.windowRenderState.height, System.nanoTime())) {
				this.afterburner$skippedExtract = true;
				return;
			}
		}
		original.call(self, tracker, camera, partial);
	}

	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$decide(CallbackInfo ci) {
		boolean skipped = this.afterburner$skippedExtract;
		this.afterburner$skippedExtract = false;
		MenuFreezeRule.Verdict verdict = MenuFreezeRule.Verdict.LIVE;
		if (afterburner$on() && this.gameRenderState.shouldRenderLevel) {
			Minecraft mc = this.minecraft;
			boolean blur = ((RaBlurAccessor) this.gameRenderState.guiRenderState).afterburner$firstStratumAfterBlur() != Integer.MAX_VALUE;
			verdict = MenuFreeze.RULE.decide(true, blur, this.afterburner$blocked(), skipped, mc.gui.screen(), mc.level,
				mc.level == null ? null : mc.level.dimension(), this.gameRenderState.windowRenderState.width, this.gameRenderState.windowRenderState.height, System.nanoTime());
		} else {
			MenuFreeze.RULE.decide(false, false, false, false, null, null, null, 0, 0, 0L);
		}
		if (verdict == MenuFreezeRule.Verdict.LIVE) MenuFreeze.release();
		this.afterburner$verdict = verdict;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel()V"))
	private void afterburner$level(GameRenderer self, Operation<Void> original) {
		if (this.afterburner$verdict != MenuFreezeRule.Verdict.FROZEN) original.call(self);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;tryTakeScreenshotIfNeeded()V"))
	private void afterburner$restore(GameRenderer self, Operation<Void> original) {
		if (this.afterburner$verdict == MenuFreezeRule.Verdict.FROZEN) {
			if (!MenuFreeze.restore(this.mainRenderTarget)) MenuFreeze.RULE.invalidate();
			return;
		}
		original.call(self);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;blitEntityOutline()V"))
	private void afterburner$outline(LevelRenderer self, Operation<Void> original) {
		if (this.afterburner$verdict != MenuFreezeRule.Verdict.FROZEN) original.call(self);
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;applyPostEffects()V"))
	private void afterburner$effects(GameRenderer self, Operation<Void> original) {
		if (this.afterburner$verdict == MenuFreezeRule.Verdict.FROZEN) return;
		original.call(self);
		if (this.afterburner$verdict == MenuFreezeRule.Verdict.CAPTURE) {
			Minecraft mc = this.minecraft;
			if (MenuFreeze.capture(this.mainRenderTarget)) {
				MenuFreeze.RULE.captured(mc.level, mc.level == null ? null : mc.level.dimension(),
					this.mainRenderTarget.width, this.mainRenderTarget.height, System.nanoTime());
			} else {
				MenuFreeze.RULE.invalidate();
			}
		}
	}
}
