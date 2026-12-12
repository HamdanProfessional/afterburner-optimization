package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.DirtyScan;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.Camera;
import net.minecraft.client.SectionUpdateTracker;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
public class DirtyScanMixin {
	@Shadow
	private @Nullable SectionUpdateTracker sectionUpdateTracker;

	@ModifyExpressionValue(method = "extract", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/LevelRenderer;visibleSections()Lit/unimi/dsi/fastutil/objects/ObjectArrayList;"))
	private ObjectArrayList<SectionRenderDispatcher.RenderSection> afterburner$onlyFlagged(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible,
			@Local(argsOnly = true) Camera camera) {
		if (MixinFailures.failed(Features.FAST_DIRTY_SCAN) || sectionUpdateTracker == null) return visible;
		return DirtyScan.sections(visible, sectionUpdateTracker, camera.position());
	}
}
