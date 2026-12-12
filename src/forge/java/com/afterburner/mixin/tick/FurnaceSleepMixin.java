package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceSleepMixin implements SleepingBlockEntity {
	@Shadow
	protected NonNullList<ItemStack> items;
	@Shadow
	private int litTimeRemaining;
	@Shadow
	private int cookingTimer;

	@Inject(method = "serverTick", at = @At("TAIL"))
	private static void afterburner$sleep(ServerLevel level, BlockPos pos, BlockState state, AbstractFurnaceBlockEntity entity, CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		SleepingBlockEntity sleeper = (SleepingBlockEntity) entity;
		if (sleeper.afterburner$stillIdle() && SleepingBlockEntity.sleeps(entity)) sleeper.afterburner$setAsleep(true);
	}

	@Override
	public boolean afterburner$stillIdle() {
		return this.litTimeRemaining <= 0 && this.cookingTimer <= 0 && (this.items.get(0).isEmpty() || this.items.get(1).isEmpty());
	}

	@Inject(method = {"setItem", "setItems"}, at = @At("HEAD"))
	private void afterburner$wake(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		this.afterburner$setAsleep(false);
	}
}
