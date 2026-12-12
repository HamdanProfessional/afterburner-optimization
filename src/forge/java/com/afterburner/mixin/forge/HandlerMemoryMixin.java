package com.afterburner.mixin.forge;

import com.afterburner.MixinFailures;
import com.afterburner.Features;
import com.afterburner.entity.HandlerMemory;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.VanillaInventoryCodeHooks;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;

import java.util.Optional;

@Mixin(VanillaInventoryCodeHooks.class)
public abstract class HandlerMemoryMixin {
	@WrapMethod(method = "getItemHandler(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/entity/Hopper;Lnet/minecraft/core/Direction;)Ljava/util/Optional;")
	private static Optional<Pair<IItemHandler, Object>> afterburner$rememberHandler(Level level, Hopper hopper, Direction facing,
			Operation<Optional<Pair<IItemHandler, Object>>> original) {
		if (MixinFailures.failed(Features.HOPPER_CACHE)) return original.call(level, hopper, facing);
		if (!(hopper instanceof HandlerMemory.Remembered remembered)) return original.call(level, hopper, facing);
		boolean above = facing == Direction.UP;
		BlockPos pos = ((BlockEntity) hopper).getBlockPos().relative(facing);
		Optional<Pair<IItemHandler, Object>> found = HandlerMemory.recall(level, remembered, above, pos);
		if (found != null) return found;
		found = original.call(level, hopper, facing);
		HandlerMemory.remember(level, remembered, above, pos, facing.getOpposite(), found);
		return found;
	}
}
