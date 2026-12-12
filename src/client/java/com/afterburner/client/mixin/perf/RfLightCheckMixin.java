package com.afterburner.client.mixin.perf;

import com.afterburner.client.perf.LightChecksum;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class RfLightCheckMixin {
	@Shadow
	private @Nullable ClientLevel level;

	@Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/lighting/LevelLightEngine;runLightUpdates()I", shift = At.Shift.AFTER))
	private void afterburner$check(CallbackInfo ci) {
		if (LightChecksum.CHECK && level != null) LightChecksum.onFrame(level);
	}
}
