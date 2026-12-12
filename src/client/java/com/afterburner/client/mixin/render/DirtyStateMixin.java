package com.afterburner.client.mixin.render;

import com.afterburner.client.render.DirtyScan;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public class DirtyStateMixin {
	@Inject(method = "setDirty", at = @At("HEAD"))
	private void afterburner$flagged(boolean fromPlayer, CallbackInfo ci) {
		DirtyScan.changed();
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void afterburner$reset(CallbackInfo ci) {
		DirtyScan.changed();
	}
}
