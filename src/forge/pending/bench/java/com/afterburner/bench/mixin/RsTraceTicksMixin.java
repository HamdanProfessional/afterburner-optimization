package com.afterburner.bench.mixin;

import com.afterburner.bench.RsTrace;
import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelTicks.class)
public abstract class RsTraceTicksMixin {
	@Inject(method = "schedule", at = @At("HEAD"))
	private void afterburner$traceSchedule(ScheduledTick<?> tick, CallbackInfo ci) {
		if (RsTrace.ON) {
			BlockPos pos = tick.pos();
			RsTrace.log("T+", pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + RsTrace.name(tick.type()) + " " + tick.triggerTick() + " " + tick.priority() + " " + tick.subTickOrder());
		}
	}
}
