package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.TemplateCache;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StructureTemplate.class)
public abstract class TemplateEditMixin implements TemplateCache.Edited {
	@Unique
	private volatile boolean afterburner$edited;

	@Inject(method = {"fillFromWorld", "setAuthor"}, at = @At("HEAD"))
	private void afterburner$edit(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_TEMPLATES)) return;
		afterburner$edited = true;
	}

	@Override
	public boolean afterburner$edited() {
		return afterburner$edited;
	}

	@Override
	public void afterburner$markEdited() {
		afterburner$edited = true;
	}
}
