package com.afterburner.mixin.explosion;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.explosion.ExposureRays;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerExplosion.class)
public class XaExposureMixin {
	@WrapMethod(method = "getSeenPercent")
	private static float afterburner$seenPercent(Vec3 center, Entity entity, Operation<Float> original) {
		if (MixinFailures.failed(Features.FAST_EXPOSURE)) return original.call(center, entity);
		float ours = ExposureRays.seenPercent(center, entity);
		if (ExposureRays.CHECK) ExposureRays.entity(ours, original.call(center, entity), entity);
		return ours;
	}

	@WrapMethod(method = "hurtEntities")
	private void afterburner$hurtEntities(java.util.List<net.minecraft.core.BlockPos> blocks, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAST_EXPOSURE)) {
			original.call(blocks);
			return;
		}
		ExposureRays.Scope scope = ExposureRays.enter(((ServerExplosion) (Object) this).level());
		try {
			original.call(blocks);
		} finally {
			ExposureRays.leave(scope);
		}
	}

	@WrapMethod(method = "explode")
	private int afterburner$explode(Operation<Integer> original) {
		if (!MixinFailures.failed(Features.FAST_EXPOSURE)) ExposureRays.changed();
		return original.call();
	}
}
