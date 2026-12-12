package com.afterburner.mixin.tick;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.tick.SleepingHoppers;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BlockEntity.class)
public abstract class HopperWatchMixin implements SleepingHoppers.Watched {
	@Unique
	private @Nullable List<HopperBlockEntity> afterburner$watchers;

	@Override
	public @Nullable List<HopperBlockEntity> afterburner$watchers() {
		return this.afterburner$watchers;
	}

	@Override
	public void afterburner$watchers(@Nullable List<HopperBlockEntity> watchers) {
		this.afterburner$watchers = watchers;
	}

	@Inject(method = {"setChanged()V", "setBlockState", "loadWithComponents", "loadCustomOnly", "applyComponents"}, at = @At("HEAD"))
	private void afterburner$changed(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.changed((BlockEntity) (Object) this);
	}

	@Inject(method = "setRemoved", at = @At("HEAD"))
	private void afterburner$removed(CallbackInfo ci) {
		if (MixinFailures.failed(Features.IDLE_HOPPERS)) return;
		SleepingHoppers.removed((BlockEntity) (Object) this);
	}
}
