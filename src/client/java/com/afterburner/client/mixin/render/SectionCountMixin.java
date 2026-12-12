package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
public class SectionCountMixin {
	@Unique
	private int afterburner$count;
	@Unique
	private long afterburner$countedAt;

	@Inject(method = "countRenderedSections", at = @At("HEAD"), cancellable = true)
	private void afterburner$recent(CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		if (System.nanoTime() - afterburner$countedAt < 250_000_000L) cir.setReturnValue(afterburner$count);
	}

	@Inject(method = "countRenderedSections", at = @At("RETURN"))
	private void afterburner$counted(CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		afterburner$count = cir.getReturnValue();
		afterburner$countedAt = System.nanoTime();
	}
}
