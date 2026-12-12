package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import com.afterburner.tick.SleepingHoppers;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

@Mixin(HopperBlockEntity.class)
public abstract class HopperSleepMixin implements SleepingHoppers.Sleeper {
	@Unique
	private int afterburner$hopperAsleepSince;
	@Unique
	private int afterburner$skipped;
	@Unique
	private boolean afterburner$moving;
	@Unique
	private boolean afterburner$touched;
	@Unique
	private @Nullable BlockEntity afterburner$front;
	@Unique
	private @Nullable BlockEntity afterburner$above;
	@Unique
	private @Nullable List<BlockEntity> afterburner$watching;

	@Shadow
	private boolean inventoryFull() {
		throw new AssertionError();
	}

	@Override
	public boolean afterburner$moving() {
		return this.afterburner$moving;
	}

	@Override
	public void afterburner$wake() {
		this.afterburner$hopperAsleepSince = 0;
		if (this.afterburner$moving) this.afterburner$touched = true;
	}

	@Override
	public void afterburner$saw(boolean above, BlockEntity entity) {
		if (!this.afterburner$moving) return;
		if (above) this.afterburner$above = entity;
		else this.afterburner$front = entity;
	}

	@Override
	public void afterburner$forget() {
		List<BlockEntity> watching = this.afterburner$watching;
		if (watching == null) return;
		this.afterburner$watching = null;
		for (int i = 0; i < watching.size(); i++) {
			SleepingHoppers.unwatch(watching.get(i), (HopperBlockEntity) (Object) this);
		}
	}

	@Inject(method = "setItem", at = @At("HEAD"))
	private void afterburner$itemSet(int slot, ItemStack stack, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.itemsChanged((BlockEntity) (Object) this);
	}

	@Inject(method = "removeItem", at = @At("HEAD"))
	private void afterburner$itemRemoved(int slot, int count, CallbackInfoReturnable<ItemStack> cir) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.itemsChanged((BlockEntity) (Object) this);
	}

	@WrapOperation(method = "pushItemsTick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;tryMoveItems(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/HopperBlockEntity;Ljava/util/function/BooleanSupplier;)Z"))
	private static boolean afterburner$sleepWhenIdle(Level level, BlockPos pos, BlockState state, HopperBlockEntity entity, BooleanSupplier action,
			Operation<Boolean> original) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return original.call(level, pos, state, entity, action);
		HopperSleepMixin self = (HopperSleepMixin) (Object) entity;
		boolean asleep = self.afterburner$hopperAsleepSince == SleepingBlockEntity.EPOCH.get();
		if (asleep && !SleepingBlockEntity.CHECK) {
			if (++self.afterburner$skipped < SleepingHoppers.HEARTBEAT_TRIES) return false;
			asleep = false;
		}
		self.afterburner$skipped = pos.hashCode() & 7;
		self.afterburner$hopperAsleepSince = 0;
		self.afterburner$touched = false;
		self.afterburner$moving = true;
		boolean moved;
		try {
			moved = original.call(level, pos, state, entity, action);
		} finally {
			self.afterburner$moving = false;
		}
		if (asleep && moved) SleepingHoppers.wrong(entity);
		if (!moved && !self.afterburner$touched) self.afterburner$trySleep(level, state);
		self.afterburner$front = null;
		self.afterburner$above = null;
		return moved;
	}

	@WrapOperation(method = "tryMoveItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/entity/HopperBlockEntity;setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
	private static void afterburner$moved(Level level, BlockPos pos, BlockState state, Operation<Void> original, @Local(argsOnly = true) HopperBlockEntity entity) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) { original.call(level, pos, state); return; }
		SleepingHoppers.changed(entity);
		original.call(level, pos, state);
	}

	@WrapMethod(method = "getAttachedContainer")
	private static @Nullable Container afterburner$sawFront(Level level, BlockPos blockPos, HopperBlockEntity self, Operation<Container> original) {
		Container container = original.call(level, blockPos, self);
		if (!MixinFailures.failed(Features.IDLE_HOPPERS)) SleepingHoppers.saw(self, false, container);
		return container;
	}

	@WrapMethod(method = "getSourceContainer")
	private static @Nullable Container afterburner$sawAbove(Level level, Hopper hopper, BlockPos pos, BlockState state, Operation<Container> original) {
		Container container = original.call(level, hopper, pos, state);
		if (!MixinFailures.failed(Features.IDLE_HOPPERS)) SleepingHoppers.saw(hopper, true, container);
		return container;
	}

	@Unique
	private void afterburner$trySleep(Level level, BlockState state) {
		BlockEntity front = this.afterburner$front;
		BlockEntity above = this.afterburner$above;
		if (state.getValue(HopperBlock.ENABLED)) {
			if (front == null && !((HopperBlockEntity) (Object) this).isEmpty()) return;
			if (above == null && !this.inventoryFull()) return;
		} else {
			front = above = null;
		}
		this.afterburner$forget();
		List<BlockEntity> watching = new ArrayList<>(2);
		if (front != null) this.afterburner$watch(level, front, watching);
		if (above != null) this.afterburner$watch(level, above, watching);
		if (!watching.isEmpty()) this.afterburner$watching = watching;
		this.afterburner$hopperAsleepSince = SleepingBlockEntity.EPOCH.get();
	}

	@Unique
	private void afterburner$watch(Level level, BlockEntity entity, List<BlockEntity> watching) {
		HopperBlockEntity self = (HopperBlockEntity) (Object) this;
		SleepingHoppers.watch(entity, self);
		watching.add(entity);
		BlockState state = entity.getBlockState();
		if (entity instanceof ChestBlockEntity && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockEntity other = level.getBlockEntity(entity.getBlockPos().relative(ChestBlock.getConnectedDirection(state)));
			if (other instanceof ChestBlockEntity) {
				SleepingHoppers.watch(other, self);
				watching.add(other);
			}
		}
	}
}
