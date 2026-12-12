package com.afterburner.mixin.ai;

import com.afterburner.ai.AiCheck;
import com.afterburner.ai.MaskedBrain;
import com.afterburner.ai.MemoryMasks;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.schedule.Activity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mixin(Brain.class)
public abstract class BrainMixin<E extends LivingEntity> {
	@Shadow
	@Final
	private Map<Integer, Map<Activity, Set<BehaviorControl<? super E>>>> availableBehaviorsByPriority;
	@Shadow
	@Final
	private Set<Activity> activeActivities;

	@Unique
	private Activity @Nullable [] afterburner$activities;
	@Unique
	private BehaviorControl<? super E>[][] afterburner$behaviors;
	@Unique
	private long[][] afterburner$must;
	@Unique
	private long[][] afterburner$mustNot;

	@Inject(method = {"addActivity", "removeAllBehaviors"}, at = @At("HEAD"))
	private void afterburner$onBehaviorsChanged(CallbackInfo ci) {
		afterburner$activities = null;
	}

	@Unique
	@SuppressWarnings("unchecked")
	private Activity[] afterburner$entries() {
		Activity[] activities = afterburner$activities;
		if (activities != null) return activities;
		List<Activity> keys = new ArrayList<>();
		List<BehaviorControl<? super E>[]> values = new ArrayList<>();
		for (Map<Activity, Set<BehaviorControl<? super E>>> byActivity : availableBehaviorsByPriority.values()) {
			for (Map.Entry<Activity, Set<BehaviorControl<? super E>>> entry : byActivity.entrySet()) {
				keys.add(entry.getKey());
				values.add(entry.getValue().toArray(BehaviorControl[]::new));
			}
		}
		afterburner$behaviors = values.toArray(BehaviorControl[][]::new);
		afterburner$must = null;
		afterburner$mustNot = null;
		if (MemoryMasks.ON && this instanceof MaskedBrain brain) {
			long[][] must = new long[afterburner$behaviors.length][], mustNot = new long[afterburner$behaviors.length][];
			long[] pair = new long[2];
			for (int i = 0; i < must.length; i++) {
				BehaviorControl<? super E>[] row = afterburner$behaviors[i];
				must[i] = new long[row.length];
				mustNot[i] = new long[row.length];
				for (int j = 0; j < row.length; j++) {
					MemoryMasks.of(row[j], brain, pair);
					must[i][j] = pair[0];
					mustNot[i][j] = pair[1];
				}
			}
			afterburner$must = must;
			afterburner$mustNot = mustNot;
		}
		return afterburner$activities = keys.toArray(Activity[]::new);
	}

	@Overwrite
	private void startEachNonRunningBehavior(ServerLevel level, E body) {
		long began = AiCheck.TIMING ? System.nanoTime() : 0;
		long time = level.getGameTime();
		Activity[] activities = afterburner$entries();
		BehaviorControl<? super E>[][] behaviors = afterburner$behaviors;
		long[][] must = afterburner$must, mustNot = afterburner$mustNot;
		MaskedBrain masked = must == null ? null : (MaskedBrain) this;
		if (AiCheck.ENABLED && masked != null) {
			String wrong = masked.afterburner$verify();
			AiCheck.result("memoryBits", wrong == null, wrong);
		}
		for (int i = 0; i < activities.length; i++) {
			if (activeActivities.contains(activities[i])) {
				BehaviorControl<? super E>[] row = behaviors[i];
				for (int j = 0; j < row.length; j++) {
					BehaviorControl<? super E> behavior = row[j];
					if (behavior.getStatus() != Behavior.Status.STOPPED) continue;
					if (masked != null) {
						long present = masked.afterburner$present();
						long need = must[i][j];
						if ((present & need) != need || (present & mustNot[i][j]) != 0) {
							if (AiCheck.ENABLED) {
								boolean started = behavior.tryStart(level, body, time);
								AiCheck.masked(!started, behavior);
							}
							continue;
						}
					}
					behavior.tryStart(level, body, time);
				}
			}
		}
		if (AiCheck.TIMING) AiCheck.time(System.nanoTime() - began);
	}

	@Overwrite
	@Deprecated
	public List<BehaviorControl<? super E>> getRunningBehaviors() {
		List<BehaviorControl<? super E>> running = new ObjectArrayList<>();
		afterburner$entries();
		for (BehaviorControl<? super E>[] behaviors : afterburner$behaviors) {
			for (BehaviorControl<? super E> behavior : behaviors) {
				if (behavior.getStatus() == Behavior.Status.RUNNING) running.add(behavior);
			}
		}
		if (AiCheck.ENABLED) afterburner$check();
		return running;
	}

	@Unique
	private void afterburner$check() {
		List<Object> expected = new ArrayList<>(), found = new ArrayList<>();
		for (Map<Activity, Set<BehaviorControl<? super E>>> byActivity : availableBehaviorsByPriority.values()) {
			for (Map.Entry<Activity, Set<BehaviorControl<? super E>>> entry : byActivity.entrySet()) {
				expected.add(entry.getKey());
				expected.addAll(entry.getValue());
			}
		}
		Activity[] activities = afterburner$entries();
		for (int i = 0; i < activities.length; i++) {
			found.add(activities[i]);
			found.addAll(List.of(afterburner$behaviors[i]));
		}
		AiCheck.result("brain", expected.equals(found), "vanilla " + expected.size() + " entries, got " + found.size());
	}
}
