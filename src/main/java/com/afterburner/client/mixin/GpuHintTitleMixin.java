package com.afterburner.client.mixin;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.GpuChoice;
import com.afterburner.client.LoaderNote;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class GpuHintTitleMixin {
	@Inject(method = "init", at = @At("TAIL"))
	private void afterburner$gpuHint(CallbackInfo ci) {
		LoaderNote.toastOnce();
		if (MixinFailures.failed(Features.GPU_HINT)) return;
		GpuChoice.toastOnce();
	}
}
