package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.RestingEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(Entity.class)
public abstract class RestingEffectsMixin implements RestingEffects.Holder {
	@Unique
	private RestingEffects.@Nullable Cache afterburner$effects;

	@Override
	public RestingEffects.Cache afterburner$effectCache() {
		RestingEffects.Cache cache = afterburner$effects;
		if (cache == null) cache = afterburner$effects = new RestingEffects.Cache();
		return cache;
	}

	@Shadow
	protected abstract boolean isAffectedByBlocks();

	@Shadow
	protected abstract int getFireImmuneTicks();

	@Inject(method = "applyEffectsFromBlocks(Ljava/util/List;)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipInert(List<?> movements, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		Entity item = (Entity) (Object) this;
		if (!(item instanceof ItemEntity || item instanceof Mob) || item.level().isClientSide()) return;
		if (!RestingEffects.wouldDoNothing(item, movements, isAffectedByBlocks(), getFireImmuneTicks())) return;
		if (CollisionCheck.ENABLED) {
			afterburner$effectCache().before = RestingEffects.snapshot(item);
			return;
		}
		ci.cancel();
	}

	@Inject(method = "applyEffectsFromBlocks(Ljava/util/List;)V", at = @At("RETURN"))
	private void afterburner$checkInert(List<?> movements, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		if (!CollisionCheck.ENABLED) return;
		Entity item = (Entity) (Object) this;
		RestingEffects.Cache cache = afterburner$effectCache();
		Object[] before = cache.before;
		if (before == null) return;
		cache.before = null;
		Object[] after = RestingEffects.snapshot(item);
		boolean same = RestingEffects.sameSnapshot(before, after);
		if (!same) {
			CollisionCheck.result("resting effects", false, "a " + item.getType().toShortString() + " at " + item.position() + " was changed by a step expected to do nothing (answer kind "
					+ cache.branch + "): before " + java.util.Arrays.toString(before) + ", after " + java.util.Arrays.toString(after));
		} else {
			CollisionCheck.result("resting effects", true, "");
		}
	}
}
