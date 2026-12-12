package com.afterburner.mixin.ai;

import com.afterburner.ai.MaskedBrain;
import com.afterburner.ai.MaskedSlot;
import net.minecraft.world.entity.ai.memory.MemorySlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MemorySlot.class)
public abstract class MemorySlotMixin<T> implements MaskedSlot {
	@Shadow
	private T value;

	@Unique
	private MaskedBrain afterburner$brain;
	@Unique
	private long afterburner$bit;

	@Override
	public void afterburner$attach(MaskedBrain brain, long bit) {
		afterburner$brain = brain;
		afterburner$bit = bit;
		brain.afterburner$setBit(bit, value != null);
	}

	@Override
	public long afterburner$bit() {
		return afterburner$bit;
	}

	@Override
	public boolean afterburner$has() {
		return value != null;
	}

	@Inject(method = "set(Ljava/lang/Object;J)V", at = @At("TAIL"))
	private void afterburner$onSet(T newValue, long timeToLive, CallbackInfo ci) {
		if (afterburner$brain != null) afterburner$brain.afterburner$setBit(afterburner$bit, value != null);
	}

	@Inject(method = "clear", at = @At("TAIL"))
	private void afterburner$onClear(CallbackInfo ci) {
		if (afterburner$brain != null) afterburner$brain.afterburner$setBit(afterburner$bit, false);
	}
}
