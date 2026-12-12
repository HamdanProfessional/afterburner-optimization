package com.afterburner.mixin.saves;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.saves.ClockChanged;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

@Mixin(ServerClockManager.class)
public abstract class TaClockManagerMixin {
	@Shadow
	@Final
	private Map<Holder<WorldClock>, ServerClockManager.ServerClockInstance> clocks;
	@Unique
	private boolean afterburner$ticked;

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/clock/ServerClockManager;setDirty()V"))
	private void afterburner$onlyIfMoved(ServerClockManager self, Operation<Void> original) {
		if (MixinFailures.failed(Features.QUIET_TICKETS)) {
			original.call(self);
			return;
		}
		boolean moved = false;
		for (ServerClockManager.ServerClockInstance clock : clocks.values()) {
			moved |= ((ClockChanged) clock).afterburner$takeChanged();
		}
		if (!afterburner$ticked || moved) {
			afterburner$ticked = true;
			original.call(self);
		}
	}
}
