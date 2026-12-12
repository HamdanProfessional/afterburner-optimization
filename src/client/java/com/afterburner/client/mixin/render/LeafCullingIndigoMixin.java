package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LeafCulling;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.AltModelBlockRendererImpl")
public class LeafCullingIndigoMixin {
	@Shadow
	private BlockAndTintGetter level;
	@Shadow
	private BlockPos pos;
	@Unique
	private final BlockPos.MutableBlockPos afterburner$beyond = new BlockPos.MutableBlockPos();

	@ModifyExpressionValue(method = "shouldCullFace", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"))
	private boolean afterburner$cullLeaves(boolean render, Direction direction) {
		if (!render || MixinFailures.failed(Features.LEAF_CULLING)) return render;
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof LeavesBlock)) return render;
		BlockPos.MutableBlockPos at = afterburner$beyond.setWithOffset(pos, direction);
		BlockState neighbor = level.getBlockState(at);
		return LeafCulling.render(level, state, neighbor, at.move(direction));
	}
}
