package com.afterburner.client.mixin.render;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.client.render.DirtyScan;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public class DirtyScanMixin {
	@WrapOperation(method = "compileSections", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;iterator()Lit/unimi/dsi/fastutil/objects/ObjectListIterator;", ordinal = 0))
	private ObjectListIterator<SectionRenderDispatcher.RenderSection> afterburner$onlyFlagged(ObjectArrayList<SectionRenderDispatcher.RenderSection> visible,
			Operation<ObjectListIterator<SectionRenderDispatcher.RenderSection>> original, @Local(argsOnly = true) Camera camera) {
		if (MixinFailures.failed(Features.FAST_DIRTY_SCAN)) return original.call(visible);
		return DirtyScan.sections(visible, camera.position()).iterator();
	}
}
