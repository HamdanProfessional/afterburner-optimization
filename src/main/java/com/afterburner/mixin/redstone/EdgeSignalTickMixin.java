package com.afterburner.mixin.redstone;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.redstone.EdgeSignals;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class EdgeSignalTickMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void afterburner$runKept(BooleanSupplier haveTime, CallbackInfo ci) {
		if (MixinFailures.failed(Features.EDGE_SIGNAL_DEFER)) return;
		EdgeSignals.tick((ServerLevel) (Object) this);
	}

	@Inject(method = "close", at = @At("HEAD"))
	private void afterburner$forget(CallbackInfo ci) {
		EdgeSignals.forget((ServerLevel) (Object) this);
	}
}
