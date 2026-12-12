package com.afterburner.client.mixin.perf;

import com.afterburner.client.perf.FrameBudget;
import java.util.Deque;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public class RfLightBudgetMixin {
	@Unique
	private static final FrameBudget afterburner$budget = new FrameBudget(2_500_000L, 16, 10);

	@Shadow
	@Final
	private Deque<Runnable> lightUpdateQueue;

	@Inject(method = "pollLightUpdates", at = @At("HEAD"), cancellable = true)
	private void afterburner$budgeted(CallbackInfo ci) {
		ci.cancel();
		Deque<Runnable> queue = lightUpdateQueue;
		int size = queue.size();
		int wanted = size < 1000 ? Math.max(10, size / 10) : size;
		FrameBudget budget = afterburner$budget;
		budget.begin(System.nanoTime());
		for (int i = 0; i < wanted; i++) {
			if (queue.isEmpty() || !budget.allow(System.nanoTime())) break;
			queue.poll().run();
		}
		budget.end(!queue.isEmpty() && size >= 1000);
	}
}
