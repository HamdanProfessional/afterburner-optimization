package com.afterburner.mixin.collision;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.collision.CollisionCheck;
import com.afterburner.collision.RestingEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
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
	@Shadow
	private List<?> movementThisTick;
	@Shadow
	private boolean wasOnFire;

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

	@Inject(method = "applyEffectsFromBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipInert(Vec3 from, Vec3 to, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		Entity item = (Entity) (Object) this;
		if (!(item instanceof ItemEntity || item instanceof Mob) || item.level().isClientSide()) return;
		if (!RestingEffects.wouldDoNothing(item, movementThisTick, from, to, isAffectedByBlocks(), getFireImmuneTicks(), wasOnFire)) return;
		if (CollisionCheck.ENABLED) {
			afterburner$effectCache().before = RestingEffects.snapshot(item);
			return;
		}
		movementThisTick.clear();
		ci.cancel();
	}

	@Inject(method = "applyEffectsFromBlocks(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V", at = @At("RETURN"))
	private void afterburner$checkInert(Vec3 from, Vec3 to, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_COLLISIONS)) return;
		if (!CollisionCheck.ENABLED) return;
		Entity item = (Entity) (Object) this;
		RestingEffects.Cache cache = afterburner$effectCache();
		Object[] before = cache.before;
		if (before == null) return;
		cache.before = null;
		boolean same = RestingEffects.sameSnapshot(before, RestingEffects.snapshot(item));
		CollisionCheck.result("resting effects", same, "an entity at " + item.position() + " was changed by a step expected to do nothing");
	}
}
