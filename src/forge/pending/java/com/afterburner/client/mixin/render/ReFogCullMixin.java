package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.FogCull;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class ReFogCullMixin {
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
	@Shadow
	@Final
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> nearbyVisibleSections;
	@Shadow
	private ClientLevel level;

	@ModifyExpressionValue(method = "cullTerrain", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/SectionOcclusionGraph;consumeFrustumUpdate()Z"))
	private boolean afterburner$fogMoved(boolean update, @Local(argsOnly = true) Camera camera) {
		if (MixinFailures.failed(Features.FOG_SECTION_CULL)) return update;
		return FogCull.prepare(camera, this.level) | update;
	}

	@Inject(method = "applyFrustum", at = @At("TAIL"))
	private void afterburner$fogCull(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FOG_SECTION_CULL)) return;
		FogCull.filter(this.visibleSections, true);
		FogCull.filter(this.nearbyVisibleSections, false);
	}
}
