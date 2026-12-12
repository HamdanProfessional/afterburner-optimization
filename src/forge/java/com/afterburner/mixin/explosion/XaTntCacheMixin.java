package com.afterburner.mixin.explosion;

import com.afterburner.explosion.RestingTnt;
import net.minecraft.world.entity.item.PrimedTnt;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PrimedTnt.class)
public abstract class XaTntCacheMixin implements RestingTnt.Holder {
	@Unique
	private RestingTnt.@Nullable Cache afterburner$tntCache;

	@Override
	public RestingTnt.Cache afterburner$tntCache() {
		RestingTnt.Cache cache = afterburner$tntCache;
		if (cache == null) cache = afterburner$tntCache = new RestingTnt.Cache();
		return cache;
	}
}
