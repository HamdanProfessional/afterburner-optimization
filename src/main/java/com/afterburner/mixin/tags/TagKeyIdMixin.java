package com.afterburner.mixin.tags;

import com.afterburner.tags.TagIds;
import com.afterburner.tags.TagMasks;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TagKey.class)
public abstract class TagKeyIdMixin implements TagIds {
	@Unique
	private int afterburner$idPlusOne;

	@Override
	public int afterburner$tagId() {
		return afterburner$idPlusOne - 1;
	}

	@Override
	public void afterburner$setTagId(int id) {
		afterburner$idPlusOne = id + 1;
	}

	@Inject(method = "create", at = @At("RETURN"))
	private static void afterburner$number(ResourceKey<?> registry, Identifier location, CallbackInfoReturnable<TagKey<?>> cir) {
		TagMasks.assign(cir.getReturnValue());
	}
}
