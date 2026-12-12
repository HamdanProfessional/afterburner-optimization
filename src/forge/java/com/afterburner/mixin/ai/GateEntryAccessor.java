package com.afterburner.mixin.ai;

import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(GateBehavior.class)
public interface GateEntryAccessor {
	@Accessor("entryCondition")
	Map<MemoryModuleType<?>, MemoryStatus> afterburner$entryCondition();
}
