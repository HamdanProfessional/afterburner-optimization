package com.afterburner.mixin.ai;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.ai.PathDanger;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WalkNodeEvaluator.class)
public abstract class PathNeighboursMixin {
	@Inject(method = "checkNeighbourBlocks", at = @At("HEAD"), cancellable = true)
	private static void afterburner$nothingNear(PathfindingContext context, int x, int y, int z, PathType blockPathType,
			CallbackInfoReturnable<PathType> cir) {
		if (MixinFailures.failed(Features.FAST_PATHFINDING)) return;
		if (!PathDanger.mayBeNear(context, x, y, z)) cir.setReturnValue(blockPathType);
	}
}
