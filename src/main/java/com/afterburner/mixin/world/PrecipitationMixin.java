package com.afterburner.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WorldServer.class)
public abstract class PrecipitationMixin {
	@Unique
	private static final ClassValue<Boolean> AB$PLAIN_PROVIDER = new ClassValue<Boolean>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			try {
				return type.getMethod("canBlockFreeze", BlockPos.class, boolean.class).getDeclaringClass() == WorldProvider.class;
			} catch (NoSuchMethodException e) {
				return false;
			}
		}
	};

	@WrapOperation(method = "updateBlocks", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/WorldServer;canBlockFreezeNoWater(Lnet/minecraft/util/math/BlockPos;)Z"))
	private boolean ab$waterFirst(WorldServer world, BlockPos pos, Operation<Boolean> original) {
		if (AB$PLAIN_PROVIDER.get(world.provider.getClass())) {
			Block block = world.getBlockState(pos).getBlock();
			if (block != Blocks.WATER && block != Blocks.FLOWING_WATER) return false;
		}
		return original.call(world, pos);
	}
}
