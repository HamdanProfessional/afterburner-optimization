package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.SlowAnimations;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.renderer.texture.SpriteContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SpriteContents.AnimationState.class)
public class AnimationSlowMixin {
	@Shadow
	@Final
	private Int2ObjectMap<GpuTextureView> frameTexturesByIndex;
	@Shadow
	private boolean isDirty;
	@Unique
	private int afterburner$ticks, afterburner$phase = SlowAnimations.nextPhase();
	@Unique
	private boolean afterburner$waits;
	@Unique
	private byte afterburner$big;

	@Inject(method = "tick", at = @At("TAIL"))
	private void afterburner$count(CallbackInfo ci) {
		if (MixinFailures.failed(Features.SLOW_BIG_ANIMATIONS)) return;
		if (afterburner$big == 0) {
			GpuTextureView any = frameTexturesByIndex.values().iterator().next();
			afterburner$big = (byte) (SlowAnimations.big(any.getWidth(0), any.getHeight(0)) ? 1 : -1);
		}
		afterburner$waits = afterburner$big > 0 && SlowAnimations.waits(++afterburner$ticks, afterburner$phase, SlowAnimations.STRIDE);
	}

	@Inject(method = "needsToDraw", at = @At("HEAD"), cancellable = true)
	private void afterburner$wait(CallbackInfoReturnable<Boolean> cir) {
		if (afterburner$waits && !isDirty && !MixinFailures.failed(Features.SLOW_BIG_ANIMATIONS)) cir.setReturnValue(false);
	}
}
