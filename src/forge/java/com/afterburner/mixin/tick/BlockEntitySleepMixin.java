package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
public class BlockEntitySleepMixin implements SleepingBlockEntity {
	@Unique
	private int afterburner$asleepSince;

	@Override
	public boolean afterburner$asleep() {
		return this.afterburner$asleepSince == SleepingBlockEntity.EPOCH.get();
	}

	@Override
	public void afterburner$setAsleep(boolean asleep) {
		this.afterburner$asleepSince = asleep ? SleepingBlockEntity.EPOCH.get() : 0;
	}

	@Override
	public boolean afterburner$stillIdle() {
		return true;
	}

	@Inject(method = {"setChanged()V", "setBlockState", "loadWithComponents", "loadCustomOnly", "applyComponents"}, at = @At("HEAD"))
	private void afterburner$wake(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_BLOCK_ENTITIES)) return;
		this.afterburner$asleepSince = 0;
	}
}
