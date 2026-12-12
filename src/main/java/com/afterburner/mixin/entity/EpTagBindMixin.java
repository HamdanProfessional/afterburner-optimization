package com.afterburner.mixin.entity;

import com.afterburner.entity.EpChecks;
import net.minecraft.core.Holder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Holder.Reference.class)
public abstract class EpTagBindMixin {
	@Inject(method = "bindTags", at = @At("HEAD"))
	private void afterburner$tagsBound(CallbackInfo ci) {
		EpChecks.tagsChanged();
	}
}
