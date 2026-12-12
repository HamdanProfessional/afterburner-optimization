package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LightWaitSection;
import com.afterburner.client.render.SectionScans;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public abstract class SectionMarkMixin implements LightWaitSection {
	@Unique
	private int afterburner$lightOffAt;

	@Override
	public int afterburner$lightOffAt() {
		return afterburner$lightOffAt;
	}

	@Override
	public void afterburner$setLightOffAt(int stamp) {
		afterburner$lightOffAt = stamp;
	}

	@Shadow
	public abstract SectionRenderDispatcher.CompiledSection getCompiled();

	@Inject(method = "setDirty", at = @At("HEAD"))
	private void afterburner$marked(boolean playerChanged, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		SectionScans.markedForRebuild();
	}

	@Inject(method = "reset", at = @At("HEAD"))
	private void afterburner$reset(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		SectionScans.markedForRebuild();
		if (!getCompiled().getRenderableBlockEntities().isEmpty()) SectionScans.blockEntitiesChanged();
	}

	@Inject(method = "setCompiled", at = @At("HEAD"))
	private void afterburner$built(SectionRenderDispatcher.CompiledSection compiled, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_VISIBILITY)) return;
		if (!compiled.getRenderableBlockEntities().isEmpty() || !getCompiled().getRenderableBlockEntities().isEmpty()) {
			SectionScans.blockEntitiesChanged();
		}
	}
}
