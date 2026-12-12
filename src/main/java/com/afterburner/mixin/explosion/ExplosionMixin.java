package com.afterburner.mixin.explosion;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.explosion.ExplosionRays;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ServerExplosion.class)
public class ExplosionMixin {
	@Shadow
	@Final
	private float radius;
	@Shadow
	@Final
	private ExplosionDamageCalculator damageCalculator;

	@Inject(method = "calculateExplodedPositions", at = @At("HEAD"), cancellable = true)
	private void afterburner$blocksOnce(CallbackInfoReturnable<List<BlockPos>> cir) {
		if (MixinFailures.failed(Features.FAST_EXPLOSIONS)) return;
		ServerExplosion self = (ServerExplosion) (Object) this;
		if (ExplosionRays.cacheable(this.damageCalculator)) {
			cir.setReturnValue(ExplosionRays.explodedPositions(self, self.level(), self.center(), this.radius, this.damageCalculator));
		}
	}
}
