package com.afterburner.loader.mixin;

import com.afterburner.loader.legacy.runtime.LegacyShapes;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
abstract class BlockShapesMixin {
    @Inject(method = "getShapeForEachState(Ljava/util/function/Function;)Ljava/util/function/Function;", at = @At("RETURN"), cancellable = true)
    private void afterburnerLoader$foreignStates(final Function<BlockState, VoxelShape> calculator,
            final CallbackInfoReturnable<Function<BlockState, VoxelShape>> cir) {
        cir.setReturnValue(LegacyShapes.wrap((Block) (Object) this, cir.getReturnValue()));
    }

    @Inject(method = "getShapeForEachState(Ljava/util/function/Function;[Lnet/minecraft/world/level/block/state/properties/Property;)Ljava/util/function/Function;",
            at = @At("RETURN"), cancellable = true)
    private void afterburnerLoader$foreignStatesIgnoring(final Function<BlockState, VoxelShape> calculator, final Property<?>[] ignored,
            final CallbackInfoReturnable<Function<BlockState, VoxelShape>> cir) {
        cir.setReturnValue(LegacyShapes.wrap((Block) (Object) this, cir.getReturnValue()));
    }
}
