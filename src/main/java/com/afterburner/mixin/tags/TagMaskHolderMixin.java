package com.afterburner.mixin.tags;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tags.TagIds;
import com.afterburner.tags.TagMask;
import com.afterburner.tags.TagMasks;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Holder.Reference.class)
public abstract class TagMaskHolderMixin<T> {
	@Shadow
	private @Nullable Set<TagKey<T>> tags;

	@Unique
	private @Nullable TagMask afterburner$mask;

	@Inject(method = "bindTags", at = @At("TAIL"))
	private void afterburner$buildMask(CallbackInfo ci) {
		Set<TagKey<T>> bound = this.tags;
		this.afterburner$mask = bound == null || MixinFailures.failed(Features.TAG_MASKS) ? null : TagMasks.build(bound);
	}

	@Redirect(method = "is(Lnet/minecraft/tags/TagKey;)Z", at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z"))
	private boolean afterburner$maskedContains(Set<TagKey<T>> set, Object tag) {
		TagMask mask = this.afterburner$mask;
		if (mask != null && mask.of == set && tag instanceof TagIds ids) {
			ResourceKey<?> registry = mask.registry;
			boolean has;
			if (registry == null) {
				has = false;
			} else {
				int id = ids.afterburner$tagId();
				if (id < 0 || ((TagKey<?>) tag).registry() != registry) return set.contains(tag);
				has = mask.has(id);
			}
			if (TagMasks.CHECK) TagMasks.compare(has, set.contains(tag), tag);
			return has;
		}
		return set.contains(tag);
	}
}
