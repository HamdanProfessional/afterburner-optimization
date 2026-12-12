package com.afterburner.mixin.entity;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.FarMobs;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Mob.class)
public abstract class FarMobGoalsMixin implements FarMobs.Throttled {
	@Unique
	private int afterburner$interval;

	@Override
	public int afterburner$interval() {
		return afterburner$interval;
	}

	@Override
	public void afterburner$setInterval(int interval) {
		afterburner$interval = interval;
	}

	@WrapOperation(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tick()V"))
	private void afterburner$pickLessOften(GoalSelector selector, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAR_MOB_AI)) { original.call(selector); return; }
		if (!FarMobs.skip((Mob) (Object) this)) original.call(selector);
	}

	@WrapOperation(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;tickRunningGoals(Z)V"))
	private void afterburner$runLessOften(GoalSelector selector, boolean forceTickAllRunningGoals, Operation<Void> original) {
		if (MixinFailures.failed(Features.FAR_MOB_AI)) { original.call(selector, forceTickAllRunningGoals); return; }
		if (!FarMobs.skip((Mob) (Object) this)) original.call(selector, forceTickAllRunningGoals);
	}
}
