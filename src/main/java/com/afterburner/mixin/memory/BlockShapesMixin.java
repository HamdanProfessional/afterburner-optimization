package com.afterburner.mixin.memory;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.memory.SharedShapes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Function;

@Mixin(Block.class)
public class BlockShapesMixin {
	@ModifyVariable(method = "getShapeForEachState", at = @At("HEAD"), argsOnly = true)
	private Function<BlockState, VoxelShape> afterburner$share(Function<BlockState, VoxelShape> shapeCalculator) {
		if (MixinFailures.failed(Features.SHARED_SHAPES)) return shapeCalculator;
		return state -> SharedShapes.share(shapeCalculator.apply(state));
	}
}
