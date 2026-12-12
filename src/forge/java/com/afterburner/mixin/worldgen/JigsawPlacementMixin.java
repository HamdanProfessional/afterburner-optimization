package com.afterburner.mixin.worldgen;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.worldgen.FreeSpace;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(JigsawPlacement.class)
public abstract class JigsawPlacementMixin {
	@WrapOperation(method = "lambda$addPieces$2", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/phys/shapes/Shapes;join(Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/VoxelShape;"
					+ "Lnet/minecraft/world/phys/shapes/BooleanOp;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
	private static VoxelShape afterburner$room(VoxelShape outer, VoxelShape start, BooleanOp op, Operation<VoxelShape> original) {
		if (MixinFailures.failed(Features.FAST_STRUCTURES)) return original.call(outer, start, op);
		if (op != BooleanOp.ONLY_FIRST) return original.call(outer, start, op);
		return FreeSpace.around(outer, start, () -> original.call(outer, start, op));
	}
}
