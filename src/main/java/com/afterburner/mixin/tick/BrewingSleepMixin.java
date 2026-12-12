package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.level.Level;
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
	private static boolean isBrewable(PotionBrewing brewing, NonNullList<ItemStack> items) {
		throw new AssertionError();
	}

	@Shadow
	protected abstract boolean[] getPotionBits();

	@Inject(method = "serverTick", at = @At("TAIL"))
	private static void afterburner$sleep(Level level, BlockPos pos, BlockState state, BrewingStandBlockEntity entity, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		SleepingBlockEntity sleeper = (SleepingBlockEntity) entity;
		if (sleeper.afterburner$stillIdle() && SleepingBlockEntity.sleeps(entity)) sleeper.afterburner$setAsleep(true);
	}

	@Override
	public boolean afterburner$stillIdle() {
		if (!(((BlockEntity) (Object) this).getLevel() instanceof ServerLevel level) || this.brewTime > 0) return false;
		if (this.fuel <= 0 && this.items.get(4).is(ItemTags.BREWING_FUEL)) return false;
		if (this.fuel > 0 && isBrewable(level.potionBrewing(), this.items)) return false;
		return Arrays.equals(getPotionBits(), this.lastPotionCount);
	}

	@Inject(method = "setItems", at = @At("HEAD"))
	private void afterburner$wake(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		this.afterburner$setAsleep(false);
	}
}
