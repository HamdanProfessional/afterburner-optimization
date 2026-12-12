package com.afterburner.mixin.saves;

import com.afterburner.saves.ClockChanged;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.clock.ServerClockManager$ServerClockInstance")
public abstract class TaClockInstanceMixin implements ClockChanged {
	@Shadow
	private long totalTicks;
	@Shadow
	private float partialTick;
	@Unique
	private long afterburner$beforeTicks;
	@Unique
	private int afterburner$beforePartial;
	@Unique
	private boolean afterburner$changed;

	@Inject(method = "tick", at = @At("HEAD"))
	private void afterburner$before(CallbackInfo ci) {
		afterburner$beforeTicks = totalTicks;
		afterburner$beforePartial = Float.floatToRawIntBits(partialTick);
	}

	@Inject(method = "tick", at = @At("RETURN"))
	private void afterburner$after(CallbackInfo ci) {
		if (afterburner$beforeTicks != totalTicks || afterburner$beforePartial != Float.floatToRawIntBits(partialTick)) afterburner$changed = true;
	}

	@Override
	public boolean afterburner$takeChanged() {
		boolean changed = afterburner$changed;
		afterburner$changed = false;
		return changed;
	}
}
