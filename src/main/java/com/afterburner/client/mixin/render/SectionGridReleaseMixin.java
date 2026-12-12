package com.afterburner.client.mixin.render;

import com.afterburner.client.render.SectionStateGrid;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SectionCompiler.class)
public abstract class SectionGridReleaseMixin {
	@ModifyReturnValue(method = "compile", at = @At("RETURN"))
	private SectionCompiler.Results afterburner$gridDone(SectionCompiler.Results results, @Local(argsOnly = true) RenderSectionRegion region) {
		if ((Object) region instanceof SectionStateGrid.Held held) held.afterburner$releaseGrid();
		return results;
	}
}
