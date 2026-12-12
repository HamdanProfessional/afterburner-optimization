package com.afterburner.mixin.tick;

import com.afterburner.Features;
import com.afterburner.MixinFailures;
import com.afterburner.tick.ChunkTickCheck;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class TcPrecipitationMixin {
	@Inject(method = "tickPrecipitation", at = @At("HEAD"), cancellable = true)
	private void afterburner$skipDry(BlockPos pos, CallbackInfo ci) {
		if (MixinFailures.failed(Features.FAST_PRECIPITATION)) return;
		ServerLevel level = (ServerLevel) (Object) this;
		if (level.isRaining()) return;
		BlockPos below = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos).below();
		if (level.getFluidState(below).getType() == Fluids.WATER) return;
		if (ChunkTickCheck.CHECK) {
			BlockPos top = below.above();
			ChunkTickCheck.precipitation(level.getBiome(top).value().shouldFreeze(level, below));
		}
		ci.cancel();
	}
}
