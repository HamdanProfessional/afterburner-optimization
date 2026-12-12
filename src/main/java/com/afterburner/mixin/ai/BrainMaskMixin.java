package com.afterburner.mixin.ai;

import com.afterburner.ai.MaskedBrain;
import com.afterburner.ai.MaskedSlot;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemorySlot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(Brain.class)
public abstract class BrainMaskMixin implements MaskedBrain {
	@Shadow
	@Final
	private Map<MemoryModuleType<?>, MemorySlot<?>> memories;

	@Unique
	private long afterburner$present;
	@Unique
	private int afterburner$bits;

	@Inject(method = "registerMemory", at = @At("TAIL"))
	private void afterburner$onRegister(MemoryModuleType<?> type, CallbackInfo ci) {
		MaskedSlot slot = (MaskedSlot) (Object) memories.get(type);
		if (slot == null || slot.afterburner$bit() != 0 || afterburner$bits >= 64) return;
		slot.afterburner$attach(this, 1L << afterburner$bits++);
	}

	@Override
	public long afterburner$present() {
		return afterburner$present;
	}

	@Override
	public void afterburner$setBit(long bit, boolean present) {
		afterburner$present = present ? afterburner$present | bit : afterburner$present & ~bit;
	}

	@Override
	public long afterburner$bitOf(MemoryModuleType<?> type) {
		MemorySlot<?> slot = memories.get(type);
		return slot == null ? 0 : ((MaskedSlot) (Object) slot).afterburner$bit();
	}

	@Override
	public String afterburner$verify() {
		for (Map.Entry<MemoryModuleType<?>, MemorySlot<?>> e : memories.entrySet()) {
			MaskedSlot slot = (MaskedSlot) (Object) e.getValue();
			long bit = slot.afterburner$bit();
			if (bit != 0 && ((afterburner$present & bit) != 0) != slot.afterburner$has()) {
				return e.getKey() + " has " + slot.afterburner$has() + " but the mask says " + ((afterburner$present & bit) != 0);
			}
		}
		return null;
	}
}
