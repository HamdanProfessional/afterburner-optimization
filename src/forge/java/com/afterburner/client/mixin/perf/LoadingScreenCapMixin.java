package com.afterburner.client.mixin.perf;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.system.FramesFirst;
import com.mojang.blaze3d.platform.FramerateLimitTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FramerateLimitTracker.class)
public class LoadingScreenCapMixin {
	private static final int LOADING_SCREEN_FPS = 30;

	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void afterburner$capLoadingScreen(CallbackInfoReturnable<Integer> cir) {
		if (MixinFailures.failed(Features.LOADING_SCREEN_CAP)) return;
		boolean loading = Minecraft.getInstance().gui != null && Minecraft.getInstance().gui.screen() instanceof LevelLoadingScreen;
		if (loading && cir.getReturnValueI() > LOADING_SCREEN_FPS) cir.setReturnValue(LOADING_SCREEN_FPS);
		int cap = FramesFirst.loadCap();
		if (cap > 0 && cir.getReturnValueI() > cap) cir.setReturnValue(cap);
	}
}
