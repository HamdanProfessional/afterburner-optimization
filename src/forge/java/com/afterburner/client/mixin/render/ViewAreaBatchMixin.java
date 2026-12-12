package com.afterburner.client.mixin.render;

import com.afterburner.client.render.ChunkBatcher;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ViewArea.class)
public class ViewAreaBatchMixin {
	@Inject(method = "createSections", at = @At("HEAD"))
	private void afterburner$begin(SectionRenderDispatcher dispatcher, CallbackInfo ci) {
		ChunkBatcher.viewAreaSections = true;
	}

	@Inject(method = "createSections", at = @At("RETURN"))
	private void afterburner$end(SectionRenderDispatcher dispatcher, CallbackInfo ci) {
		ChunkBatcher.viewAreaSections = false;
	}
}
