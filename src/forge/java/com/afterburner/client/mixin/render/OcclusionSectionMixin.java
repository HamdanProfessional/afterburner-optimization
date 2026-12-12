package com.afterburner.client.mixin.render;

import com.afterburner.client.render.OccludedSection;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(SectionRenderDispatcher.RenderSection.class)
public class OcclusionSectionMixin implements OccludedSection {
	@Unique
	private long afterburner$hiddenAt = -1;
	@Unique
	private float afterburner$allowed;

	@Override
	public long afterburner$hiddenAt() {
		return afterburner$hiddenAt;
	}

	@Override
	public float afterburner$allowed() {
		return afterburner$allowed;
	}

	@Override
	public void afterburner$setHiddenAt(long frame, float allowed) {
		afterburner$hiddenAt = frame;
		afterburner$allowed = allowed;
	}
}
