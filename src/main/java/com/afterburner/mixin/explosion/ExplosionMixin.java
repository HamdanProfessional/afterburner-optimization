package com.afterburner.mixin.explosion;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.explosion.ExplosionRays;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;

@Mixin(Explosion.class)
public class ExplosionMixin {
	@Shadow
	@Final
	private Level level;
	@Shadow
	@Final
	private float radius;
	@Shadow
	@Final
	private ExplosionDamageCalculator damageCalculator;

	@Unique
	private @Nullable List<BlockPos> afterburner$positions;

	@Inject(method = "explode", at = @At("HEAD"))
	private void afterburner$blocksOnce(CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_EXPLOSIONS)) return;
		Explosion self = (Explosion) (Object) this;
		if (this.level instanceof ServerLevel server && ExplosionRays.cacheable(this.damageCalculator)) {
			this.afterburner$positions = ExplosionRays.explodedPositions(self, server, self.center(), this.radius, this.damageCalculator);
		}
	}

	@WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"))
	private BlockPos afterburner$skipWalk(double x, double y, double z, Operation<BlockPos> original) {
		if (MixinFailures.failed(Features.FAST_EXPLOSIONS)) return original.call(x, y, z);
		if (this.afterburner$positions == null) return original.call(x, y, z);
		return new BlockPos(0, Integer.MAX_VALUE, 0);
	}

	@WrapOperation(method = "explode", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectArrayList;addAll(Ljava/util/Collection;)Z"))
	private boolean afterburner$addOnce(ObjectArrayList<BlockPos> toBlow, Collection<? extends BlockPos> positions, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.FAST_EXPLOSIONS)) return original.call(toBlow, positions);
		List<BlockPos> workedOut = this.afterburner$positions;
		return original.call(toBlow, workedOut != null ? workedOut : positions);
	}
}
