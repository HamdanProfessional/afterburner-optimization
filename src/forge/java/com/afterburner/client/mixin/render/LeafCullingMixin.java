package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LeafCulling;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModelBlockRenderer.class)
public class LeafCullingMixin {
	@Shadow
	@Final
	private boolean cull;
	@Unique
	private final BlockPos.MutableBlockPos afterburner$beyond = new BlockPos.MutableBlockPos();

	@ModifyReturnValue(method = "shouldRenderFace(Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)Z", at = @At("RETURN"))
	private boolean afterburner$cullLeaves(boolean render, BlockAndTintGetter level, BlockPos pos, BlockState state, Direction direction, BlockPos neighborPos) {
		if (MixinFailures.failed(Features.LEAF_CULLING)) return render;
		if (!render || !this.cull || !(state.getBlock() instanceof LeavesBlock)) return render;
		return LeafCulling.render(level, state, level.getBlockState(neighborPos), this.afterburner$beyond.setWithOffset(neighborPos, direction));
	}
}
