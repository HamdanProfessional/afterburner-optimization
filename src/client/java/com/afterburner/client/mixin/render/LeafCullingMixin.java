package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LeafCulling;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public class LeafCullingMixin {
	@ModifyReturnValue(method = "shouldRenderFace", at = @At("RETURN"))
	private static boolean afterburner$cullLeaves(boolean render, BlockState state, BlockGetter level, BlockPos pos, Direction direction,
			BlockPos neighborPos) {
		if (MixinFailures.failed(Features.LEAF_CULLING)) return render;
		if (!render || !(state.getBlock() instanceof LeavesBlock)) return render;
		return LeafCulling.render(level, state, level.getBlockState(neighborPos), neighborPos.relative(direction));
	}
}
