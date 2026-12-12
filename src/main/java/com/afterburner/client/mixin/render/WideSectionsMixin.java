package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.WideSections;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionOcclusionGraph.class)
public class WideSectionsMixin {
	@ModifyReturnValue(method = "consumeFrustumUpdate", at = @At("RETURN"))
	private boolean afterburner$graphChanged(boolean changed) {
		if (MixinFailures.failed(Features.CHUNK_BATCHING)) return changed;
		if (changed) WideSections.graphChanged();
		return changed;
	}
}
