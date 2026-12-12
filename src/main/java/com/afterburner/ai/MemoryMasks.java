package com.afterburner.ai;

import com.afterburner.Features;
import com.afterburner.mixin.ai.BehaviorEntryAccessor;
import com.afterburner.mixin.ai.GateEntryAccessor;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;

import java.lang.reflect.Method;
import java.util.Map;

public final class MemoryMasks {
	private static final ClassValue<Boolean> OVERRIDES_CHECK = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			for (Class<?> c = type; c != null && c != Behavior.class; c = c.getSuperclass()) {
				for (Method m : c.getDeclaredMethods()) {
					if (m.getName().equals("hasRequiredMemories")) return true;
				}
			}
			return false;
		}
	};

	public static final boolean ON = Features.MOB_MEMORY_MASK.enabled();

	private MemoryMasks() {
	}

	public static void of(BehaviorControl<?> behavior, MaskedBrain brain, long[] out) {
		out[0] = 0;
		out[1] = 0;
		if (behavior instanceof Behavior<?> b) {
			if (OVERRIDES_CHECK.get(b.getClass())) return;
			add(((BehaviorEntryAccessor) b).afterburner$entryCondition(), brain, out);
		} else if (behavior instanceof GateBehavior<?> g) {
			add(((GateEntryAccessor) g).afterburner$entryCondition(), brain, out);
		} else if (behavior instanceof OneShot<?> && behavior instanceof MemoryReq.Holder h) {
			MemoryReq req = h.afterburner$req();
			if (req == null) return;
			for (int i = 0; i < req.types().length; i++) {
				add(req.types()[i], req.statuses()[i], brain, out);
			}
		}
	}

	private static void add(Map<MemoryModuleType<?>, MemoryStatus> conditions, MaskedBrain brain, long[] out) {
		for (Map.Entry<MemoryModuleType<?>, MemoryStatus> e : conditions.entrySet()) {
			add(e.getKey(), e.getValue(), brain, out);
		}
	}

	private static void add(MemoryModuleType<?> type, MemoryStatus status, MaskedBrain brain, long[] out) {
		long bit = brain.afterburner$bitOf(type);
		if (bit == 0) return;
		if (status == MemoryStatus.VALUE_PRESENT) out[0] |= bit;
		else if (status == MemoryStatus.VALUE_ABSENT) out[1] |= bit;
	}
}
