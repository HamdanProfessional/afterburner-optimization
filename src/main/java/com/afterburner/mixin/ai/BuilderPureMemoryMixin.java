package com.afterburner.mixin.ai;

import com.afterburner.ai.MemoryReq;
import net.minecraft.world.entity.ai.behavior.declarative.MemoryCondition;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder$PureMemory")
public abstract class BuilderPureMemoryMixin {
	@Inject(method = "<init>(Lnet/minecraft/world/entity/ai/behavior/declarative/MemoryCondition;)V", at = @At("TAIL"))
	private void afterburner$noteCondition(MemoryCondition<?, ?> condition, CallbackInfo ci) {
		((MemoryReq.Holder) this).afterburner$setReq(new MemoryReq(
				new MemoryModuleType<?>[]{condition.memory()}, new MemoryStatus[]{condition.condition()}, false));
	}
}
