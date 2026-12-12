package com.afterburner.mixin.redstone;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.redstone.EdgeSignals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Level.class)
public abstract class EdgeSignalMixin {
	@Inject(method = "updateNeighbourForOutputSignal", at = @At("HEAD"), cancellable = true)
	private void afterburner$waitForChunk(BlockPos pos, Block changedBlock, CallbackInfo ci) {
		if (!((Object) this instanceof ServerLevel level) || MixinFailures.failed(Features.EDGE_SIGNAL_DEFER)) return;
		if (!level.getServer().isSameThread()) return;
		if (EdgeSignals.deferIfWaiting(level, pos, changedBlock)) ci.cancel();
	}
}
