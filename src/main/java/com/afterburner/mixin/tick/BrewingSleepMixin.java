package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;

@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingSleepMixin implements SleepingBlockEntity {
	@Shadow
	private NonNullList<ItemStack> items;
	@Shadow
	private int brewTime;
	@Shadow
	private int fuel;
	@Shadow
	private boolean[] lastPotionCount;

	@Shadow
	private static boolean isBrewable(ServerLevel serverLevel, BrewingStandBlockEntity entity) {
		throw new AssertionError();
	}

	@Shadow
	protected abstract boolean[] getPotionBits();

	@Inject(method = "serverTick", at = @At("TAIL"))
	private static void afterburner$sleep(ServerLevel level, BlockPos pos, BlockState state, BrewingStandBlockEntity entity, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		SleepingBlockEntity sleeper = (SleepingBlockEntity) entity;
		if (sleeper.afterburner$stillIdle() && SleepingBlockEntity.sleeps(entity)) sleeper.afterburner$setAsleep(true);
	}

	@Override
	public boolean afterburner$stillIdle() {
		if (!(((BlockEntity) (Object) this).getLevel() instanceof ServerLevel level) || this.brewTime > 0) return false;
		if (this.fuel <= 0 && this.items.get(4).get(DataComponents.BREWING_FUEL) != null) return false;
		if (this.fuel > 0 && isBrewable(level, (BrewingStandBlockEntity) (Object) this)) return false;
		return Arrays.equals(getPotionBits(), this.lastPotionCount);
	}

	@Inject(method = "setItems", at = @At("HEAD"))
	private void afterburner$wake(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		this.afterburner$setAsleep(false);
	}
}
