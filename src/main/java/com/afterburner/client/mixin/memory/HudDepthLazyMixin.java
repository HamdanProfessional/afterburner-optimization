package com.afterburner.client.mixin.memory;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class HudDepthLazyMixin {
	@Shadow @Final private RenderTarget hud3DTarget;
	@Shadow @Final private Minecraft minecraft;
	@Unique private int afterburner$unusedFrames;

	@Redirect(method = "<init>", at = @At(value = "NEW", target = "(Ljava/lang/String;IILcom/mojang/renderpearl/api/GpuFormat;Lcom/mojang/renderpearl/api/GpuFormat;)Lcom/mojang/blaze3d/pipeline/TextureTarget;"))
	private TextureTarget afterburner$tiny(String name, int w, int h, GpuFormat color, GpuFormat depth) {
		if (!MixinFailures.failed(Features.GPU_IDLE_MEMORY) && "hud_3d_depth".equals(name)) {
			return new TextureTarget(name, 1, 1, color, depth);
		}
		return new TextureTarget(name, w, h, color, depth);
	}

	@Redirect(method = "resize", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;resize(II)V"))
	private void afterburner$resize(RenderTarget target, int w, int h) {
		if (target == this.hud3DTarget && !MixinFailures.failed(Features.GPU_IDLE_MEMORY) && target.width == 1 && target.height == 1) return;
		target.resize(w, h);
	}

	@Shadow @Final private java.util.List<?> appliedPostEffects;

	@Inject(method = "render", at = @At("HEAD"))
	private void afterburner$size(CallbackInfo ci) {
		if (MixinFailures.failed(Features.GPU_IDLE_MEMORY)) return;
		int w = this.minecraft.getWindow().getWidth();
		int h = this.minecraft.getWindow().getHeight();
		if (!this.appliedPostEffects.isEmpty()) {
			this.afterburner$unusedFrames = 0;
			if (this.hud3DTarget.width != w || this.hud3DTarget.height != h) this.hud3DTarget.resize(w, h);
		} else if (this.hud3DTarget.width != 1 || this.hud3DTarget.height != 1) {
			if (++this.afterburner$unusedFrames >= 300) {
				this.hud3DTarget.resize(1, 1);
				this.afterburner$unusedFrames = 0;
			}
		}
	}
}
