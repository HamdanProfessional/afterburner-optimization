package com.afterburner.ai;

import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

public record MemoryReq(MemoryModuleType<?>[] types, MemoryStatus[] statuses, boolean closed) {
	public interface Holder {
		MemoryReq afterburner$req();

		void afterburner$setReq(MemoryReq req);
	}
}
