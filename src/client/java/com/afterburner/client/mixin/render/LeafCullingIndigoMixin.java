package com.afterburner.client.mixin.render;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.client.render.LeafCulling;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

	@WrapOperation(method = "shouldCullFace", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/block/Block;shouldRenderFace(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"))
	private boolean afterburner$cullLeaves(BlockState state, BlockState neighbor, Direction direction, Operation<Boolean> original) {
		if (MixinFailures.failed(Features.LEAF_CULLING)) return original.call(state, neighbor, direction);
		boolean render = original.call(state, neighbor, direction);
		if (!render) return false;
		return LeafCulling.render(level, state, neighbor, afterburner$beyond.setWithOffset(pos, direction).move(direction));
	}
}
