package com.afterburner.client.mixin.render;

import com.afterburner.client.render.DirtyScan;
import net.minecraft.client.SectionUpdateTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionUpdateTracker.SectionDirtyState.class)
public class DirtyStateMixin {
	@Shadow
	private long sectionNode;

	@Inject(method = "setDirty", at = @At("HEAD"))
	private void afterburner$flagged(boolean fromPlayer, CallbackInfo ci) {
		DirtyScan.changed();
	}

	@Inject(method = "setSectionNode", at = @At("HEAD"))
	private void afterburner$moved(long node, CallbackInfo ci) {
		if (node != sectionNode) DirtyScan.changed();
	}
}
