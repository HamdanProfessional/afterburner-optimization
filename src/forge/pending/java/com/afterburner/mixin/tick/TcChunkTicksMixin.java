package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.ChunkTickCheck;
import com.afterburner.tick.CompactTicks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.ScheduledTick;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Mixin(LevelChunkTicks.class)
public abstract class TcChunkTicksMixin<T> {
	@Shadow
	@Final
	private Queue<ScheduledTick<T>> tickQueue;
	@Shadow
	@Final
	private Set<ScheduledTick<?>> ticksPerPosition;
	@Shadow
	private @Nullable List<SavedTick<T>> pendingTicks;
	@Shadow
	private @Nullable BiConsumer<LevelChunkTicks<T>, ScheduledTick<T>> onTickAdded;

	@Unique
	private final CompactTicks<T> afterburner$store = new CompactTicks<>();
	@Unique
	private @Nullable ScheduledTick<T> afterburner$polled;

	@Unique
	private static boolean afterburner$off() {
		return MixinFailures.failed(Features.COMPACT_CHUNK_TICKS);
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapOperation(method = "<init>(Ljava/util/List;)V", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"))
	private boolean afterburner$pendingKey(Set set, Object probe, Operation<Boolean> original) {
		if (afterburner$off()) return original.call(set, probe);
		ScheduledTick<T> tick = (ScheduledTick<T>) probe;
		boolean ours = afterburner$store.addKey(tick.pos(), tick.type());
		if (!ChunkTickCheck.CHECK) return ours;
		boolean vanilla = original.call(set, probe);
		ChunkTickCheck.compared(vanilla == ours, "pending key", vanilla, ours);
		return vanilla;
	}

	@SuppressWarnings({"rawtypes", "unchecked"})
	@WrapOperation(method = "schedule", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z"))
	private boolean afterburner$scheduleKey(Set set, Object tick, Operation<Boolean> original) {
		if (afterburner$off()) return original.call(set, tick);
		ScheduledTick<T> t = (ScheduledTick<T>) tick;
		boolean ours = afterburner$store.addKey(t.pos(), t.type());
		if (!ChunkTickCheck.CHECK) return ours;
		boolean vanilla = original.call(set, tick);
		ChunkTickCheck.compared(vanilla == ours, "schedule dedup", vanilla, ours);
		return vanilla;
	}

	@Inject(method = "scheduleUnchecked", at = @At("HEAD"), cancellable = true)
	private void afterburner$offer(ScheduledTick<T> tick, CallbackInfo ci) {
		if (afterburner$off()) return;
		afterburner$store.offer(tick);
		if (ChunkTickCheck.CHECK) return;
		BiConsumer<LevelChunkTicks<T>, ScheduledTick<T>> added = onTickAdded;
		if (added != null) added.accept((LevelChunkTicks<T>) (Object) this, tick);
		ci.cancel();
	}

	@Inject(method = "peek", at = @At("HEAD"), cancellable = true)
	private void afterburner$peek(CallbackInfoReturnable<ScheduledTick<T>> cir) {
		if (ChunkTickCheck.CHECK || afterburner$off()) return;
		cir.setReturnValue(afterburner$store.peek());
	}

	@Inject(method = "peek", at = @At("RETURN"))
	private void afterburner$peeked(CallbackInfoReturnable<ScheduledTick<T>> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		ScheduledTick<T> ours = afterburner$store.peek();
		ChunkTickCheck.compared(ours == cir.getReturnValue(), "peek", cir.getReturnValue(), ours);
	}

	@Inject(method = "poll", at = @At("HEAD"), cancellable = true)
	private void afterburner$poll(CallbackInfoReturnable<ScheduledTick<T>> cir) {
		if (afterburner$off()) return;
		ScheduledTick<T> ours = afterburner$store.poll();
		if (ChunkTickCheck.CHECK) afterburner$polled = ours;
		else cir.setReturnValue(ours);
	}

	@Inject(method = "poll", at = @At("RETURN"))
	private void afterburner$polledCheck(CallbackInfoReturnable<ScheduledTick<T>> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		ChunkTickCheck.drained();
		ChunkTickCheck.compared(afterburner$polled == cir.getReturnValue(), "poll", cir.getReturnValue(), afterburner$polled);
		ChunkTickCheck.compared(afterburner$store.keys() == ticksPerPosition.size(), "key count after poll", ticksPerPosition.size(), afterburner$store.keys());
		afterburner$polled = null;
	}

	@Inject(method = "hasScheduledTick", at = @At("HEAD"), cancellable = true)
	private void afterburner$has(BlockPos pos, T type, CallbackInfoReturnable<Boolean> cir) {
		if (ChunkTickCheck.CHECK || afterburner$off()) return;
		cir.setReturnValue(afterburner$store.has(pos, type));
	}

	@Inject(method = "hasScheduledTick", at = @At("RETURN"))
	private void afterburner$hasCheck(BlockPos pos, T type, CallbackInfoReturnable<Boolean> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		boolean ours = afterburner$store.has(pos, type);
		ChunkTickCheck.compared(ours == cir.getReturnValue(), "hasScheduledTick", cir.getReturnValue(), ours);
	}

	@Inject(method = "removeIf", at = @At("HEAD"), cancellable = true)
	private void afterburner$removeIf(Predicate<ScheduledTick<T>> test, CallbackInfo ci) {
		if (afterburner$off()) return;
		afterburner$store.removeIf(test);
		if (!ChunkTickCheck.CHECK) ci.cancel();
	}

	@Inject(method = "removeIf", at = @At("RETURN"))
	private void afterburner$removedCheck(Predicate<ScheduledTick<T>> test, CallbackInfo ci) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		afterburner$compareAll("removeIf");
	}

	@Inject(method = "getAll", at = @At("HEAD"), cancellable = true)
	private void afterburner$all(CallbackInfoReturnable<Stream<ScheduledTick<T>>> cir) {
		if (ChunkTickCheck.CHECK || afterburner$off()) return;
		cir.setReturnValue(afterburner$store.stream());
	}

	@Inject(method = "getAll", at = @At("RETURN"))
	private void afterburner$allCheck(CallbackInfoReturnable<Stream<ScheduledTick<T>>> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		afterburner$compareAll("getAll");
	}

	@Inject(method = "count", at = @At("HEAD"), cancellable = true)
	private void afterburner$count(CallbackInfoReturnable<Integer> cir) {
		if (ChunkTickCheck.CHECK || afterburner$off()) return;
		cir.setReturnValue(afterburner$store.size() + (pendingTicks != null ? pendingTicks.size() : 0));
	}

	@Inject(method = "count", at = @At("RETURN"))
	private void afterburner$countCheck(CallbackInfoReturnable<Integer> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		int ours = afterburner$store.size() + (pendingTicks != null ? pendingTicks.size() : 0);
		ChunkTickCheck.compared(ours == cir.getReturnValue(), "count", cir.getReturnValue(), ours);
	}

	@Inject(method = "pack", at = @At("HEAD"), cancellable = true)
	private void afterburner$pack(long currentTick, CallbackInfoReturnable<List<SavedTick<T>>> cir) {
		if (ChunkTickCheck.CHECK || afterburner$off()) return;
		cir.setReturnValue(afterburner$store.pack(pendingTicks, currentTick));
	}

	@Inject(method = "pack", at = @At("RETURN"))
	private void afterburner$packCheck(long currentTick, CallbackInfoReturnable<List<SavedTick<T>>> cir) {
		if (!ChunkTickCheck.CHECK || afterburner$off()) return;
		List<SavedTick<T>> ours = afterburner$store.pack(pendingTicks, currentTick);
		ChunkTickCheck.saved();
		ChunkTickCheck.compared(ours.equals(cir.getReturnValue()), "saved list", cir.getReturnValue().size(), ours.size());
	}

	@Unique
	private void afterburner$compareAll(String what) {
		List<ScheduledTick<T>> vanilla = new ArrayList<>(tickQueue);
		List<ScheduledTick<T>> ours = afterburner$store.stream().collect(Collectors.toList());
		boolean same = vanilla.size() == ours.size() && afterburner$store.keys() == ticksPerPosition.size();
		for (int i = 0; same && i < vanilla.size(); i++) same = vanilla.get(i) == ours.get(i);
		ChunkTickCheck.compared(same, what + " contents", vanilla.size() + "/" + ticksPerPosition.size(), ours.size() + "/" + afterburner$store.keys());
	}
}
