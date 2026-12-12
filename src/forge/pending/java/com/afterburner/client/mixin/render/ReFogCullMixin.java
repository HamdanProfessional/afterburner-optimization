package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.FogCull;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public class ReFogCullMixin {
	@Shadow
	@Final
	private LevelRenderer levelRenderer;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	private @Nullable ClientLevel level;

	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;consumeFrustumUpdate()Z"))
	private boolean afterburner$fogMoved(boolean update) {
		if (MixinFailures.failed(Features.FOG_SECTION_CULL)) return update;
		return FogCull.prepare(levelRenderState.cameraRenderState, level) | update;
	}

	@Inject(method = "applyFrustum", at = @At("TAIL"))
	private void afterburner$fogCull(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FOG_SECTION_CULL)) return;
		FogCull.filter(levelRenderer.visibleSections(), true);
		FogCull.filter(levelRenderer.nearbyVisibleSections(), false);
	}
}
