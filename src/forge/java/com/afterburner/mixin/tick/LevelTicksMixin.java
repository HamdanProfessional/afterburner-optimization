package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.ParkedTicks;
import com.afterburner.tick.TickParking;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Queue;
import java.util.function.LongPredicate;

@Mixin(LevelTicks.class)
public abstract class LevelTicksMixin<T> implements ParkedTicks {
	@Shadow
	@Final
	private LongPredicate tickCheck;
	@Shadow
	@Final
	private Long2ObjectMap<LevelChunkTicks<T>> allContainers;
	@Shadow
	@Final
	private Long2LongMap nextTickForContainer;
	@Shadow
	@Final
	private Queue<LevelChunkTicks<T>> containersToTick;

	@Unique
	private boolean afterburner$attached;
	@Unique
	private final LongOpenHashSet afterburner$parked = new LongOpenHashSet();
	@Unique
	private final LongArrayList afterburner$toPark = new LongArrayList();

	@Override
	public void afterburner$attach() {
		afterburner$attached = true;
	}

	@Override
	public int afterburner$parked() {
		return afterburner$parked.size();
	}

	@Override
	public void afterburner$wake(long chunk) {
		if (afterburner$parked.isEmpty() || !afterburner$parked.remove(chunk)) return;
		TickParking.woken++;
		LevelChunkTicks<T> container = allContainers.get(chunk);
		ScheduledTick<T> next = container != null ? container.peek() : null;
		if (next != null && !nextTickForContainer.containsKey(chunk)) nextTickForContainer.put(chunk, next.triggerTick());
	}

	@WrapOperation(method = "sortContainersToTick", at = @At(value = "INVOKE", target = "Ljava/util/function/LongPredicate;test(J)Z"))
	private boolean afterburner$park(LongPredicate check, long chunk, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.PARKED_TICKS)) return original.call(check, chunk);
		boolean runs = original.call(check, chunk);
		if (afterburner$attached) {
			if (!runs) afterburner$toPark.add(chunk);
			else if (!afterburner$parked.isEmpty()) afterburner$parked.remove(chunk);
		}
		return runs;
	}

	@Inject(method = "sortContainersToTick", at = @At("TAIL"))
	private void afterburner$setAside(long currentTick, CallbackInfo ci) {
		if (MixinFailures.failed(Features.PARKED_TICKS)) return;
		if (TickParking.CHECK && !afterburner$parked.isEmpty()) afterburner$check(currentTick);
		LongArrayList found = afterburner$toPark;
		for (int i = 0, n = found.size(); i < n; i++) {
			long chunk = found.getLong(i);
			nextTickForContainer.remove(chunk);
			if (afterburner$parked.add(chunk)) TickParking.parked++;
		}
		found.clear();
	}

	@Unique
	private void afterburner$check(long currentTick) {
		for (LongIterator it = afterburner$parked.iterator(); it.hasNext(); ) {
			long chunk = it.nextLong();
			if (nextTickForContainer.containsKey(chunk)) continue;
			LevelChunkTicks<T> container = allContainers.get(chunk);
			ScheduledTick<T> next = container != null ? container.peek() : null;
			if (next == null || next.triggerTick() > currentTick) continue;
			boolean runs = tickCheck.test(chunk);
			TickParking.checked(chunk, runs);
			if (runs) {
				it.remove();
				containersToTick.add(container);
			}
		}
	}

	@Inject(method = "addContainer", at = @At("HEAD"))
	private void afterburner$added(ChunkPos pos, LevelChunkTicks<T> container, CallbackInfo ci) {
		if (MixinFailures.failed(Features.PARKED_TICKS)) return;
		if (!afterburner$parked.isEmpty()) afterburner$parked.remove(pos.toLong());
	}

	@Inject(method = "removeContainer", at = @At("HEAD"))
	private void afterburner$removed(ChunkPos pos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.PARKED_TICKS)) return;
		if (!afterburner$parked.isEmpty()) afterburner$parked.remove(pos.toLong());
	}
}
