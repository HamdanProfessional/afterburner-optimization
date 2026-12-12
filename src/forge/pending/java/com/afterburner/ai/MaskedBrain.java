package com.afterburner.ai;

import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public interface MaskedBrain {
	long afterburner$present();

	void afterburner$setBit(long bit, boolean present);

	long afterburner$bitOf(MemoryModuleType<?> type);

	String afterburner$verify();
}
