package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.TickerCleanup;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Mixin(Level.class)
public abstract class TickerCleanupMixin {
	@Unique
	private @Nullable TickerCleanup<TickingBlockEntity> afterburner$walk;

	@WrapOperation(method = "tickBlockEntities", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"))
	private Iterator<TickingBlockEntity> afterburner$cleanupWalk(List<TickingBlockEntity> tickers, Operation<Iterator<TickingBlockEntity>> original) {
		TickerCleanup<TickingBlockEntity> previous = afterburner$walk;
		afterburner$walk = null;
		if (previous != null && !previous.done()) previous.abandon();
		if (MixinFailures.failed(Features.TICKER_CLEANUP) || !(tickers instanceof ArrayList<TickingBlockEntity> list)) return original.call(tickers);
		TickerCleanup<TickingBlockEntity> walk = new TickerCleanup<>(list);
		afterburner$walk = walk;
		return walk;
	}
}
